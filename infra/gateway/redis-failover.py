#!/usr/bin/env python3
"""Sentinel failover/partition drill for the fixed private lab. Synthetic auth authority only."""
import base64,http.client,json,pathlib,ssl,subprocess,time
ROOT=pathlib.Path(__file__).resolve().parents[2]
C=['docker','compose','--env-file',str(ROOT/'infra/gateway/images.env'),'-f',str(ROOT/'infra/gateway/compose.yaml'),'-f',str(ROOT/'infra/gateway/redis-ha.yaml')]
PASSWORD='isolated-fixture-only'
def run(*args):return subprocess.check_output(C+list(args),text=True,stderr=subprocess.DEVNULL,timeout=15).strip()
def redis(service,*args):return run('exec','-T',service,'redis-cli','--no-auth-warning','-a',PASSWORD,*args)
def master():
 return json.loads(run('exec','-T','sentinel-a','redis-cli','--no-auth-warning','-a',PASSWORD,'-p','26379','--json','SENTINEL','get-master-addr-by-name','verdant-cache'))
# Compose -d returns before the demo SAN certificate replaces the image's initial cert.
# Wait for nginx to serve with its current certificate before exporting that public CA.
for _ in range(60):
 ready=subprocess.run(['docker','exec','verdant-gateway-lab-edge-1','curl','--cacert','/etc/nginx/conf/server.crt','-fsS','https://localhost:8443/healthz'],capture_output=True,timeout=5)
 if ready.returncode==0:break
 time.sleep(.5)
else:raise RuntimeError('TLS edge did not become ready before Sentinel drill')
cert='/tmp/verdant-redis-ha-ca.crt';subprocess.run(['docker','cp','verdant-gateway-lab-edge-1:/etc/nginx/conf/server.crt',cert],check=True,capture_output=True)
ctx=ssl.create_default_context(cafile=cert)
token='header.'+base64.urlsafe_b64encode(b'{"jti":"sentinel-drill-revoked"}').decode().rstrip('=')+'.signature'
def request(bearer):
 c=http.client.HTTPSConnection('localhost',18443,context=ctx,timeout=8)
 try:
  c.request('GET','/api/v1/shipments',headers={'Authorization':'Bearer '+bearer});r=c.getresponse();r.read();return r.status
 finally:c.close()
def status(bearer):
 try:return request(bearer)
 except ssl.SSLError as error:raise RuntimeError('TLS fixture bootstrap failed: '+type(error).__name__) from error
 except (OSError,http.client.HTTPException):return 0

def await_code(expected,bearer,seconds=60):
 start=time.monotonic();codes=[]
 while time.monotonic()-start<seconds:
  code=status(bearer);codes.append(code)
  if code==expected:return round(time.monotonic()-start,3),codes
  time.sleep(.5)
 raise RuntimeError('No bounded recovery: '+str(codes))

def await_consistent(seconds=60):
 start=time.monotonic();checks=[];stable=0
 while time.monotonic()-start<seconds:
  good=status('demo-token');denied=[status(token),status(token)]
  checks.append({'authorized':good,'revoked':denied});results['recoveryChecks']=checks
  if 200 in denied:raise AssertionError('Revoked token was accepted after acknowledged replication')
  stable=stable+1 if good==200 and denied==[401,401] else 0
  # Require repeated allow/deny outcomes; one healthy response cannot prove stable recovery.
  if stable>=2:return checks
  time.sleep(1)
 raise RuntimeError('Replicas did not both recover safely: '+str(checks))
results={'passed':False,'stage':'warmup'};partitioned=False
try:
 elapsed,codes=await_code(200,'demo-token',180)
 # Require both replicas to acknowledge the seeded revocation before the controlled partition.
 start=time.monotonic()
 while time.monotonic()-start<30:
  try:
   reply=subprocess.check_output(C+['exec','-T','cache-master','redis-cli','--no-auth-warning','-a',PASSWORD],input='SET ccadro:auth:bl:jti:sentinel-drill-revoked 1 EX 600\nWAIT 2 5000\n',text=True,stderr=subprocess.DEVNULL,timeout=12).splitlines()
   acknowledged=int(reply[-1])
   if acknowledged>=2:break
  except subprocess.CalledProcessError:pass
  time.sleep(.5)
 else:raise RuntimeError('Two synchronized replicas are required before partition')
 await_consistent()
 results['stage']='partition-primary'
 original=master();subprocess.run(['docker','network','disconnect','verdant-gateway-lab_private','verdant-gateway-lab-cache-master-1'],check=True,capture_output=True);partitioned=True
 started=time.monotonic()
 while time.monotonic()-started<60:
  if master()!=original:break
  time.sleep(.5)
 else:raise RuntimeError('Sentinel did not promote another primary')
 codes=await_consistent()
 elapsed=round(time.monotonic()-started,3)
 new=master();assert new!=original
 results={'passed':True,'scenario':'partition original primary from all lab peers; promote replica','masterChanged':True,'acknowledgedReplicas':acknowledged,'recoverySeconds':elapsed,'statusSequence':codes,'revocationStillDenied':True,'scope':'local Sentinel quorum; no multi-region, TLS or loss-free async-replication claim'}
except Exception as error:
 results['errorType']=type(error).__name__
 raise
finally:
 if partitioned:subprocess.run(['docker','network','connect','--ip','172.30.60.20','verdant-gateway-lab_private','verdant-gateway-lab-cache-master-1'],check=True,capture_output=True)
 (ROOT/'docs/gateway/evidence/redis-ha.json').write_text(json.dumps(results,indent=2)+'\n')
print(json.dumps(results))
