#!/usr/bin/env python3
"""Prove real CRS denial produces numeric rule IDs without logging synthetic credentials."""
import argparse, http.client, json, pathlib, re, ssl, subprocess, time
ROOT = pathlib.Path(__file__).resolve().parents[2]
p = argparse.ArgumentParser()
p.add_argument('--container', default='verdant-gateway-lab-edge-1')
args = p.parse_args()
for _ in range(60):
    ready = subprocess.run(['docker', 'exec', args.container, 'curl', '--cacert', '/etc/nginx/conf/server.crt', '-fsS', 'https://localhost:8443/healthz'], capture_output=True)
    if ready.returncode == 0:
        break
    time.sleep(.5)
else:
    raise RuntimeError('TLS edge did not become ready')
cert = '/tmp/verdant-waf-audit-ca.crt'
subprocess.run(['docker', 'cp', args.container + ':/etc/nginx/conf/server.crt', cert], check=True, capture_output=True)
context = ssl.create_default_context(cafile=cert)
canaries = ['audit-canary-bearer-87346', 'audit-canary-cookie-28571', 'audit-canary-ticket-96852']
connection = http.client.HTTPSConnection('localhost', 18443, context=context, timeout=10)
connection.request('GET', '/api/v1/shipments?q=%27%20OR%201%3D1--&ticket=' + canaries[2],
                   headers={'Authorization': 'Bearer ' + canaries[0], 'Cookie': 'session=' + canaries[1]})
response = connection.getresponse()
response.read()
assert response.status == 403, 'Official CRS must deny the controlled SQL injection'
connection.close()
rules = []
for _ in range(30):
    log = subprocess.check_output(['docker', 'logs', args.container], stderr=subprocess.STDOUT, text=True)
    assert all(value not in log for value in canaries), 'Synthetic credential leaked into container logs'
    rules = [json.loads(line)['ruleId'] for line in log.splitlines() if re.fullmatch(r'\{"event":"waf.rule","ruleId":[0-9]{3,9}\}', line)]
    if rules:
        break
    time.sleep(.1)
assert rules, 'Missing sanitized CRS audit events'
subprocess.run(['docker', 'exec', args.container, 'test', '-p', '/tmp/verdant-waf-audit.fifo'], check=True)
result = {'passed': True, 'controlledAttackStatus': 403, 'ruleIds': sorted(set(rules)),
          'credentialCanariesAbsentFromLogs': True, 'rawAuditSink': 'FIFO, not regular file',
          'scope': 'Official blocking CRS; numeric rule metadata only. No raw header/body/URL audit output. Monitor reader/process health and tune false positives against the actual application.'}
(ROOT / 'docs/gateway/evidence/waf-audit.json').write_text(json.dumps(result, indent=2) + '\n')
print(json.dumps(result))
