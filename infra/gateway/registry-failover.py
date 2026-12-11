#!/usr/bin/env python3
"""Warm-cache versus cold-start registry outage in the private lab only."""
import http.client,json,pathlib,ssl,subprocess,time
ROOT=pathlib.Path(__file__).resolve().parents[2]
C=['docker','compose','--env-file',str(ROOT/'infra/gateway/images.env'),'-f',str(ROOT/'infra/gateway/compose.yaml')]
cert='/tmp/verdant-registry-drill-ca.crt';subprocess.run(['docker','cp','verdant-gateway-lab-edge-1:/etc/nginx/conf/server.crt',cert],check=True,capture_output=True)
ctx=ssl.create_default_context(cafile=cert);results={}
def edge():
 c=http.client.HTTPSConnection('localhost',18443,context=ctx,timeout=10)
 try:
  c.request('GET','/api/v1/shipments',headers={'Authorization':'Bearer demo-token'});r=c.getresponse();r.read();return r.status
 finally:c.close()
def command(*args):subprocess.run(C+list(args),check=True,stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL)
def cold(host='gateway-a'):
 code="""import urllib.request,urllib.error
op=urllib.request.build_opener(urllib.request.ProxyHandler({}))
try:
 r=op.open(urllib.request.Request('http://gateway-a:8888/api/v1/shipments',headers={'Authorization':'Bearer demo-token'}),timeout=8); print(r.status)
except urllib.error.HTTPError as e: print(e.code)
except Exception: print(0)
"""
 code=code.replace('http://gateway-a:8888', 'http://'+host+':8888')
 return int(subprocess.check_output(C+['exec','-T','mock-b','python','-c',code],text=True,timeout=12).strip())
# The previous acceptance scenario intentionally stopped Redis. Warm both replicas before
# isolating the registry, so this measures one failure rather than overlapping recoveries.
start=time.monotonic()
while time.monotonic()-start<90:
 if [cold('gateway-a'),cold('gateway-b')]==[200,200]:break
 time.sleep(1)
else:raise RuntimeError('Both gateways must serve before registry isolation')
try:
 command('stop','-t','2','registry-a','registry-b')
 results['warmCacheWithBothPeersDown']={'status':edge()}
 command('restart','-t','2','gateway-a')
 start=time.monotonic();code=0
 while time.monotonic()-start<90:
  code=cold()
  if code:break
  time.sleep(1)
 results['coldStartWithBothPeersDown']={'status':code,'secondsToServingResponse':round(time.monotonic()-start,3)}
finally:command('start','registry-a','registry-b')
start=time.monotonic();code=0
while time.monotonic()-start<90:
 code=cold()
 if code==200:break
 time.sleep(1)
results['recovered']={'status':code,'secondsAfterPeerStart':round(time.monotonic()-start,3)}
results['passed']=results['warmCacheWithBothPeersDown']['status']==200 and results['coldStartWithBothPeersDown']['status']==503 and code==200
(ROOT/'docs/gateway/evidence/registry-failover.json').write_text(json.dumps(results,indent=2)+'\n');print(json.dumps(results),flush=True)
if not results['passed']:raise SystemExit(1)
