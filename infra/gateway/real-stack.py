#!/usr/bin/env python3
"""Real Java services + isolated MySQL fixtures on loopback; never an external deployment."""
import argparse,datetime,http.client,json,os,pathlib,secrets,signal,socket,subprocess,time,uuid
ROOT=pathlib.Path(__file__).resolve().parents[2]
STATE=pathlib.Path('/tmp/verdant-real-stack/state.json')
TEST_PORT_OFFSET=int(os.environ.get('E2E_PORT_OFFSET','0'))
if TEST_PORT_OFFSET < 0 or TEST_PORT_OFFSET > 30000:raise ValueError('E2E_PORT_OFFSET must be within 0..30000')
def network_port(base):return base+TEST_PORT_OFFSET
SERVICES=['identity-service','asset-service','shipment-service','routing-service','tracking-service','carbon-service','incident-service','notification-service','payment-service','hub-shipper-service','chat-service']
def request(port,path,method='GET',body=None,token=None,headers=None):
 h={'Content-Type':'application/json'};h.update(headers or {})
 if token:h['Authorization']='Bearer '+token
 c=http.client.HTTPConnection('127.0.0.1',network_port(port),timeout=20)
 try:
  c.request(method,path,body=json.dumps(body).encode() if body is not None else None,headers=h);r=c.getresponse();raw=r.read()
  try:value=json.loads(raw)
  except (ValueError,UnicodeDecodeError):value={}
  return r.status,value,dict(r.getheaders())
 finally:c.close()
def state():return json.loads(STATE.read_text())
def restart_service(name, overrides=None):
 """Restart only a verified task-owned JVM, retaining the private synthetic fixture state."""
 if name not in SERVICES+['api-gateway']:raise ValueError('Unknown fixture service')
 config=state();pid=config['pids'][name];proc=pathlib.Path('/proc')/str(pid)
 alive=proc.exists() and str(ROOT/'backend'/name).encode() in (proc/'cmdline').read_bytes()
 source=proc if alive else None
 if source is None:
  for candidate,other_pid in config['pids'].items():
   other=pathlib.Path('/proc')/str(other_pid)
   if other.exists() and str(ROOT/'backend'/candidate).encode() in (other/'cmdline').read_bytes():source=other;break
 if source is None:raise RuntimeError('No owned fixture JVM available to recover shared test environment')
 env=dict(item.decode().split('=',1) for item in (source/'environ').read_bytes().split(b'\0') if b'=' in item)
 env['SERVER_PORT']=str(network_port(18888 if name=='api-gateway' else 18000+SERVICES.index(name)))
 env.update(overrides or {})
 if alive:
  os.killpg(pid,signal.SIGTERM)
  for _ in range(100):
   if not proc.exists() or 'State:\tZ' in (proc/'status').read_text():break
   time.sleep(.1)
  else:raise RuntimeError('Service did not stop')
 jar=ROOT/'backend'/name/'target'/(name+'-0.1.0-SNAPSHOT.jar')
 java=pathlib.Path(os.environ.get('JAVA_HOME','/workspace/ccadro-jdk'))/'bin/java'
 with open(STATE.parent/(name+'.log'),'ab') as log:
  child=subprocess.Popen([str(java),'-Xms32m','-Xmx192m','-XX:+UseSerialGC','-XX:ActiveProcessorCount=2','-jar',str(jar)],env=env,stdout=log,stderr=subprocess.STDOUT,start_new_session=True)
 config['pids'][name]=child.pid;STATE.write_text(json.dumps(config))
def db(config):
 import pymysql
 return pymysql.connect(host='127.0.0.1',port=3306,user='root',password=os.environ.get('E2E_MYSQL_ROOT_PASSWORD','ccadro_isolated_audit_only'),database=config['database'],autocommit=True)
def prepare():
 import bcrypt
 STATE.parent.mkdir(exist_ok=True);STATE.parent.chmod(0o700)
 if STATE.exists():raise RuntimeError('Existing stack state; stop it before creating a new isolated run')
 run=uuid.uuid4().hex[:8];name='gateway_release_e2e_'+run
 config={'database':name,'password':secrets.token_urlsafe(24),'jwt':secrets.token_hex(64),'internal':secrets.token_hex(32),'webhook':secrets.token_hex(32),'users':{},'pids':{}}
 secret=os.environ.get('E2E_MYSQL_ROOT_PASSWORD','ccadro_isolated_audit_only')
 command=['docker','exec','-i','-e','MYSQL_PWD='+secret,os.environ.get('E2E_MYSQL_CONTAINER','ccadro-audit-mysql'),'mysql','-uroot']
 subprocess.run(command,input=('CREATE DATABASE `'+name+'` CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_bin;').encode(),check=True,capture_output=True)
 for file in sorted((ROOT/'backend/db/mysql').glob('V*.sql')):subprocess.run(command+[name],input=file.read_bytes(),check=True,capture_output=True)
 with db(config) as conn,conn.cursor() as cur:
  for role,label,owner in [('ADMIN','admin',None),('CUSTOMER','alice','QA-A'),('CUSTOMER','bob','QA-B'),('DRIVER','driver',None)]:
   user=label+'_'+run;identifier=str(uuid.uuid4());config['users'][label]=user
   cur.execute('INSERT INTO users(id,username,password,email,first_name,last_name,status,customer_id) VALUES(%s,%s,%s,%s,%s,%s,\'ACTIVE\',%s)',(identifier,user,bcrypt.hashpw(config['password'].encode(),bcrypt.gensalt(rounds=10)).decode(),user+'@example.invalid','Synthetic','Fixture',owner))
   cur.execute('INSERT INTO user_roles(user_id,role_name) VALUES(%s,%s)',(identifier,role))
 config['vehicle']=str(uuid.uuid4());config['driver']=str(uuid.uuid4())
 with db(config) as conn,conn.cursor() as cur:
  cur.execute("INSERT INTO vehicle(id,vehicle_code,plate_number,fuel_type,euro_standard,max_payload_tons,empty_weight_tons,status) VALUES(%s,%s,%s,'DIESEL','EURO_5',20,12,'AVAILABLE')",(config['vehicle'],'QA-V-'+run,'QA-'+run))
  cur.execute("INSERT INTO driver(id,driver_code,full_name,account_username,status) VALUES(%s,%s,'Synthetic driver',%s,'AVAILABLE')",(config['driver'],'QA-D-'+run,config['users']['driver']))
  cur.execute("INSERT INTO staff_profiles(employee_code,full_name,username,email,role_code,department,job_title,staff_category,verification_status,verified_by,verified_at,background_check_passed,license_number,license_class,license_issue_date,license_expiry_date,date_of_birth,health_check_passed,safety_training_certified) VALUES(%s,'Synthetic driver',%s,%s,'DRIVER','QA','Test driver','DRIVER','APPROVED','QA-FIXTURE',NOW(),'1','SYNTHETIC-CE','CE','2025-01-01','2030-01-01','1990-01-01',1,1)",('QA-E-'+run,config['users']['driver'],config['users']['driver']+'@example.invalid'))
 STATE.write_text(json.dumps(config));STATE.chmod(0o600)
 return config
def start():
 # Tests must never replace the user's already-running preview.
 for base in set([18000+i for i in range(len(SERVICES))]+[18888,19888,18011,18020]):
  with socket.socket() as probe:probe.bind(('127.0.0.1',network_port(base)))
 config=prepare();common=os.environ.copy()
 road_log=open(STATE.parent/'road-fixture.log','wb')
 road=subprocess.Popen(['python3',str(ROOT/'infra/gateway/road-fixture.py')],stdout=road_log,stderr=subprocess.STDOUT,start_new_session=True)
 road_log.close();config['roadPid']=road.pid
 common.update({'SERVER_ADDRESS':'127.0.0.1','DB_HOST':'127.0.0.1','DB_PORT':'3306','DB_NAME':config['database'],'DB_USER':'root','DB_PASSWORD':os.environ.get('E2E_MYSQL_ROOT_PASSWORD','ccadro_isolated_audit_only'),'JWT_SIGNER_KEY':config['jwt'],'JWT_SECRET':config['jwt'],'CCADRO_INTERNAL_TOKEN':config['internal'],'CCADRO_PAYMENT_WEBHOOK_SECRET':config['webhook'],'CCADRO_PAYMENT_ALLOW_INSTANT_CONFIRM':'false','EUREKA_CLIENT_ENABLED':'false','ROUTING_PROVIDER':'mock','SPRING_KAFKA_LISTENER_AUTO_STARTUP':'false','SPRING_KAFKA_ADMIN_AUTO_CREATE':'false','SPRING_KAFKA_BOOTSTRAP_SERVERS':'127.0.0.1:19092','SPRING_DATASOURCE_HIKARI_MAXIMUM_POOL_SIZE':'3','SPRING_DATASOURCE_HIKARI_MINIMUM_IDLE':'1','SPRING_DATA_REDIS_DATABASE':'3','CCADRO_GATEWAY_MANAGEMENT_PORT':str(network_port(19888)),'CHAT_PORT':str(network_port(18010)),'CHAT_SOCKET_PORT':str(network_port(18011)),'CHAT_SOCKET_URL':'ws://127.0.0.1:'+str(network_port(18011)),'CHAT_SOCKET_HTTP_URL':'http://127.0.0.1:'+str(network_port(18011)),'GATEWAY_RATE_LIMIT_ENABLED':os.environ.get('E2E_RATE_LIMIT_ENABLED','true'),'CCADRO_SOCKET_HEARTBEAT_MS':'1000','GATEWAY_SECURITY_AUTH_REQUESTS':'20','CCADRO_PAYMENT_KAFKA_ENABLED':'false','CCADRO_ALERT_KAFKA_ENABLED':'false','CCADRO_BUSINESS_EMAIL_ENABLED':'false','CCADRO_BREVO_API_KEY':'','MANAGEMENT_OTLP_TRACING_EXPORT_ENABLED':'false'})
 for i,name in enumerate(SERVICES):
  url='http://127.0.0.1:'+str(network_port(18000+i));common[name.upper().replace('-','_')+'_URL']=url
  common['SERVICES_'+name.removesuffix('-service').upper().replace('-','_')+'_URL']=url
  common['APP_SERVICES_'+name.removesuffix('-service').upper().replace('-','_')+'_URL']=url
 common.update({'ROUTING_PROVIDER':'osrm','ROUTING_BASE_URL':'http://127.0.0.1:'+str(network_port(18020)),'MANAGEMENT_OTLP_METRICS_EXPORT_ENABLED':'false'})
 java=pathlib.Path(os.environ.get('JAVA_HOME','/workspace/ccadro-jdk'))/'bin/java'
 for i,name in enumerate(SERVICES+['api-gateway']):
  jar=ROOT/'backend'/name/'target'/(name+'-0.1.0-SNAPSHOT.jar')
  if not jar.exists():raise RuntimeError('Build all services first: '+name)
  env=common.copy();env['SERVER_PORT']=str(network_port(18888 if name=='api-gateway' else 18000+i))
  log=open(STATE.parent/(name+'.log'),'wb');p=subprocess.Popen([str(java),'-Xms32m','-Xmx192m','-XX:+UseSerialGC','-XX:ActiveProcessorCount=2','-jar',str(jar)],env=env,stdout=log,stderr=subprocess.STDOUT,start_new_session=True);log.close();config['pids'][name]=p.pid;STATE.write_text(json.dumps(config))
 deadline=time.monotonic()+300
 pending=set(SERVICES+['api-gateway'])
 while pending and time.monotonic()<deadline:
  for name in list(pending):
   try:
    port=18888 if name=='api-gateway' else 18000+SERVICES.index(name)
    code,_,_=request(port,'/livez' if name=='api-gateway' else '/readyz')
    if code==200:pending.remove(name)
   except (OSError,http.client.HTTPException):pass
  if pending:time.sleep(1)
 if pending:raise RuntimeError('Services not ready; inspect private local logs: '+','.join(sorted(pending)))
 print('Real stack ready; credentials retained only in private local state')
def stop():
 if not STATE.exists():return
 config=state()
 if config.get('roadPid'):
  try:
   cmd=pathlib.Path('/proc/'+str(config['roadPid'])+'/cmdline').read_bytes()
   if str(ROOT/'infra/gateway/road-fixture.py').encode() in cmd:os.killpg(config['roadPid'],signal.SIGTERM)
  except (FileNotFoundError,ProcessLookupError):pass
 for name,pid in config.get('pids',{}).items():
  try:
   cmd=pathlib.Path('/proc/'+str(pid)+'/cmdline').read_bytes()
   if str(ROOT/'backend'/name).encode() in cmd:os.killpg(pid,signal.SIGTERM)
  except (FileNotFoundError,ProcessLookupError):pass
 deadline=time.monotonic()+45
 pending=set(config.get('pids',{}).values())
 while pending and time.monotonic()<deadline:
  for pid in list(pending):
   try:
    if str(ROOT/'backend').encode() not in pathlib.Path('/proc/'+str(pid)+'/cmdline').read_bytes():pending.remove(pid)
   except FileNotFoundError:pending.remove(pid)
  if pending:time.sleep(.2)
 if pending:raise RuntimeError('Owned service shutdown deadline; retain state and inspect before backup')
 # Preserve DBs/logs for inspection; archive state so next run creates a new isolated schema.
 STATE.rename(STATE.with_name('previous-'+config['database']+'.json'))
 print('Owned service processes stopped; isolated databases preserved')
def login(config,label):
 code,value,h=request(18888,'/api/v1/auth/token','POST',{'username':config['users'][label],'password':config['password']})
 if code!=200:raise RuntimeError('Login failed for role '+label+': '+str(code)+' '+str(value.get('code')))
 return value['result']['token'],value['result'],h
if __name__=='__main__':
 p=argparse.ArgumentParser();p.add_argument('action',choices=['start','stop']);a=p.parse_args();start() if a.action=='start' else stop()
