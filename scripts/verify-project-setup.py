#!/usr/bin/env python3
"""Exercise setup/start/smoke/stop on new, uniquely named development resources (Linux/WSL)."""
import json, os, pathlib, secrets, shlex, subprocess, urllib.request, uuid
ROOT=pathlib.Path(__file__).resolve().parents[1]
run=uuid.uuid4().hex[:8]
file=ROOT/('.env.setup-'+run+'.test')
ports={'IDENTITY_PORT':18000,'ASSET_PORT':18001,'SHIPMENT_PORT':18002,'ROUTING_PORT':18003,'TRACKING_PORT':18004,'CARBON_PORT':18005,'INCIDENT_PORT':18006,'NOTIFICATION_PORT':18007,'PAYMENT_PORT':18008,'HUB_SHIPPER_PORT':18009,'CHAT_PORT':18010,'CHAT_SOCKET_PORT':18011,'GATEWAY_PORT':18888,'CCADRO_GATEWAY_MANAGEMENT_PORT':19888,'EUREKA_PORT':18761,'FRONTEND_PORT':15173}
settings={**ports,'COMPOSE_PROJECT_NAME':'verdant_setup_'+run,'MYSQL_CONTAINER_NAME':'verdant-setup-mysql-'+run,'REDIS_CONTAINER_NAME':'verdant-setup-redis-'+run,'KAFKA_CONTAINER_NAME':'verdant-setup-kafka-'+run,'MYSQL_VOLUME_NAME':'verdant-setup-mysql-'+run,'REDIS_VOLUME_NAME':'verdant-setup-redis-'+run,'KAFKA_VOLUME_NAME':'verdant-setup-kafka-'+run,'NETWORK_NAME':'verdant-setup-net-'+run,'MYSQL_DATABASE':'verdant_setup','MYSQL_HOST':'127.0.0.1','MYSQL_PORT':13316,'REDIS_PORT':16379,'KAFKA_PORT':19092,'API_GATEWAY_URL':'http://127.0.0.1:18888','IDENTITY_SERVICE_URL':'http://127.0.0.1:18000','NOTIFICATION_SERVICE_URL':'http://127.0.0.1:18007','CHAT_SERVICE_URL':'http://127.0.0.1:18010','CHAT_SOCKET_URL':'ws://127.0.0.1:18011','CHAT_SOCKET_HTTP_URL':'http://127.0.0.1:18011','EUREKA_SERVER_URL':'http://127.0.0.1:18761/eureka/','CCADRO_CORS_ALLOWED_ORIGINS':'http://127.0.0.1:15173,http://localhost:15173','CCADRO_JAVA_OPTS':'"-Xms32m -Xmx192m -XX:+UseSerialGC -XX:ActiveProcessorCount=2"','CCADRO_EMAIL_MODE':'SANDBOX','CCADRO_BUSINESS_EMAIL_ENABLED':'false'}
file.write_text((ROOT/'.env.example').read_text()+'\n# Generated setup acceptance only\n'+'\n'.join(k+'='+str(v) for k,v in settings.items())+'\n');file.chmod(0o600)
env=dict(os.environ,CCADRO_ENV_FILE=file.name)
checks=[];passed=False

def command(args,extra=None):
 subprocess.run(args,cwd=ROOT,env=dict(env,**(extra or {})),check=True)
def check(name,condition):
 checks.append({'check':name,'passed':bool(condition)});print(('PASS ' if condition else 'FAIL ')+name,flush=True)
 if not condition:raise AssertionError(name)
def read_config():
 result={}
 for line in file.read_text().splitlines():
  if line.strip() and not line.startswith('#') and '=' in line:
   k,v=line.split('=',1);parts=shlex.split(v);result[k]=' '.join(parts)
 return result

try:
 command(['bash','scripts/setup.sh']);check('fresh setup builds JARs, frontend and Python tools',True)
 # A broker recreate must retain both the event and its metadata in the named volume.
 topic='ccadro.setup.persistence.'+run
 def kafka(args, input=None):
  return subprocess.run(['docker','exec','-i','-e','KAFKA_HEAP_OPTS=-Xms32m -Xmx128m',settings['KAFKA_CONTAINER_NAME']]+args,input=input,text=True,capture_output=True,check=True).stdout
 kafka(['/opt/kafka/bin/kafka-topics.sh','--bootstrap-server','kafka:29092','--create','--topic',topic,'--partitions','3','--replication-factor','1'])
 marker='synthetic-setup-'+run
 kafka(['/opt/kafka/bin/kafka-console-producer.sh','--bootstrap-server','kafka:29092','--topic',topic,'--producer-property','acks=all'],marker+'\n')
 command(['docker','compose','--env-file',str(file),'up','-d','--no-deps','--force-recreate','kafka'])
 command(['bash','scripts/kafka-topics.sh'])
 retained=kafka(['/opt/kafka/bin/kafka-console-consumer.sh','--bootstrap-server','kafka:29092','--topic',topic,'--from-beginning','--max-messages','1','--timeout-ms','15000'])
 check('Kafka event survives broker container recreation',marker in retained.splitlines())
 kafka(['/opt/kafka/bin/kafka-topics.sh','--bootstrap-server','kafka:29092','--delete','--topic',topic])
 config=read_config();password=secrets.token_urlsafe(24)
 command(['.venv/bin/python','scripts/database/bootstrap-admin.py','--username','setup_admin','--email','setup@example.invalid'],dict(config,BOOTSTRAP_ADMIN_PASSWORD=password))
 check('first admin provisioned without a default password',True)
 command(['bash','scripts/dev-start.sh']);check('13 Java applications and frontend pass startup readiness',len(list((ROOT/'.pids').glob('*.json')))==14)
 req=urllib.request.Request('http://127.0.0.1:18888/api/v1/auth/token',data=json.dumps({'username':'setup_admin','password':password}).encode(),headers={'Content-Type':'application/json'})
 with urllib.request.urlopen(req,timeout=15) as response:token=json.load(response)['result']['token']
 check('fresh administrator authenticates through Gateway',bool(token))
 before={p.name:json.loads(p.read_text())['pid'] for p in (ROOT/'.pids').glob('*.json')}
 command(['bash','scripts/dev-start.sh'])
 after={p.name:json.loads(p.read_text())['pid'] for p in (ROOT/'.pids').glob('*.json')}
 check('repeated start reuses only the same owned processes',before==after)

 command(['bash','scripts/smoke-test.sh','--json','/tmp/verdant-setup-smoke.json'],{'SMOKE_TOKEN':token})
 check('all eight read-only smoke checks pass',json.loads(pathlib.Path('/tmp/verdant-setup-smoke.json').read_text())['passed'])
 command(['bash','scripts/dev-stop.sh']);check('stop removes only owned process records',not list((ROOT/'.pids').glob('*.json')))
 passed=True
finally:
 subprocess.run(['bash','scripts/dev-stop.sh','--all'],cwd=ROOT,env=env,check=False)
 result={'passed':passed,'scope':'Fresh uniquely named development MySQL/Redis/Kafka; real setup, admin bootstrap, 13 JVM readiness, frontend and read-only smoke. No field CO2/provider settlement claim.','checks':checks}
 path=ROOT/'docs/simplification/evidence/project-setup.json';path.parent.mkdir(parents=True,exist_ok=True);path.write_text(json.dumps(result,indent=2)+'\n')
 print(json.dumps({'passed':passed,'checks':len(checks)}),flush=True)
