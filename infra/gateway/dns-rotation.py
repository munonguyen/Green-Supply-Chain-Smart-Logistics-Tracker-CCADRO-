#!/usr/bin/env python3
"""Rotate one private Gateway address, then require the unchanged edge to serve through it alone."""
import http.client, json, pathlib, ssl, subprocess, time
ROOT = pathlib.Path(__file__).resolve().parents[2]
C = ['docker', 'compose', '--env-file', str(ROOT/'infra/gateway/images.env'), '-f', str(ROOT/'infra/gateway/compose.yaml')]
NETWORK = 'verdant-gateway-lab_private'
GATEWAY = 'verdant-gateway-lab-gateway-a-1'
cert = '/tmp/verdant-dns-rotation-ca.crt'
subprocess.run(['docker', 'cp', 'verdant-gateway-lab-edge-1:/etc/nginx/conf/server.crt', cert], check=True, capture_output=True)
context = ssl.create_default_context(cafile=cert)
network = json.loads(subprocess.check_output(['docker', 'network', 'inspect', NETWORK]))[0]
used = {v['IPv4Address'].split('/')[0] for v in network['Containers'].values()}
original = next(v['IPv4Address'].split('/')[0] for v in network['Containers'].values() if v['Name'] == GATEWAY)
replacement = next('172.30.60.' + str(n) for n in range(240, 250) if '172.30.60.' + str(n) not in used)
result = {'passed': False, 'scope': 'Local private Docker address rotation; edge is never restarted/reloaded during this drill. Not a multi-host availability SLA.'}
connected = True
try:
    subprocess.run(['docker', 'network', 'disconnect', NETWORK, GATEWAY], check=True, capture_output=True)
    connected = False
    subprocess.run(['docker', 'network', 'connect', '--ip', replacement, '--alias', 'gateway-a', NETWORK, GATEWAY], check=True, capture_output=True)
    connected = True
    subprocess.run(C + ['stop', '-t', '2', 'gateway-b'], check=True, capture_output=True)
    started = time.monotonic()
    codes = []
    while time.monotonic() - started < 45:
        try:
            client = http.client.HTTPSConnection('localhost', 18443, context=context, timeout=5)
            client.request('GET', '/api/v1/shipments', headers={'Authorization': 'Bearer demo-token'})
            response = client.getresponse(); response.read(); codes.append(response.status); client.close()
        except (OSError, http.client.HTTPException):
            codes.append(0)
        if codes[-1] == 200:
            break
        time.sleep(.5)
    assert codes[-1] == 200, 'Edge did not resolve the replacement address while the other Gateway was stopped'
    result.update(passed=True, addressChanged=original != replacement, otherGatewayStopped=True,
                  edgeRestarted=False, recoverySeconds=round(time.monotonic()-started, 3), statusSequence=codes)
finally:
    if not connected:
        subprocess.run(['docker', 'network', 'connect', '--ip', original, '--alias', 'gateway-a', NETWORK, GATEWAY], check=True, capture_output=True)
    subprocess.run(C + ['start', 'gateway-b'], check=True, capture_output=True)
    (ROOT/'docs/gateway/evidence/dns-rotation.json').write_text(json.dumps(result, indent=2)+'\n')
print(json.dumps(result))
