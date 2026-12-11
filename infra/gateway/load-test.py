import pathlib,subprocess,json,http.client,ssl,time
root=pathlib.Path(__file__).resolve().parents[2];cert=pathlib.Path('/tmp/k6-gateway-ca.crt')
subprocess.run(['docker','cp','verdant-gateway-lab-edge-1:/etc/nginx/conf/server.crt',str(cert)],check=True,capture_output=True);cert.chmod(0o444)
deadline=time.monotonic()+90
while time.monotonic()<deadline:
 try:
  c=http.client.HTTPSConnection('localhost',18443,context=ssl.create_default_context(cafile=str(cert)),timeout=5)
  c.request('GET','/api/v1/shipments',headers={'Authorization':'Bearer demo-token'})
  response=c.getresponse();response.read();c.close()
  if response.status==200:break
 except (OSError,http.client.HTTPException):pass
 time.sleep(1)
else:raise RuntimeError('Lab not ready for load measurement')
image='grafana/k6@sha256:3d8e5c7f1d53ec59408c2ffbd9943602a0985ffcbd4a2430ec00f3ffca89796e'
cid=subprocess.check_output(['docker','create','--network','container:verdant-gateway-lab-edge-1','-e','SSL_CERT_FILE=/lab-ca.crt','-v',str(cert)+':/lab-ca.crt:ro','-v',str(root/'infra/gateway/k6.js')+':/lab-test.js:ro',image,'run','--summary-export','/tmp/k6-summary.json','/lab-test.js'],text=True).strip()
try:
 subprocess.run(['docker','start','-a',cid],check=True)
 subprocess.run(['docker','cp',cid+':/tmp/k6-summary.json','/tmp/gateway-k6-full.json'],check=True,capture_output=True)
 data=json.loads(pathlib.Path('/tmp/gateway-k6-full.json').read_text());summary={'scope':'1 VU, 20 seconds, synthetic shipment fixture; not production capacity or SLA','metrics':{k:v for k,v in data.get('metrics',{}).items() if k in ['http_req_duration','http_req_failed','http_reqs','checks']}}
 (root/'docs/gateway/evidence/k6-summary.json').write_text(json.dumps(summary,indent=2)+'\n')
finally:subprocess.run(['docker','rm',cid],check=True,capture_output=True)
