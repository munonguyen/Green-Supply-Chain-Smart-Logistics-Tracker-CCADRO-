#!/usr/bin/env python3
"""Owned loopback fixture only; compare hardened SQL/HTTP against the committed audit baseline."""
import argparse, concurrent.futures, datetime, http.client, importlib.util, json, math, os, pathlib, statistics, threading, time
ROOT=pathlib.Path(__file__).resolve().parents[1]
spec=importlib.util.spec_from_file_location('audit',ROOT/'scripts/audit-query-concurrency.py');a=importlib.util.module_from_spec(spec);spec.loader.exec_module(a)
a.OUT=ROOT/'docs/performance/query-hardening/evidence'

def start():
 import socket
 for port in [18000,18001,18002,18003,18004,18020,18888,19888]:
  with socket.socket() as check:
   try:check.bind(('127.0.0.1',port))
   except OSError:raise RuntimeError('Port occupied; refusing to replace another process: '+str(port))
 original=a.stack.subprocess.Popen
 def spawn(args,*args2,**kwargs):
  env=kwargs.get('env')
  if env is not None and str(args[0]).endswith('/java'):
   env=dict(env);env.update(SPRING_DATASOURCE_HIKARI_MAXIMUM_POOL_SIZE='6',SPRING_DATASOURCE_HIKARI_MINIMUM_IDLE='1');kwargs['env']=env
  return original(args,*args2,**kwargs)
 a.stack.subprocess.Popen=spawn
 try:a.stack.start()
 finally:a.stack.subprocess.Popen=original
 config=a.load();config.update(poolSize=6,minimumIdle=1);a.stack.STATE.write_text(json.dumps(config))
 import hashlib,subprocess
 jars={name:hashlib.sha256((ROOT/'backend'/name/'target'/(name+'-0.1.0-SNAPSHOT.jar')).read_bytes()).hexdigest() for name in a.stack.SERVICES+['api-gateway']}
 a.save('environment.json',{'applicationCommit':subprocess.check_output(['git','rev-parse','HEAD'],cwd=ROOT,text=True).strip(),'timestampUtc':datetime.datetime.now(datetime.timezone.utc).isoformat(),'jarSha256':jars,'businessServices':a.stack.SERVICES,'gateway':True,'mysqlPoolMax':6,'mysqlMinimumIdle':1,'cpuMax':pathlib.Path('/sys/fs/cgroup/cpu.max').read_text().strip(),'memoryMax':pathlib.Path('/sys/fs/cgroup/memory.max').read_text().strip(),'heapPerJvm':'192MiB','transport':'loopback HTTP; new connection per request','dependencies':'MySQL and Redis real; providers, GPS, Kafka and SSE fan-out excluded'})
 print('Owned hardened stack started; pools=6/min1; product Gateway limits retained',flush=True)

def seed():
 import uuid
 config=a.load();prefix='load_'+config['database'].rsplit('_',1)[-1]+'_'
 with a.connect() as c,c.cursor() as x:
  x.execute('SELECT COUNT(*) FROM users WHERE LEFT(username,%s)=%s',(len(prefix),prefix));count=x.fetchone()[0]
 if count==0:a.seed(0);config=a.load()
 elif count!=100:raise RuntimeError('Expected exactly 100 owned synthetic load identities')
 statement="""INSERT INTO shipment(id,shipment_code,customer_id,origin_name,origin_address,origin_geom,destination_name,destination_address,destination_geom,cargo_weight_tons,status,created_at,is_deleted)
 VALUES(%s,%s,%s,%s,'Synthetic origin',ST_GeomFromText('POINT(106.7 10.8)',4326,'axis-order=long-lat'),%s,'Synthetic destination',ST_GeomFromText('POINT(106.8 10.9)',4326,'axis-order=long-lat'),5,%s,%s,%s)"""
 payment="""INSERT INTO payment_transactions(transaction_code,invoice_number,shipment_code,customer_id,customer_name,payment_method,base_freight_vnd,total_amount_vnd,payment_status,created_at,is_deleted)
 VALUES(%s,%s,%s,%s,%s,'BANK_TRANSFER',1000000,1100000,'PENDING',%s,%s)"""
 begin=time.perf_counter()
 with a.connect() as c,c.cursor() as x:
  c.autocommit(False)
  x.execute("SELECT COUNT(*),MAX(CAST(SUBSTRING(shipment_code,6) AS UNSIGNED)) FROM shipment WHERE shipment_code LIKE 'LOAD-%'");done,last=x.fetchone()
  x.execute("SELECT COUNT(*) FROM payment_transactions WHERE transaction_code LIKE 'LOAD-TX-%'");assert x.fetchone()[0]==done
  assert done<=50000 and (not done or last==done-1), 'Refuse a non-contiguous synthetic dataset'
  resumed=done;now=datetime.datetime(2026,12,1)
  head,values=statement.split('VALUES',1)
  payment_head,payment_values=payment.split('VALUES',1)
  # PyMySQL cannot batch VALUES containing spatial functions automatically. Bind/escape
  # each tuple with its DB driver, then send one bounded 500-row INSERT per transaction.
  for offset in range(done,50000,500):
   shipments=[];payments=[]
   for i in range(offset,min(offset+500,50000)):
    owner='QA-A' if i%2==0 else 'QA-B';code=f'LOAD-{i:07d}';keyword=f'kw{i:05d}';created=now+datetime.timedelta(seconds=i);deleted=i%31==0
    shipments.append((str(uuid.uuid4()),code,owner,'Kho Hà Nội '+keyword,'Cảng Hải Phòng '+keyword,'PENDING' if i%3 else 'PLANNED',created,deleted))
    payments.append((f'LOAD-TX-{i:07d}',f'LOAD-INV-{i:07d}',code,owner,'Doanh nghiệp '+keyword,created,deleted))
   x.execute(head+'VALUES '+','.join(x.mogrify(values,row) for row in shipments));x.execute(payment_head+'VALUES '+','.join(x.mogrify(payment_values,row) for row in payments));c.commit()
  x.execute("SELECT COUNT(*) FROM container WHERE container_code LIKE 'LOAD-C-%'");containers=x.fetchone()[0]
  if containers==0:
   x.execute("INSERT INTO container(container_code,container_type,status,tare_weight_tons,max_payload_tons) SELECT CONCAT('LOAD-C-',LPAD(n,7,'0')),'DRY_20FT','AVAILABLE',2,25 FROM (SELECT ROW_NUMBER() OVER() AS n FROM shipment LIMIT 10000) seeded");c.commit()
  else:assert containers==10000
  x.execute('SELECT username,customer_id FROM users WHERE LEFT(username,%s)=%s ORDER BY username',(len(prefix),prefix));config['loadUsers']=[{'username':r[0],'owner':r[1]} for r in x.fetchall()]
  assert len(config['loadUsers'])==100
  x.execute('ANALYZE TABLE shipment,payment_transactions,container')
  counts={}
  for table in ['shipment','payment_transactions','container']:
   x.execute('SELECT COUNT(*) FROM '+table);counts[table]=x.fetchone()[0]
  assert counts=={'shipment':50000,'payment_transactions':50000,'container':10000}
  config['rows']=50000;a.stack.STATE.write_text(json.dumps(config))
 a.save('dataset-check.json',{'rows':counts,'identities':100,'resumedCommittedShipments':resumed,'remainingSeedSeconds':round(time.perf_counter()-begin,3),'insertion':'500 rows per transaction; same synthetic values/distribution as baseline audit'})
 print('Verified 50000 shipments + 50000 payments + 10000 containers and 100 synthetic identities',flush=True)

def tokens():
 # JWT claims are used only to decide when to re-login to this private fixture.
 # Authorization and signature checks remain on the real server for every measured read.
 import base64
 cache=a.PRIVATE/('tokens-'+a.load()['database']+'.json')
 if cache.exists():
  identities=json.loads(cache.read_text())
  try:valid=bool(identities) and all(json.loads(base64.urlsafe_b64decode(row['token'].split('.')[1]+'=='))['exp']>time.time()+600 for row in identities)
  except (ValueError,KeyError,TypeError):valid=False
  if not valid:cache.unlink()
 return a.tokens()

def plans():
 # Keep the original report untouched, and profile the SQL actually used by this change.
 term='%kw00420%';owner='QA-A'
 derived="""SELECT id FROM shipment WHERE search_document LIKE %s ESCAPE '!' AND customer_id=%s UNION SELECT assigned_shipment_id AS id FROM container WHERE NOT is_deleted AND assigned_shipment_id IS NOT NULL AND search_document LIKE %s ESCAPE '!' UNION SELECT linked.id FROM shipment linked JOIN container c ON c.assigned_shipment_code=linked.shipment_code WHERE c.assigned_shipment_id IS NULL AND NOT c.is_deleted AND c.search_document LIKE %s ESCAPE '!'"""
 shipment='SELECT s.* FROM shipment s JOIN ('+derived+') matched ON matched.id=s.id WHERE NOT s.is_deleted AND s.customer_id=%s'
 payment="SELECT p.* FROM payment_transactions p FORCE INDEX (ix_payment_transactions_customer_id_page) WHERE NOT p.is_deleted AND p.customer_id=%s AND p.search_document LIKE %s ESCAPE '!'"
 queries={'shipment_search_rows':(shipment+' ORDER BY s.created_at DESC,s.id DESC LIMIT 21',(term,owner,term,term,owner)), 'shipment_search_count':('SELECT COUNT(*) FROM ('+shipment+') counted',(term,owner,term,term,owner)), 'payment_search_rows':(payment+' ORDER BY p.created_at DESC,p.id DESC LIMIT 21',(owner,term)), 'payment_search_count':('SELECT COUNT(*) FROM ('+payment+') counted',(owner,term))}
 results={'datasetRows':a.load()['rows'],'queries':{}}
 with a.connect() as c,c.cursor() as x:
  x.execute('SELECT VERSION(),@@max_connections,@@innodb_buffer_pool_size');results['server']=x.fetchone()
  x.execute('SET SESSION max_execution_time=3000')
  x.execute("SELECT created_at,id FROM shipment WHERE NOT is_deleted AND customer_id=%s ORDER BY created_at DESC,id DESC LIMIT 1 OFFSET 19999",(owner,));at,identifier=x.fetchone()
  queries['shipment_deep_cursor']=("SELECT s.* FROM shipment s WHERE NOT s.is_deleted AND s.customer_id=%s AND (s.created_at<%s OR(s.created_at=%s AND s.id<%s)) ORDER BY s.created_at DESC,s.id DESC LIMIT 21",(owner,at,at,identifier))
  queries['payment_exact_shipment']=("SELECT p.* FROM payment_transactions p WHERE NOT p.is_deleted AND p.customer_id=%s AND p.shipment_code=%s ORDER BY p.created_at DESC,p.id DESC LIMIT 21",(owner,'LOAD-0000002'))

  for name,(sql,params) in queries.items():
   before=time.perf_counter();x.execute('EXPLAIN FORMAT=JSON '+sql,params);plan=json.loads(x.fetchone()[0]);x.execute('EXPLAIN ANALYZE '+sql,params);analyze=x.fetchall()
   results['queries'][name]={'sql':sql,'params':params,'explainJson':plan,'explainAnalyze':analyze,'ms':round((time.perf_counter()-before)*1000,2)}
 a.save('sql-plans.json',results);print('Saved application SQL plans',flush=True)

def load_test(exact=False,steady=False):
 users=tokens();results=[];before=a.digest();kind=('exact' if exact else 'slice')+('-steady' if steady else '');suffix='' if exact else '&includeTotal=false'
 import base64
 anchors={}
 if not exact:
  with a.connect() as c,c.cursor() as x:
   for owner in ['QA-A','QA-B']:
    x.execute("SELECT created_at,id FROM shipment WHERE NOT is_deleted AND customer_id=%s ORDER BY created_at DESC,id DESC LIMIT 1 OFFSET 19999",(owner,));at,identifier=x.fetchone()
    anchors[owner]=base64.urlsafe_b64encode((at.isoformat()+'Z|'+identifier).encode()).decode().rstrip('=')

 tests=[('shipment_page',lambda u:f"/api/v1/shipments/customer/{u['owner']}/page?page=0&size=20"+suffix),('payment_search',lambda u:'/api/v1/payments/page?page=0&size=20&q=kw00420'+suffix),('shipment_search',lambda u:f"/api/v1/shipments/customer/{u['owner']}/page?page=0&size=20&q=kw00420"+suffix),('shipment_deep_page',lambda u:f"/api/v1/shipments/customer/{u['owner']}/page?page=1000&size=20"+suffix+('' if exact else '&after='+anchors[u['owner']]))]
 scenario=os.environ.get('QUERY_AUDIT_SCENARIO');tests=[case for case in tests if not scenario or case[0]==scenario]
 def persist():a.save('http-load-'+kind+('-'+scenario if scenario else '')+'.json',{'timestampUtc':datetime.datetime.now(datetime.timezone.utc).isoformat(),'poolMax':6,'minimumIdle':1,'peerQuotaPerMinute':12000,'principalQuotaPerMinute':120,'includeTotal':exact,'warmupRequestsPerStep':3,'requestsPerClient':5,'tokenPolicy':'Private fixture logins refreshed between scenarios when less than 10 minutes validity remains; logins excluded from timed HTTP reads','scenarioIsolation':('No restart; 16s circuit recovery, 20 sequential warmup reads and 5s quiet per endpoint' if steady else 'Gateway restarted between endpoint scenarios; never within the 20/50/100 ramp'),'kind':'closed-loop; no think time; one new loopback connection/request; synthetic data; not a production user-capacity claim','results':results})
 for name,path in tests:
  users=tokens()
  if steady:
   time.sleep(16)
   prewarm=[a.sample(path(users[i%len(users)]),users[i%len(users)]) for i in range(20)]
   if not all(r['valid'] for r in prewarm):
    results.append({'scenario':name,'steadyWarmupFailed':prewarm});persist();continue
   time.sleep(5)
  else:
   a.stack.restart_service('api-gateway')
   deadline=time.monotonic()+180
   while time.monotonic()<deadline:
    try:
     if a.stack.request(18888,'/livez')[0]==200:break
    except OSError:pass
    time.sleep(.5)
   else:raise RuntimeError('Owned Gateway failed to restart between independent scenarios')
  for clients in [20,50,100]:
   warm=[a.sample(path(u),u) for u in users[:3]]
   if not all(r['valid'] for r in warm):results.append({'scenario':name,'concurrency':clients,'warmupFailed':warm});persist();break
   barrier=threading.Barrier(clients)
   def worker(i):
    barrier.wait();return [a.sample(path(users[i]),users[i]) for _ in range(5)]
   begin=time.perf_counter()
   with concurrent.futures.ThreadPoolExecutor(max_workers=clients) as pool:rows=[r for group in pool.map(worker,range(clients)) for r in group]
   elapsed=time.perf_counter()-begin;times=sorted(r['ms'] for r in rows)
   record={'scenario':name,'concurrency':clients,'requests':len(rows),'seconds':round(elapsed,3),'successfulRequestsPerSecond':round(sum(r['valid'] for r in rows)/elapsed,2),'p50Ms':round(statistics.median(times),2),'p95Ms':round(times[math.ceil(.95*len(times))-1],2),'statuses':{str(code):sum(r['status']==code for r in rows) for code in sorted({r['status'] for r in rows})},'invalidResponses':sum(not r['valid'] for r in rows),'meanBytes':round(statistics.mean(r['bytes'] for r in rows)),'errorKinds':sorted({r['error'] for r in rows if 'error' in r})}
   successful=sorted(r['ms'] for r in rows if r['valid'])
   record['p95SuccessfulMs']=round(successful[math.ceil(.95*len(successful))-1],2) if successful else None
   results.append(record);persist();print(json.dumps(record),flush=True)
   if record['invalidResponses']>len(rows)*.05:break
  # Respect circuit recovery between different diagnostic scenarios, without hiding failures in a scenario.
  time.sleep(2)
 changes=[]
 for key,row in a.digest().items():
  old=before.get(key,[row[0],0,0,0,0,0]);delta=[row[i]-old[i] for i in range(1,len(row))]
  if delta[0]>0:changes.append({'digest':row[0],'calls':delta[0],'dbTotalMs':round(delta[1]/1e9,2),'rowsExamined':delta[2],'rowsSent':delta[3]})
 a.save('statement-deltas-'+kind+('-'+scenario if scenario else '')+'.json',sorted(changes,key=lambda row:row['dbTotalMs'],reverse=True)[:30])

def refresh_environment():
 import hashlib,subprocess
 file=a.OUT/'environment.json'
 previous=json.loads(file.read_text())
 archive=a.OUT/'diagnostic-kafka-observation'/'initial-environment.json'
 if not archive.exists():archive.write_text(json.dumps(previous,indent=2)+'\n')
 previous['applicationCommit']=subprocess.check_output(['git','rev-parse','HEAD'],cwd=ROOT,text=True).strip()
 previous['timestampUtc']=datetime.datetime.now(datetime.timezone.utc).isoformat()
 previous['jarSha256']={name:hashlib.sha256((ROOT/'backend'/name/'target'/(name+'-0.1.0-SNAPSHOT.jar')).read_bytes()).hexdigest() for name in a.stack.SERVICES+['api-gateway']}
 previous['runtimeUpdate']='Identity and Payment restarted after grant fetch/Kafka-off fixes; no optional provider traffic; same database and synthetic rows.'
 a.save('environment.json',previous)

def correctness():
 from urllib.parse import urlencode
 users=tokens();alice=next(u for u in users if u['owner']=='QA-A');bob=next(u for u in users if u['owner']=='QA-B');checks=[]
 def page(label,path,user,expected=None,exact=False):
  code,body,_=a.stack.request(18888,path,token=user['token']);assert code==200,(label,code,body)
  value=body['result'];rows=value['content'];assert len(rows)<=20 and all(row['customerId']==user['owner'] for row in rows)
  if expected is not None:assert len(rows)==expected,(label,rows)
  if exact:assert value['totalElements']>=len(rows)
  else:assert value.get('totalElements') is None and value.get('totalPages') is None
  checks.append({'case':label,'status':code,'rows':len(rows)});return value
 base='/api/v1/shipments/customer/QA-A/page?size=20'
 first=page('shipment exact default remains compatible',base,alice,20,True)
 sliced=page('shipment slice same first rows',base+'&includeTotal=false',alice,20)
 assert [r['id'] for r in first['content']]==[r['id'] for r in sliced['content']] and sliced['hasNext']
 second=page('stable next page',base+'&includeTotal=false&page=1',alice,20)
 assert not {r['id'] for r in first['content']}&{r['id'] for r in second['content']}
 assert sliced.get('nextCursor'), 'A no-count shipment page must provide a continuation'
 continued=page('seek page equals offset page',base+'&includeTotal=false&page=1&'+urlencode({'after':sliced['nextCursor']}),alice,20)
 assert [r['id'] for r in second['content']]==[r['id'] for r in continued['content']]
 page('cursor cannot bypass other customer scope','/api/v1/shipments/customer/QA-B/page?size=20&includeTotal=false&'+urlencode({'after':sliced['nextCursor']}),bob,20)
 for suffix in ['&includeTotal=false&after=invalid','&after='+sliced['nextCursor']]:
  code,_,_=a.stack.request(18888,base+suffix,token=alice['token']);assert code==400,code;checks.append({'case':'invalid cursor or exact-count combination rejected','status':code})

 for q,expected in [('kw00420',1),('Ha Noi kw00420',1),('%_',0)]:page('shipment bound terms '+q,base+'&includeTotal=false&'+urlencode({'q':q}),alice,expected)
 page('shipment keyword isolated from other owner','/api/v1/shipments/customer/QA-B/page?size=20&includeTotal=false&q=kw00420',bob,0)
 page('exact shipment filter retains selective access','/api/v1/payments/page?size=20&includeTotal=false&shipmentCode=LOAD-0000002',alice,1)
 for user,count in [(alice,1),(bob,0)]:page('payment owner keyword '+user['owner'],'/api/v1/payments/page?size=20&includeTotal=false&q=kw00420',user,count)
 page('payment bound wildcard is literal','/api/v1/payments/page?size=20&includeTotal=false&'+urlencode({'q':'%_'}),alice,0)
 for path in ['/api/v1/shipments/customer/QA-B/page','/api/v1/payments/page?customerId=QA-B']:
  code,_,_=a.stack.request(18888,path,token=alice['token']);assert code==403,(path,code);checks.append({'case':'cross-owner rejected '+path,'status':code})
 with a.connect() as c,c.cursor() as x:
  x.execute("SELECT created_at,id FROM shipment WHERE NOT is_deleted AND customer_id='QA-A' ORDER BY created_at DESC,id DESC LIMIT 1 OFFSET 19999");at,identifier=x.fetchone()
  x.execute("SELECT id FROM shipment WHERE NOT is_deleted AND customer_id='QA-A' ORDER BY created_at DESC,id DESC LIMIT 20 OFFSET 20000");wanted=[row[0] for row in x.fetchall()]
 import base64
 anchor=base64.urlsafe_b64encode((at.isoformat()+'Z|'+identifier).encode()).decode().rstrip('=')
 deep=page('seek page 1000 matches ordered DB IDs',base+'&includeTotal=false&page=1000&'+urlencode({'after':anchor}),alice,20)
 assert [row['id'] for row in deep['content']]==wanted
 # Equal timestamps must use the ID tie-breaker without skipping or repeating a row.
 with a.connect() as c,c.cursor() as x:
  x.execute("SELECT id,created_at FROM shipment WHERE NOT is_deleted AND customer_id='QA-A' ORDER BY created_at DESC,id DESC LIMIT 2");tied=x.fetchall()
  x.execute('UPDATE shipment SET created_at=%s WHERE id IN (%s,%s)',(tied[0][1],tied[0][0],tied[1][0]))
 try:
  small=base.replace('size=20','size=1')+'&includeTotal=false'
  top=page('cursor equal-time first row',small,alice,1)
  following=page('cursor equal-time next row',small+'&page=1&'+urlencode({'after':top['nextCursor']}),alice,1)
  assert top['content'][0]['id']!=following['content'][0]['id']
  assert {top['content'][0]['id'],following['content'][0]['id']}=={row[0] for row in tied}
 finally:
  with a.connect() as c,c.cursor() as x:
   for identifier,created in tied:x.execute('UPDATE shipment SET created_at=%s WHERE id=%s',(created,identifier))
 # Role/session revocation must remain live after reducing authentication query count.
 import base64
 claims=json.loads(base64.urlsafe_b64decode(alice['token'].split('.')[1]+'=='))
 with a.connect() as c,c.cursor() as x:
  x.execute('SELECT id FROM users WHERE username=%s',(claims['sub'],));user_id=x.fetchone()[0]
 try:
  with a.connect() as c,c.cursor() as x:x.execute('UPDATE user_sessions SET revoked=true WHERE id=%s',(claims['sid'],))
  code,_,_=a.stack.request(18888,base,token=alice['token']);assert code==401,code
  checks.append({'case':'revoked session still rejected after query optimization','status':code})
 finally:
  with a.connect() as c,c.cursor() as x:x.execute('UPDATE user_sessions SET revoked=false WHERE id=%s',(claims['sid'],))
 try:
  with a.connect() as c,c.cursor() as x:x.execute("UPDATE user_roles SET role_name='DRIVER' WHERE user_id=%s AND role_name='CUSTOMER'",(user_id,))
  code,_,_=a.stack.request(18888,base,token=alice['token']);assert code==403,code
  checks.append({'case':'current DB role overrides old JWT role','status':code})
 finally:
  with a.connect() as c,c.cursor() as x:x.execute("UPDATE user_roles SET role_name='CUSTOMER' WHERE user_id=%s AND role_name='DRIVER'",(user_id,))
 page('restored session and role remain usable',base+'&includeTotal=false',alice,20)
 # Exercise linked-container matching through the actual controller, including ID precedence.
 prefix='PARITY-'+a.load()['database'].rsplit('_',1)[-1]
 with a.connect() as c,c.cursor() as x:
  x.execute("SELECT id FROM shipment WHERE shipment_code='LOAD-0000002'");shipment=x.fetchone()[0]
  for tail,label,identifier,code,deleted in [('A','parity-id',shipment,'LOAD-0000003',False),('B','parity-fallback',None,'LOAD-0000002',False),('C','parity-deleted',None,'LOAD-0000002',True)]:
   x.execute("INSERT INTO container(container_code,owner_name,container_type,status,tare_weight_tons,max_payload_tons,assigned_shipment_id,assigned_shipment_code,is_deleted) VALUES(%s,%s,'DRY_20FT','AVAILABLE',2,25,%s,%s,%s)",(prefix+tail,label,identifier,code,deleted))
 try:
  for q,count in [('parity-id',1),('parity-fallback',1),('parity-deleted',0),('parity',1),('kw00002 parity-id',1)]:page('actual linked container '+q,base+'&includeTotal=false&'+urlencode({'q':q}),alice,count)
  page('ID takes precedence over mismatched shipment code','/api/v1/shipments/customer/QA-B/page?includeTotal=false&q=parity-id',bob,0)
 finally:
  with a.connect() as c,c.cursor() as x:x.execute('DELETE FROM container WHERE container_code IN (%s,%s,%s)',tuple(prefix+tail for tail in ['A','B','C']))
 config=a.load();code,body,_=a.stack.request(18000,'/api/v1/auth/token','POST',{'username':config['users']['admin'],'password':config['password']});assert code==200
 admin=body['result']['token'];admin_rows=[]
 for query in ['','&customerId=']:
  code,body,_=a.stack.request(18888,'/api/v1/payments/page?includeTotal=false'+query,token=admin);assert code==200;admin_rows.append([row['id'] for row in body['result']['content']])
 assert admin_rows[0]==admin_rows[1];checks.append({'case':'blank admin owner preserves unfiltered page','status':200})
 code,_,_=a.stack.request(18888,'/api/v1/assets/shipper-hubs/auto-dispatch','POST',token=admin);assert code==410,code
 checks.append({'case':'legacy hub write cannot bypass canonical guards','status':code})
 # Inspect effective runtime configuration, not only YAML text.
 metrics={}
 for name in ['identity-introspection','shipment-service','payment-service']:
  path='/actuator/metrics/resilience4j.bulkhead.max.allowed.concurrent.calls?'+urlencode({'tag':'name:'+name})
  code,body,_=a.stack.request(19888,path)
  assert code==200,(path,code);value=body['measurements'][0]['value'];assert value==128,(name,value);metrics[name]=value
 import subprocess
 threads=subprocess.check_output([str(pathlib.Path(os.environ.get('JAVA_HOME','/workspace/ccadro-jdk'))/'bin/jcmd'),str(a.load()['pids']['payment-service']),'Thread.print'],text=True)
 no_kafka_admin='kafka-admin-client-thread' not in threads
 assert no_kafka_admin, 'Kafka disabled must not spawn an Admin client retry loop'
 before=a.digest();code,_,_=a.stack.request(18888,base+'&includeTotal=false',token=alice['token']);assert code==200
 selects=[]
 for key,row in a.digest().items():
  old=before.get(key,[row[0],0,0,0,0,0]);calls=row[1]-old[1]
  if calls and row[0].upper().startswith('SELECT') and any(word in row[0].upper() for word in ['USER','ROLE','PERMISSION']):selects.append({'sqlDigest':row[0],'calls':calls,'rowsExamined':row[3]-old[3]})
 a.save('identity-query-after.json',{'status':code,'selects':selects})
 refresh_environment()
 a.save('correctness.json',{'checks':checks,'effectiveBulkheadConcurrency':metrics,'poolMax':6,'minimumIdle':1,'paymentKafkaDisabledHasNoAdminThread':no_kafka_admin})
 print('Verified real Gateway/SQL pagination, ownership, search escaping and effective bulkhead limit',flush=True)

def hub():
 # Reuse the baseline seeder and preserve its legacy-path probe, then measure the new endpoint.
 time.sleep(16) # Let the previous burst's circuit recover before independent payload samples.
 a.hub_probe();config=a.load();hub='AUDIT-HUB-'+config['database'].rsplit('_',1)[-1]
 legacy=json.loads((a.OUT/'hub-workspace.json').read_text());legacy.update(pollSecondsFromFrontend=30,legacyEndpoint=True);a.save('hub-workspace.json',legacy)
 locks=json.loads((a.OUT/'hub-locks.json').read_text());locks['interpretation']='Hub row mutex remains for range assignment only. Shipper-granularity workflow locks are verified by HubWorkflowSqlTest; this SQL probe is not a full write-throughput test.';a.save('hub-locks.json',locks)
 status,body,_=a.stack.request(18000,'/api/v1/auth/token','POST',{'username':config['users']['admin'],'password':config['password']});assert status==200
 token=body['result']['token'];rows=[]
 for query in ['', '&q=rareword','&manifestItemsPage=1']:
  for _ in range(3):
   connection=http.client.HTTPConnection('127.0.0.1',18888,timeout=20);begin=time.perf_counter()
   try:
    connection.request('GET','/api/v1/hub-shipper/workspace/page?hubCode='+hub+query,headers={'Authorization':'Bearer '+token});r=connection.getresponse();raw=r.read();payload=json.loads(raw);data=payload.get('data',{});workspace=data.get('workspace',{})
    assert r.status==200 and len(workspace.get('manifestItems',[]))<=20,(r.status,payload)
    assert int(data['summary']['totalItems'])==1000
    rows.append({'query':query,'status':r.status,'bytes':len(raw),'manifestItems':len(workspace['manifestItems']),'summaryItems':data['summary']['totalItems'],'pages':data['pages'],'ms':round((time.perf_counter()-begin)*1000,2)})
   finally:connection.close()
 a.save('hub-paged-workspace.json',{'seededItems':1000,'pollSeconds':30,'samples':rows})
 print('Bounded hub responses and whole-scope SQL summary verified',flush=True)

def main():
 parser=argparse.ArgumentParser(description=__doc__);parser.add_argument('phase',choices=['start','seed','plans','load','hub','correctness','stop']);parser.add_argument('--exact',action='store_true');parser.add_argument('--steady',action='store_true');args=parser.parse_args()
 if args.phase=='start':start()
 elif args.phase=='seed':seed()
 elif args.phase=='plans':plans()
 elif args.phase=='load':load_test(args.exact,args.steady)
 elif args.phase=='hub':hub()
 elif args.phase=='correctness':correctness()
 else:a.stack.stop()
if __name__=='__main__':main()
