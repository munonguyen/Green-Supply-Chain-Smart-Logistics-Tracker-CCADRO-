#!/usr/bin/env python3
"""Controlled tests for the isolated Compose fixture only; never accepts an external target."""
import collections, http.client, json, pathlib, ssl, subprocess, time, urllib.parse
ROOT = pathlib.Path(__file__).resolve().parents[2]
COMPOSE=['docker','compose','--env-file',str(ROOT/'infra/gateway/images.env'),'-f',str(ROOT/'infra/gateway/compose.yaml')]
CERT=pathlib.Path('/tmp/verdant-gateway-lab.crt')
subprocess.run(['docker','cp','verdant-gateway-lab-edge-1:/etc/nginx/conf/server.crt',str(CERT)],check=True,capture_output=True)
CTX=ssl.create_default_context(cafile=str(CERT)); RESULTS={}
# Demo-generated CA certificates may have CN localhost without a SAN; ssl still verifies it.
def req(path, method='GET', body=None, headers=None, chunked=False):
    h={'Accept':'application/json', 'Authorization':'Bearer demo-token'};h.update(headers or {})
    if isinstance(body,(dict,list)):body=json.dumps(body,ensure_ascii=False).encode();h['Content-Type']='application/json'
    c=http.client.HTTPSConnection('localhost',18443,context=CTX,timeout=12)
    start=time.monotonic()
    try:
        c.request(method,path,body=body,headers=h,encode_chunked=chunked)
        r=c.getresponse();data=r.read();return r.status,dict(r.getheaders()),data,round(time.monotonic()-start,3)
    finally:c.close()
def check(name, expected, actual, detail=None):
    ok=actual in expected if isinstance(expected,(list,tuple,set)) else actual==expected
    RESULTS[name]={'passed':ok,'actual':actual,'expected':list(expected) if isinstance(expected,set) else expected,'detail':detail}
    print(name, 'PASS' if ok else 'FAIL', actual,flush=True)
def compose(*args): subprocess.run(COMPOSE+list(args),check=True,stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL)
def gateways_ready():
    code="""import urllib.request,urllib.error,json
op=urllib.request.build_opener(urllib.request.ProxyHandler({})); result=[]
for host in ['gateway-a','gateway-b']:
 try:
  r=op.open(urllib.request.Request('http://'+host+':8888/api/v1/shipments',headers={'Authorization':'Bearer demo-token'}),timeout=8); result.append(r.status)
 except urllib.error.HTTPError as e: result.append(e.code)
 except Exception: result.append(0)
print(json.dumps(result))
"""
    values=subprocess.check_output(COMPOSE+['exec','-T','mock-b','python','-c',code],text=True)
    return json.loads(values)==[200,200]
def wait_ready():
    deadline=time.monotonic()+90
    while time.monotonic()<deadline:
        try:
            if req('/api/v1/assets/vehicles')[0]==200 and gateways_ready():return
        except (OSError,http.client.HTTPException,subprocess.CalledProcessError):pass
        time.sleep(1)
    raise RuntimeError('Both fixture gateways did not become ready in 90 seconds')
def gateway_a_codes(path, count):
    # Breaker state is per replica. Drive one known instance, not an alternating edge pool.
    code="""import urllib.request,urllib.error,json
op=urllib.request.build_opener(urllib.request.ProxyHandler({})); codes=[]
for _ in range(COUNT):
 try:
  r=op.open(urllib.request.Request(URL,headers={'Authorization':'Bearer demo-token'}),timeout=8);r.read();r.close();codes.append(r.status)
 except urllib.error.HTTPError as e: codes.append(e.code)
print(json.dumps(codes))
""".replace('COUNT',str(count)).replace('URL',repr('http://gateway-a:8888'+path))
    return json.loads(subprocess.check_output(COMPOSE+['exec','-T','mock-b','python','-c',code],text=True))
def write_count():
    counter=subprocess.check_output(COMPOSE+['exec','-T','mock-b','python','-c',
        'import urllib.request,json; o=urllib.request.build_opener(urllib.request.ProxyHandler({})); print(json.load(o.open("http://127.0.0.1:8080/__lab/counts")))'],text=True)
    return __import__('ast').literal_eval(counter).get('/api/v1/shipments/writes',0)
try:
    wait_ready()
    codes=[req('/api/v1/assets/vehicles')[0] for _ in range(4)]
    check('A01_discovery',200,codes[-1])
    counts=collections.Counter(json.loads(req('/api/v1/assets/vehicles')[2])['instance'] for _ in range(12))
    check('A02_two_instances',2,len(counts),dict(counts))
    check('A06_invalid',401,req('/api/v1/assets/vehicles',headers={'Authorization':'Bearer invalid'})[0])
    check('A06_role',403,req('/api/v1/admin/system/status')[0])
    check('A12_private',404,req('/actuator/health')[0])
    check('A12_normalization',{403,404},req('/api/v1/%2e%2e/actuator/health')[0])
    status,headers,data,_=req('/api/v1/assets/vehicles',headers={'X-Auth-Username':'spoof-admin','X-Auth-Scope':'ROLE_ADMIN'})
    check('A06_header_spoof','demo-operator',json.loads(data)['username'])
    status,h,_,_=req('/api/v1/assets/vehicles','OPTIONS',headers={'Origin':'http://localhost:5173','Access-Control-Request-Method':'POST'})
    check('A08_preflight',200,status,h.get('Access-Control-Allow-Origin'))
    check('A08_denied',403,req('/api/v1/assets/vehicles','OPTIONS',headers={'Origin':'https://evil.example','Access-Control-Request-Method':'POST'})[0])
    check('A11_waf_xss',403,req('/api/v1/careers/openings?q='+urllib.parse.quote('<script>alert(1)</script>'))[0])
    check('A11_waf_sql',403,req('/api/v1/careers/openings?q='+urllib.parse.quote("1' UNION SELECT password FROM users--"))[0])
    check('A11_normal_vietnamese',200,req('/api/v1/shipments','POST',{'description':'Giao hàng tại cảng Cát Lái, nhiệt độ 5°C','weight':15})[0])
    check('A10_fixed',413,req('/api/v1/shipments','POST',b'x'*(10*1024*1024+1),{'Content-Type':'application/octet-stream'})[0])
    check('A10_chunked',413,req('/api/v1/shipments','POST',iter([b'x'*65536]*161),{'Content-Type':'application/octet-stream'},True)[0])
    multipart='--gateway-lab\r\nContent-Disposition: form-data; name="file"; filename="pod.txt"\r\nContent-Type: text/plain\r\n\r\nBằng chứng giao hàng\r\n--gateway-lab--\r\n'.encode('utf-8')
    check('A10_multipart',200,req('/api/v1/chat/conversations/demo/attachments','POST',multipart,{'Content-Type':'multipart/form-data; boundary=gateway-lab'})[0])
    status,_,_,elapsed=req('/api/v1/assets/slow?delay=4')
    check('A03_bounded_timeout',504,status,{'seconds':elapsed})
    c=http.client.HTTPSConnection('localhost',18443,context=CTX,timeout=12)
    c.request('GET','/api/v1/tracking/stream',headers={'Authorization':'Bearer demo-token','Accept':'text/event-stream'})
    r=c.getresponse();start=time.monotonic();stream=r.read();duration=time.monotonic()-start;c.close()
    check('A14_sse',True,r.status==200 and duration>2 and b'data: 7' in stream,{'seconds':round(duration,3)})
    check('A07_identity_outage',503,req('/api/v1/assets/vehicles',headers={'Authorization':'Bearer identity-offline'})[0])
    # Upstream health checks must converge without waiting for stale registry lease eviction.
    compose('stop','-t','2','mock-a')
    start=time.monotonic();healthy=False
    while time.monotonic()-start<35:
        samples=[req('/api/v1/shipments') for _ in range(3)]
        if all(r[0]==200 and json.loads(r[2])['instance']=='mock-b' for r in samples): healthy=True;break
        time.sleep(1)
    check('A03_upstream_loss',True,healthy,{'convergenceSeconds':round(time.monotonic()-start,3)})
    # Once one fixture remains, an upstream timed-out mutation must be received exactly once.
    before_writes=write_count()
    status,_,_,elapsed=req('/api/v1/shipments/writes?delay=4','POST',{'operation':'synthetic-lab-write'})
    check('A13_mutation_timeout',504,status,{'seconds':elapsed})
    time.sleep(3)
    check('A13_no_write_replay',1,write_count()-before_writes)
    failure_codes=gateway_a_codes('/api/v1/carbon/factors?status=500',25)
    check('A13_breaker_open',503,failure_codes[-1],failure_codes)
    check('A13_isolation',200,gateway_a_codes('/api/v1/shipments',1)[0])
    time.sleep(16)
    check('A13_half_open_recovery',200,gateway_a_codes('/api/v1/carbon/factors',1)[0])
    compose('stop','-t','2','mock-b')
    start=time.monotonic()
    check('A03_zero_instances',503,req('/api/v1/shipments')[0],{'boundedSeconds':round(time.monotonic()-start,3)})
    compose('start','mock-a','mock-b')
    wait_ready()
    # Warm-cache peer loss, then one gateway loss. Service fixture re-registers every 5s.
    compose('stop','registry-a')
    check('A04_peer_loss',200,req('/api/v1/shipments')[0])
    compose('stop','gateway-a')
    start=time.monotonic();codes=[req('/api/v1/shipments')[0] for _ in range(5)]
    check('A05_gateway_loss',True,all(c==200 for c in codes),{'seconds':round(time.monotonic()-start,3),'codes':codes})
    compose('start','gateway-a','registry-a')
    # Quota uses exact peer supplied only by the trusted edge socket; forged headers are ignored.
    codes=[req('/api/v1/auth/token','POST',{'username':'lab','password':'synthetic-demo-only'},headers={'X-Forwarded-For':f'198.51.100.{i+1}','X-Verified-Client-IP':f'203.0.113.{i+1}'})[0] for i in range(7)]
    check('A09_shared_auth_quota',True,codes.count(200)==5 and codes.count(429)==2,codes)
    check('A09_refresh_separate',200,req('/api/v1/auth/refresh','POST',{'token':'synthetic-refresh'})[0])
    check('A09_register_separate',200,req('/api/v1/auth/register','POST',{'username':'synthetic-account','password':'synthetic-demo-only'})[0])
    check('A09_webhook_separate',200,req('/api/v1/payments/webhook/demo','POST',{'event':'synthetic-webhook'})[0])
    compose('stop','quota-redis')
    check('A07_redis_outage',503,req('/api/v1/assets/vehicles')[0])
finally:
    compose('start','quota-redis','gateway-a','registry-a','registry-b','mock-a','mock-b')
    output=ROOT/'docs/gateway/evidence/ha-acceptance.json'
    output.write_text(json.dumps({'atUtc':time.strftime('%Y-%m-%dT%H:%M:%SZ',time.gmtime()),'fixture':'isolated mock services; not business E2E','results':RESULTS},indent=2,ensure_ascii=False)+'\n')
if not all(r['passed'] for r in RESULTS.values()):raise SystemExit(1)
