#!/usr/bin/env python3
"""Compare the current IN/UNION predicate and a materialized JOIN candidate on real MySQL.
Only creates/drops audit_search_* tables in the isolated audit fixture schema. No app code edit.
"""
import importlib.util,json,pathlib,time
ROOT=pathlib.Path(__file__).resolve().parents[1]
spec=importlib.util.spec_from_file_location('audit',ROOT/'scripts/audit-query-concurrency.py');a=importlib.util.module_from_spec(spec);spec.loader.exec_module(a)
def run():
 results=[]
 with a.connect() as c,c.cursor() as x:
  x.execute('SET SESSION max_execution_time=5000')
  for table in ['audit_search_shipment','audit_search_container']:
   x.execute('SHOW TABLES LIKE %s',(table,))
   if x.fetchone():raise RuntimeError('Audit candidate tables already exist; inspect before retry')
  try:
   x.execute('CREATE TABLE audit_search_shipment LIKE shipment');x.execute('CREATE TABLE audit_search_container LIKE container')
   x.execute("INSERT INTO audit_search_shipment(id,shipment_code,customer_id,origin_name,origin_geom,destination_name,destination_geom,cargo_weight_tons,status,is_deleted) SELECT id,shipment_code,customer_id,'general',origin_geom,'general',destination_geom,cargo_weight_tons,status,false FROM shipment ORDER BY shipment_code LIMIT 10")
   x.execute('SELECT id,shipment_code FROM audit_search_shipment ORDER BY shipment_code');ships=x.fetchall()
   x.execute("UPDATE audit_search_shipment SET origin_name=%s WHERE id=%s",("needlealpha literal%token",ships[0][0]))
   x.execute("UPDATE audit_search_shipment SET origin_name='needlebeta' WHERE id=%s",(ships[2][0],))
   x.execute("UPDATE audit_search_shipment SET origin_name='needlealpha',is_deleted=true WHERE id=%s",(ships[8][0],))
   links=[('C-ID',ships[2][0],None,False,'needlealpha'),('C-CODE',None,ships[4][1],False,'needlealpha'),('C-DEL',None,ships[6][1],True,'needlealpha'),('C-OTHER',ships[1][0],None,False,'needlealpha'),('C-PRIORITY',ships[6][0],ships[0][1],False,'needlegamma')]
   for code,identifier,legacy,deleted,word in links:
    x.execute("INSERT INTO audit_search_container(container_code,container_type,tare_weight_tons,max_payload_tons,status,assigned_shipment_id,assigned_shipment_code,is_deleted,owner_name) VALUES(%s,'DRY_20FT',2,25,'AVAILABLE',%s,%s,%s,%s)",(code,identifier,legacy,deleted,word))
   cases=[('QA-A',['needlealpha'],[0,2,4]),('QA-B',['needlealpha'],[1]),('QA-A',['needlealpha','needlebeta'],[2]),('QA-A',['notfound'],[]),('QA-A',['LOAD-0000001'],[]),('QA-A',['%'],[0]),('QA-A',['_'],[]),('QA-A',['needlegamma'],[6])]
   for owner,words,expected in cases:
    base='SELECT s.id FROM audit_search_shipment s';where=' WHERE s.is_deleted=false AND s.customer_id=%s';legacy=base+where;legacy_params=[owner];joins='';new_params=[]
    for index,word in enumerate(words):
     term='%'+word.replace('!','!!').replace('%','!%').replace('_','!_')+'%'
     union="""SELECT id FROM audit_search_shipment WHERE search_document LIKE %s ESCAPE '!' UNION SELECT assigned_shipment_id AS id FROM audit_search_container WHERE NOT is_deleted AND search_document LIKE %s ESCAPE '!' UNION SELECT linked.id FROM audit_search_shipment linked JOIN audit_search_container c ON c.assigned_shipment_code=linked.shipment_code WHERE c.assigned_shipment_id IS NULL AND NOT c.is_deleted AND c.search_document LIKE %s ESCAPE '!'"""
     legacy+=' AND s.id IN ('+union+')';legacy_params += [term]*3
     joins+=' JOIN ('+union+') m'+str(index)+' ON m'+str(index)+'.id=s.id';new_params += [term]*3
    candidate=base+joins+where
    x.execute(legacy,legacy_params);old=sorted(row[0] for row in x.fetchall())
    x.execute(candidate,new_params+[owner]);new=sorted(row[0] for row in x.fetchall())
    want=sorted(ships[i][0] for i in expected);passed=old==new==want
    results.append({'owner':owner,'tokens':words,'oldCount':len(old),'candidateCount':len(new),'expectedCount':len(want),'passed':passed})
    if not passed:raise AssertionError('Candidate changed search semantics: '+str(words))
  finally:
   for table in ['audit_search_container','audit_search_shipment']:x.execute('DROP TABLE IF EXISTS '+table)
 a.save('candidate-contract.json',{'passed':all(row['passed'] for row in results),'checks':len(results),'cases':results,'applicationCodeChanged':False})
 print(json.dumps({'passed':True,'checks':len(results)}))
if __name__=='__main__':run()
