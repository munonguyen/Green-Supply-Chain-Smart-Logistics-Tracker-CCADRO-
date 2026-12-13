#!/usr/bin/env python3
"""Synthetic, loopback-only MySQL/API audit. No production writes or external providers.

Uses the existing isolated-stack fixture, overrides only its small CI pool to the application
baseline (10), and retains private credentials outside the repository. Re-run phases separately.
"""
import argparse, concurrent.futures, contextlib, datetime, hashlib, http.client, importlib.util
import json, math, os, pathlib, statistics, subprocess, threading, time, uuid
ROOT=pathlib.Path(__file__).resolve().parents[1]
PRIVATE=pathlib.Path('/tmp/verdant-query-audit')
OUT=ROOT/'docs/performance/query-audit'
spec=importlib.util.spec_from_file_location('fixture',ROOT/'infra/gateway/real-stack.py')
stack=importlib.util.module_from_spec(spec);spec.loader.exec_module(stack)
stack.STATE=PRIVATE/'state.json'
stack.SERVICES=['identity-service','asset-service','shipment-service','payment-service','hub-shipper-service']

def save(name,value):
 OUT.mkdir(parents=True,exist_ok=True);(OUT/name).write_text(json.dumps(value,ensure_ascii=False,indent=2,default=str)+'\n')
def load():return stack.state()
def connect():return stack.db(load())
def start():
 for port in [18000,18001,18002,18003,18004,18020,18888,19888]:
  import socket
  with socket.socket() as s:
   try:s.bind(('127.0.0.1',port))
   except OSError:raise RuntimeError(f'Port {port} is occupied; refusing to stop another process')
 # The reusable CI fixture intentionally limits pools to 3. Match the product default here.
 original=stack.subprocess.Popen
 def spawn(args,*a,**kw):
  env=kw.get('env')
  if env is not None and str(args[0]).endswith('/java'):
   env=dict(env);env.update(SPRING_DATASOURCE_HIKARI_MAXIMUM_POOL_SIZE='10',SPRING_DATASOURCE_HIKARI_MINIMUM_IDLE='10')
   kw['env']=env
  return original(args,*a,**kw)
 stack.subprocess.Popen=spawn
 try:stack.start()
 finally:stack.subprocess.Popen=original
 config=load();config['poolSize']=10;config['minimumIdle']=10;stack.STATE.write_text(json.dumps(config))
 print('Audit stack: 5 business services + Gateway, pool=10; isolated database ready',flush=True)

def seed(rows):
 import bcrypt
 config=load();run=config['database'].rsplit('_',1)[-1]
 with connect() as c,c.cursor() as x:
  c.autocommit(False)
  x.execute("SELECT count(*) FROM shipment WHERE shipment_code LIKE 'LOAD-%'")
  if x.fetchone()[0]:raise RuntimeError('Synthetic dataset already seeded')
  x.execute('SELECT password FROM users WHERE username=%s',(config['users']['admin'],));password=x.fetchone()[0]
  users=[]
  for i in range(100):
   identifier=str(uuid.uuid4());username=f'load_{run}_{i:03d}';owner='QA-A' if i%2==0 else 'QA-B'
   x.execute("INSERT INTO users(id,username,password,email,first_name,last_name,status,customer_id) VALUES(%s,%s,%s,%s,'Synthetic','Load','ACTIVE',%s)",(identifier,username,password,username+'@example.invalid',owner))
   x.execute("INSERT INTO user_roles(user_id,role_name) VALUES(%s,'CUSTOMER')",(identifier,));users.append(dict(username=username,owner=owner))
  c.commit()
  statement="""INSERT INTO shipment(id,shipment_code,customer_id,origin_name,origin_address,origin_geom,destination_name,destination_address,destination_geom,cargo_weight_tons,status,created_at,is_deleted)
    VALUES(%s,%s,%s,%s,'Synthetic origin',ST_GeomFromText('POINT(106.7 10.8)',4326,'axis-order=long-lat'),%s,'Synthetic destination',ST_GeomFromText('POINT(106.8 10.9)',4326,'axis-order=long-lat'),5,%s,%s,%s)"""
  payment="""INSERT INTO payment_transactions(transaction_code,invoice_number,shipment_code,customer_id,customer_name,payment_method,base_freight_vnd,total_amount_vnd,payment_status,created_at,is_deleted)
    VALUES(%s,%s,%s,%s,%s,'BANK_TRANSFER',1000000,1100000,'PENDING',%s,%s)"""
  now=datetime.datetime(2026,12,1)
  for start_at in range(0,rows,500):
   shipments=[];payments=[]
   for i in range(start_at,min(start_at+500,rows)):
    owner='QA-A' if i%2==0 else 'QA-B';code=f'LOAD-{i:07d}';keyword=f'kw{i:05d}'
    created=now+datetime.timedelta(seconds=i);deleted=i%31==0
    shipments.append((str(uuid.uuid4()),code,owner,'Kho Hà Nội '+keyword,'Cảng Hải Phòng '+keyword,'PENDING' if i%3 else 'PLANNED',created,deleted))
    payments.append((f'LOAD-TX-{i:07d}',f'LOAD-INV-{i:07d}',code,owner,'Doanh nghiệp '+keyword,created,deleted))
   x.executemany(statement,shipments);x.executemany(payment,payments);c.commit()
  # Linked-container search is part of the real shipment page query, even when no match exists.
  x.execute("INSERT INTO container(container_code,container_type,status,tare_weight_tons,max_payload_tons) SELECT CONCAT('LOAD-C-',LPAD(n,7,'0')),'DRY_20FT','AVAILABLE',2,25 FROM (SELECT ROW_NUMBER() OVER() AS n FROM shipment LIMIT 10000) seeded")
  c.commit()
  x.execute("ANALYZE TABLE shipment,payment_transactions,container")
  config['loadUsers']=users;config['rows']=rows;stack.STATE.write_text(json.dumps(config));stack.STATE.chmod(0o600)
 print(f'Seeded {rows} shipments + {rows} payments + 10000 containers and 100 real identities',flush=True)

def sql_evidence():
 if not load().get('rows'):raise RuntimeError('Run seed to completion before plans')
 results={'datasetRows':load()['rows']}
 with connect() as c,c.cursor() as x:
  x.execute('SELECT VERSION(),@@max_connections,@@innodb_buffer_pool_size,@@transaction_isolation');results['server']=x.fetchone()
  x.execute("SELECT table_name,table_rows,data_length,index_length FROM information_schema.tables WHERE table_schema=DATABASE() AND table_name IN ('shipment','payment_transactions','container')");results['tables']=x.fetchall()
  x.execute("SELECT table_name,index_name,seq_in_index,column_name,index_type FROM information_schema.statistics WHERE table_schema=DATABASE() AND table_name IN ('shipment','payment_transactions','container') ORDER BY table_name,index_name,seq_in_index");results['indexes']=x.fetchall()
  term='%kw00420%'
  linked="""s.id IN (SELECT id FROM shipment WHERE search_document LIKE %s ESCAPE '!' UNION SELECT assigned_shipment_id FROM container WHERE NOT is_deleted AND search_document LIKE %s ESCAPE '!' UNION SELECT linked.id FROM shipment linked JOIN container c ON c.assigned_shipment_code=linked.shipment_code WHERE c.assigned_shipment_id IS NULL AND NOT c.is_deleted AND c.search_document LIKE %s ESCAPE '!')"""
  conditions="s.is_deleted=false AND s.customer_id=%s"
  queries={
   'shipment_page':('SELECT s.* FROM shipment s WHERE '+conditions+' ORDER BY s.created_at DESC,s.id DESC LIMIT 20',('QA-A',)),
   'shipment_deep_page':('SELECT s.* FROM shipment s WHERE '+conditions+' ORDER BY s.created_at DESC,s.id DESC LIMIT 20 OFFSET 20000',('QA-A',)),
   'shipment_search_rows':('SELECT s.* FROM shipment s WHERE '+conditions+' AND '+linked+' ORDER BY s.created_at DESC,s.id DESC LIMIT 20',('QA-A',term,term,term)),
   'shipment_search_count':('SELECT count(*) FROM shipment s WHERE '+conditions+' AND '+linked,('QA-A',term,term,term)),
   'payment_search_rows':('SELECT p.* FROM payment_transactions p WHERE NOT p.is_deleted AND p.customer_id=%s AND p.search_document LIKE %s ESCAPE \'!\' ORDER BY p.created_at DESC,p.id DESC LIMIT 20',('QA-A',term)),
   'payment_search_count':('SELECT count(*) FROM payment_transactions p WHERE NOT p.is_deleted AND p.customer_id=%s AND p.search_document LIKE %s ESCAPE \'!\'',('QA-A',term)),
   'payment_code_prefix':('SELECT transaction_code FROM payment_transactions WHERE transaction_code LIKE %s ORDER BY transaction_code LIMIT 20',('LOAD-TX-00004%',)),
  }
  derived="""SELECT id FROM shipment WHERE search_document LIKE %s ESCAPE '!' UNION SELECT assigned_shipment_id AS id FROM container WHERE NOT is_deleted AND search_document LIKE %s ESCAPE '!' UNION SELECT linked.id FROM shipment linked JOIN container c ON c.assigned_shipment_code=linked.shipment_code WHERE c.assigned_shipment_id IS NULL AND NOT c.is_deleted AND c.search_document LIKE %s ESCAPE '!'"""
  queries['candidate_search_rows']=('SELECT s.* FROM shipment s JOIN ('+derived+') matched ON matched.id=s.id WHERE '+conditions+' ORDER BY s.created_at DESC,s.id DESC LIMIT 20',(term,term,term,'QA-A'))
  queries['candidate_search_count']=('SELECT count(*) FROM shipment s JOIN ('+derived+') matched ON matched.id=s.id WHERE '+conditions,(term,term,term,'QA-A'))
  results['queries']={}
  x.execute('SET SESSION max_execution_time=5000')
  for name,(query,params) in queries.items():
   record={'sql':query,'params':params,'executionCapMs':5000}
   x.execute('EXPLAIN FORMAT=JSON '+query,params);record['explainJson']=json.loads(x.fetchone()[0])
   started=time.perf_counter()
   try:
    x.execute('EXPLAIN ANALYZE '+query,params);record['explainAnalyze']='\n'.join(str(row[0]) for row in x.fetchall());record['status']='completed'
   except Exception as error:
    if getattr(error,'args',[None])[0]!=3024:raise
    record['status']='execution_limit_exceeded';record['mysqlError']=3024
   record['roundTripMs']=round((time.perf_counter()-started)*1000,2)
   if record['roundTripMs']>=4950 and record.get('status')=='completed':
    # EXPLAIN ANALYZE can return a truncated plan instead of surfacing error 3024.
    # Confirm using the actual SELECT under the same session-only execution cap.
    begin=time.perf_counter()
    try:x.execute(query,params);x.fetchall()
    except Exception as error:
     if getattr(error,'args',[None])[0]!=3024:raise
     record['status']='execution_limit_exceeded';record['confirmedSelectMysqlError']=3024
    record['confirmedSelectMs']=round((time.perf_counter()-begin)*1000,2)
   results['queries'][name]=record
 save('sql-plans.json',results);print('Saved real MySQL EXPLAIN ANALYZE plans',flush=True)

def tokens():
 config=load();users=config['loadUsers'];private=PRIVATE/('tokens-'+config['database']+'.json')
 if private.exists():return json.loads(private.read_text())
 result=[]
 # Provisioning only: direct loopback Identity login avoids treating the auth IP brute-force
 # limit as the data-read capacity test. All measured reads still go through the Gateway.
 for user in users:
  code,body,_=stack.request(18000,'/api/v1/auth/token','POST',{'username':user['username'],'password':config['password']})
  if code!=200:raise RuntimeError('Synthetic login failed with HTTP '+str(code))
  result.append({'token':body['result']['token'],'owner':user['owner']})
 private.write_text(json.dumps(result));private.chmod(0o600);return result

def digest():
 with connect() as c,c.cursor() as x:
  x.execute("SELECT DIGEST,DIGEST_TEXT,COUNT_STAR,SUM_TIMER_WAIT,SUM_ROWS_EXAMINED,SUM_ROWS_SENT,SUM_NO_INDEX_USED FROM performance_schema.events_statements_summary_by_digest WHERE SCHEMA_NAME=%s",(load()['database'],))
  return {row[0]:list(row[1:]) for row in x.fetchall()}

def sample(path,identity):
 started=time.perf_counter();conn=http.client.HTTPConnection('127.0.0.1',18888,timeout=20)
 result={'status':0,'bytes':0,'rows':0,'valid':False}
 try:
  conn.request('GET',path,headers={'Authorization':'Bearer '+identity['token']})
  r=conn.getresponse();raw=r.read(2*1024*1024+1);result.update(status=r.status,bytes=len(raw))
  if len(raw)>2*1024*1024:result['error']='response_byte_cap';return result
  if r.status!=200:result['error']='HTTP_'+str(r.status);return result
  payload=json.loads(raw);body=payload.get('result',payload.get('data',{}))
  if r.status==200:
   content=body['content'];result['rows']=len(content)
   result['valid']=len(content)<=20 and all(row.get('customerId')==identity['owner'] for row in content)
  else:result['error']='HTTP_'+str(r.status)
 except (OSError,ValueError,KeyError,TypeError) as error:result['error']=type(error).__name__
 finally:result['ms']=(time.perf_counter()-started)*1000;conn.close()
 return result

def load_test():
 plans=json.loads((OUT/'sql-plans.json').read_text())
 if plans.get('datasetRows')!=load()['rows']:raise RuntimeError('Run current bounded plans to completion first')
 identities=tokens();before=digest();results=[]
 pid=load()['pids']['api-gateway']
 environment=dict(item.decode().split('=',1) for item in (pathlib.Path('/proc')/str(pid)/'environ').read_bytes().split(b'\0') if b'=' in item)
 peer_limit=int(environment.get('GATEWAY_PUBLIC_REQUESTS','300'))
 principal_limit=int(environment.get('GATEWAY_USER_REQUESTS','120'))
 if environment.get('GATEWAY_RATE_LIMIT_ENABLED','true').lower()!='true':raise RuntimeError('Keep rate-limit protection enabled; adjust only the diagnostic peer quota')
 mode='default-policy' if peer_limit==300 else 'diagnostic'
 tests=[('shipment_page',lambda u:f"/api/v1/shipments/customer/{u['owner']}/page?page=0&size=20"),
        ('payment_search',lambda u:'/api/v1/payments/page?page=0&size=20&q=kw00420'),
        ('shipment_search',lambda u:f"/api/v1/shipments/customer/{u['owner']}/page?page=0&size=20&q=kw00420"),
        ('shipment_deep_page',lambda u:f"/api/v1/shipments/customer/{u['owner']}/page?page=1000&size=20")]
 scenario=os.environ.get('QUERY_AUDIT_SCENARIO')
 if scenario:
  tests=[case for case in tests if case[0]==scenario]
  if not tests:raise ValueError('Unknown QUERY_AUDIT_SCENARIO')
 suffix='-'+scenario if scenario else ''
 def persist():
  save('http-load-'+mode+suffix+'.json',{'kind':'closed-loop, no think time; one HTTP connection per request; not a user-capacity guarantee','peerQuotaPerMinute':peer_limit,'principalQuotaPerMinute':principal_limit,'mode':mode,'warmup':3,'samplesPerClient':5,'results':results})
 for name,path in tests:
  if name=='shipment_search' and plans['queries']['shipment_search_rows']['status']!='completed':
   results.append({'scenario':name,'skippedRamp':True,'reason':'Single real query exceeded 5000 ms; unsafe to amplify into 20–100 simultaneous scans. See sql-plans.json.'});persist();print('Search ramp stopped by the single-query execution guard',flush=True);continue
  for concurrency in [20,50,100]:
   warm=[sample(path(u),u) for u in identities[:3]]
   if not all(r['status']==200 and r['valid'] for r in warm):
    results.append({'scenario':name,'concurrency':concurrency,'warmupFailed':warm});persist();break
   barrier=threading.Barrier(concurrency)
   def worker(i):
    user=identities[i];barrier.wait();return [sample(path(user),user) for _ in range(5)]
   begin=time.perf_counter()
   with concurrent.futures.ThreadPoolExecutor(max_workers=concurrency) as pool:
    rows=[r for group in pool.map(worker,range(concurrency)) for r in group]
   elapsed=time.perf_counter()-begin;times=sorted(r['ms'] for r in rows);statuses={str(code):sum(r['status']==code for r in rows) for code in sorted({r['status'] for r in rows})}
   record={'scenario':name,'concurrency':concurrency,'requests':len(rows),'seconds':round(elapsed,3),'requestsPerSecond':round(len(rows)/elapsed,2),'successfulRequestsPerSecond':round(sum(r['status']==200 and r['valid'] for r in rows)/elapsed,2),'p50Ms':round(statistics.median(times),2),'p95Ms':round(times[math.ceil(.95*len(times))-1],2),'p99Ms':round(times[math.ceil(.99*len(times))-1],2),'statuses':statuses,'invalidResponses':sum(not r['valid'] for r in rows),'meanBytes':round(statistics.mean(r['bytes'] for r in rows)),'maxBytes':max(r['bytes'] for r in rows),'errorKinds':sorted({r['error'] for r in rows if 'error' in r})}
   results.append(record);persist();print(json.dumps(record),flush=True)
   # Stop ramping an overloaded scenario; do not turn the test into an unlimited stress run.
   if record['invalidResponses']>len(rows)*.05:break
  time.sleep(2)
 after=digest();changes=[]
 for key,row in after.items():
  old=before.get(key,[row[0],0,0,0,0,0]);delta=[row[i]-old[i] for i in range(1,len(row))]
  if delta[0]>0:changes.append({'digest':row[0],'calls':delta[0],'dbTotalMs':round(delta[1]/1e9,2),'rowsExamined':delta[2],'rowsSent':delta[3],'noIndexUsed':delta[4]})
 save('statement-deltas-'+mode+suffix+'.json',sorted(changes,key=lambda r:r['dbTotalMs'],reverse=True)[:30])
 persist()

def hub_probe():
 config=load();hub='AUDIT-HUB-'+config['database'].rsplit('_',1)[-1]
 with connect() as c,c.cursor() as x:
  x.execute("INSERT INTO local_distribution_hub(hub_code,hub_name,company_name,external_system_name,webhook_endpoint,address,district_zone,center_lat,center_lng) VALUES(%s,'Audit Hub','Synthetic','AUDIT','https://example.invalid','Synthetic','TEST',21,105)",(hub,))
  x.execute("INSERT INTO container_cargo_manifest_item(item_code,container_code,hub_code,cargo_name,cargo_category,consignee_name,consignee_phone,delivery_address,delivery_zone_name,delivery_lat,delivery_lng,weight_kg,sla_window,dispatch_status) SELECT CONCAT('H-',shipment_code),'AUDIT-C',%s,IF(shipment_code='LOAD-0000000','rareword','general package'),'GENERAL','Synthetic','000','Synthetic','TEST',21,105,10,'TEST','AT_HUB' FROM shipment ORDER BY shipment_code LIMIT 1000",(hub,))
 code,body,_=stack.request(18000,'/api/v1/auth/token','POST',{'username':config['users']['admin'],'password':config['password']})
 if code!=200:raise RuntimeError('Admin fixture login failed')
 token=body['result']['token'];results=[]
 for q in ['', '&q=rareword']:
  for i in range(3):
   conn=http.client.HTTPConnection('127.0.0.1',18888,timeout=20);begin=time.perf_counter()
   try:
    conn.request('GET','/api/v1/hub-shipper/workspace?hubCode='+hub+q,headers={'Authorization':'Bearer '+token})
    r=conn.getresponse();raw=r.read();payload=json.loads(raw);ws=payload.get('data',{})
    results.append({'query':q or 'no filter','httpStatus':r.status,'ms':round((time.perf_counter()-begin)*1000,2),'bytes':len(raw),'manifestItems':len(ws.get('manifestItems',[]))})
   finally:conn.close()
 save('hub-workspace.json',{'hubItemsSeeded':1000,'samples':results,'pollSecondsFromFrontend':12,'method':'Serial authenticated Gateway requests; not a concurrent hub workload'})
 # Controlled two-connection lock probe; not an estimate of production write throughput.
 other=hub+'-B'
 with connect() as c,c.cursor() as x:
  x.execute("INSERT INTO local_distribution_hub(hub_code,hub_name,company_name,external_system_name,webhook_endpoint,address,district_zone,center_lat,center_lng) SELECT %s,hub_name,company_name,external_system_name,webhook_endpoint,address,district_zone,center_lat,center_lng FROM local_distribution_hub WHERE hub_code=%s",(other,hub))
 locked=connect();locked.autocommit(False)
 with locked.cursor() as x:x.execute('SELECT hub_code FROM local_distribution_hub WHERE hub_code=%s FOR UPDATE',(hub,))
 def acquire(code):
  with connect() as c,c.cursor() as x:
   c.autocommit(False);begin=time.perf_counter();x.execute('SELECT hub_code FROM local_distribution_hub WHERE hub_code=%s FOR UPDATE',(code,));ms=(time.perf_counter()-begin)*1000;c.commit();return round(ms,2)
 with concurrent.futures.ThreadPoolExecutor(max_workers=2) as pool:
  same=pool.submit(acquire,hub);different=pool.submit(acquire,other)
  time.sleep(.3);locked.commit();locked.close()
  save('hub-locks.json',{'controlledHoldMs':300,'sameHubWaitMs':same.result(),'differentHubWaitMs':different.result(),'method':'Actual SELECT FOR UPDATE used by HubWorkflowLock; held deliberately, not full application throughput'})
 print('Saved authenticated hub payload and controlled lock probe',flush=True)

def diagnostic_gateway():
 stack.restart_service('api-gateway',{'GATEWAY_PUBLIC_REQUESTS':'100000'})
 for _ in range(60):
  try:
   if stack.request(18888,'/livez')[0]==200:
    print('Diagnostic Gateway ready: peer quota raised only on the owned loopback fixture; auth retained',flush=True);return
  except OSError:pass
  time.sleep(.5)
 raise RuntimeError('Owned Gateway did not become live')

def main():
 p=argparse.ArgumentParser(description=__doc__);p.add_argument('phase',choices=['start','seed','plans','load','hub','diagnostic-gateway','stop']);p.add_argument('--rows',type=int,default=50000);a=p.parse_args()
 if a.phase=='start':start()
 elif a.phase=='seed':seed(a.rows)
 elif a.phase=='plans':sql_evidence()
 elif a.phase=='load':load_test()
 elif a.phase=='hub':hub_probe()
 elif a.phase=='diagnostic-gateway':diagnostic_gateway()
 else:stack.stop()
if __name__=='__main__':main()
