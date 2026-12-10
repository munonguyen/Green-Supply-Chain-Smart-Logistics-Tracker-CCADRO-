import os,pathlib,subprocess,json,time,urllib.request,urllib.parse,signal
root=pathlib.Path(__file__).resolve().parents[2];work=pathlib.Path('/tmp/gateway-zap-home');work.mkdir(exist_ok=True)
zap_home=pathlib.Path(os.environ['ZAP_HOME'])
env=os.environ.copy();env['JAVA_HOME']=os.environ.get('JAVA_HOME','/usr/lib/jvm/default-java')
log=open('/tmp/gateway-zap-daemon.log','w')
proc=subprocess.Popen([str(zap_home/'zap.sh'),'-Xmx512m','-daemon','-host','127.0.0.1','-port','18190','-dir',str(work),'-config','api.disablekey=true','-config','autoupdate.checkOnStart=false'],env=env,stdout=log,stderr=subprocess.STDOUT,start_new_session=True)
op=urllib.request.build_opener(urllib.request.ProxyHandler({}))
def api(path,**params):
 url='http://127.0.0.1:18190/'+path+'/?'+urllib.parse.urlencode(params)
 with op.open(url,timeout=15) as response:return json.load(response)
try:
 deadline=time.monotonic()+60
 while time.monotonic()<deadline:
  try:version=api('JSON/core/view/version')['version'];break
  except Exception:time.sleep(.5)
 else:raise RuntimeError('ZAP daemon failed to start')
 targets=['https://localhost:18443/api/v1/careers/openings','https://localhost:18443/api/v1/careers/status']
 for target in targets:api('JSON/core/action/accessUrl',url=target,followRedirects='false')
 deadline=time.monotonic()+30
 while time.monotonic()<deadline:
  if int(api('JSON/pscan/view/recordsToScan')['recordsToScan'])==0:break
  time.sleep(.5)
 alerts=api('JSON/core/view/alerts',baseurl='https://localhost:18443')['alerts']
 summary={'version':version,'archiveSha256':'422ef5424c291a6ed7154894e83df3f4e6fbad511465c0ceaf0fc47b0eb24a58','mode':'Native ZAP passive scan of two public fixture JSON endpoints only; no active scan, no business/authenticated coverage','alerts':[{'pluginId':a.get('pluginId'),'name':a.get('alert'),'risk':a.get('risk'),'confidence':a.get('confidence')} for a in alerts]}
 (root/'docs/gateway/evidence/zap-summary.json').write_text(json.dumps(summary,indent=2)+'\n');print(json.dumps(summary),flush=True)
finally:
 if proc.poll() is None:os.killpg(proc.pid,signal.SIGTERM)
 proc.wait(timeout=20);log.close()

if any(a.get('risk') in ['High','Medium'] for a in alerts):raise SystemExit(1)
