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
def await_code(expected,bearer,seconds=60):
 start=time.monotonic();codes=[]
 while time.monotonic()-start<seconds:
  try:code=request(bearer)
  except ssl.SSLError as error:raise RuntimeError('TLS fixture bootstrap failed: '+type(error).__name__) from error
  except (OSError,http.client.HTTPException):code=0
  codes.append(code)
  if code==expected:return round(time.monotonic()-start,3),codes
  time.sleep(.5)
 raise RuntimeError('No bounded recovery: '+str(codes))
results={'passed':False,'stage':'warmup'};partitioned=False
try:
 elapsed,codes=await_code(200,'demo-token',180)
 # Seed after a replica is synchronized; require acknowledgement, rather than inventing RPO=0.
 start=time.monotonic()
 while time.monotonic()-start<30:
  try:
   reply=subprocess.check_output(C+['exec','-T','cache-master','redis-cli','--no-auth-warning','-a',PASSWORD],input='SET ccadro:auth:bl:jti:sentinel-drill-revoked 1 EX 600\nWAIT 1 5000\n',text=True,stderr=subprocess.DEVNULL,timeout=12).splitlines()
   acknowledged=int(reply[-1])
   if acknowledged>=1:break
  except subprocess.CalledProcessError:pass
  time.sleep(.5)
 else:raise RuntimeError('No synchronized replica')
 assert request(token)==401
 results['stage']='partition-primary'
 original=master();subprocess.run(['docker','network','disconnect','verdant-gateway-lab_private','verdant-gateway-lab-cache-master-1'],check=True,capture_output=True);partitioned=True
 started=time.monotonic()
 while time.monotonic()-started<60:
  if master()!=original:break
  time.sleep(.5)
 else:raise RuntimeError('Sentinel did not promote another primary')
 _,codes=await_code(200,'demo-token')
 elapsed=round(time.monotonic()-started,3)
 new=master();assert new!=original
 assert request(token)==401,'Replicated revocation must survive promotion'
 results={'passed':True,'scenario':'partition original primary from all lab peers; promote replica','masterChanged':True,'acknowledgedReplicas':acknowledged,'recoverySeconds':elapsed,'statusSequence':codes,'revocationStillDenied':True,'scope':'local Sentinel quorum; no multi-region, TLS or loss-free async-replication claim'}
except Exception as error:
 results['errorType']=type(error).__name__
 raise
finally:
 if partitioned:subprocess.run(['docker','network','connect','--ip','172.30.60.20','verdant-gateway-lab_private','verdant-gateway-lab-cache-master-1'],check=True,capture_output=True)
 (ROOT/'docs/gateway/evidence/redis-ha.json').write_text(json.dumps(results,indent=2)+'\n')
print(json.dumps(results))
