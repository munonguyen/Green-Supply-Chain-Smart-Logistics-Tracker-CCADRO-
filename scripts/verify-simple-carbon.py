#!/usr/bin/env python3
"""Regression on owned JVMs/private synthetic DB. Requires the existing loopback test MySQL and Redis."""
import concurrent.futures
import datetime
import importlib.util
import json
import pathlib
import tempfile
import subprocess
import uuid
import argparse
import time

parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument("--business-guards", action="store_true", help="Include all 11 business services and workflow guard regressions")
args = parser.parse_args()

ROOT=pathlib.Path(__file__).resolve().parents[1]
spec=importlib.util.spec_from_file_location('simple_stack',ROOT/'infra/gateway/real-stack.py')
stack=importlib.util.module_from_spec(spec);spec.loader.exec_module(stack)
stack.STATE=pathlib.Path(tempfile.mkdtemp(prefix='verdant-simple-carbon-'))/'state.json'
if not args.business_guards:
    stack.SERVICES=stack.SERVICES[:6]
tokens={};checks=[];completed=False
def check(label,condition,observed=None):
    checks.append({'check':label,'passed':bool(condition),'observed':observed})
    print(('PASS ' if condition else 'FAIL ')+label,flush=True)
    if not condition:raise AssertionError(label+': '+str(observed))
def request(path,method='GET',body=None,actor='operator'):
    code,data,_=stack.request(18888,'/api/v1'+path,method,body,tokens.get(actor))
    return code,data.get('result'),data

def call(label,path,method='GET',body=None,actor='operator',expected=(200,201)):
    code,result,raw=request(path,method,body,actor)
    check(label,code in expected,{'http':code,'message':raw.get('message') if code not in expected else None})
    return result

def calculation(tid,liters=100):return {'tripId':tid,'calculationType':'POST_TRIP_ACCOUNTING','fuelConsumedLiters':liters,'fuelEvidenceReference':'Synthetic whole-trip tank balance; empty and idle included'}

try:
    stack.start();config=stack.state()
    for actor in ['admin','alice','bob','driver']:
        tokens[actor],_,_=stack.login(config,actor)
        check('real IAM '+actor,True)
    for label,role in [('operator','OPERATOR'),('otherDriver','DRIVER')]:
        username=label.lower()+'_'+uuid.uuid4().hex[:8]
        call('create '+role+' through IAM','/users','POST',{'username':username,'password':config['password'],'email':username+'@example.invalid','roles':[role]},'admin')
        config['users'][label]=username;tokens[label],_,_=stack.login(config,label)
    booking={'shipmentCode':'BOOK-'+uuid.uuid4().hex[:10],'customerId':'QA-A','originName':'Synthetic HCM','originLatitude':10.83,'originLongitude':106.75,'destinationName':'Synthetic Dong Nai','destinationLatitude':10.95,'destinationLongitude':106.82,'cargoWeightTons':5,'cargoType':'Synthetic dry cargo','isHazardous':False,'pickupTimePlanned':'2027-01-01T02:00:00Z','deliveryDeadline':'2027-01-02T02:00:00Z','notes':'Synthetic booking notes','requestedPowertrain':'euro5','containerTypeRequired':'DRY_40FT'}
    key=uuid.uuid4().hex
    def book(payload=booking,request_key=key,actor='alice'):
        return stack.request(18888,'/api/v1/shipments','POST',payload,tokens[actor],{'Idempotency-Key':request_key})
    with concurrent.futures.ThreadPoolExecutor(max_workers=6) as pool:
        replies=list(pool.map(lambda _:book(),range(12)))
    initial_statuses=[r[0] for r in replies]
    def retry_after(response):
        headers={k.lower():v for k,v in response[2].items()}
        return headers.get('retry-after')
    check('concurrent booking gives success or explicit retryable backpressure',
          all(r[0]==200 or (r[0]==503 and retry_after(r) and retry_after(r).isdigit() and 0<int(retry_after(r))<=5) for r in replies),
          {'statuses':initial_statuses})
    # Bounded client retries retain the exact payload and Idempotency-Key. A 500,
    # an unexpected status or a missing Retry-After fails rather than being hidden.
    for index,response in enumerate(replies):
        for attempt in range(3):
            if response[0]!=503:break
            delay=retry_after(response)
            if delay is None or not delay.isdigit() or not 0<int(delay)<=5:break
            time.sleep(int(delay))
            response=book()
        replies[index]=response
    ids={r[1].get('result',{}).get('id') for r in replies}
    check('12 concurrent booking retries create one shipment',all(r[0]==200 for r in replies) and len(ids)==1 and None not in ids,{'initialStatuses':initial_statuses,'finalStatuses':[r[0] for r in replies],'distinctIds':len(ids)})
    persisted=replies[0][1]['result']
    check('booking details round-trip through API',all(persisted.get(k)==booking[k] for k in ['cargoType','isHazardous','pickupTimePlanned','deliveryDeadline','notes','requestedPowertrain','containerTypeRequired']))
    with stack.db(config) as connection,connection.cursor() as cur:
        cur.execute('SELECT cargo_type,booking_notes,requested_powertrain,container_type_required FROM shipment WHERE id=%s',(persisted['id'],))
        check('cargo and booking preferences actually persisted in SQL',cur.fetchone()==tuple(booking[k] for k in ['cargoType','notes','requestedPowertrain','containerTypeRequired']))
    reply=book({**booking,'cargoWeightTons':6})
    check('same request key with changed payload conflicts',reply[0]==409,{'http':reply[0]})
    for invalid in [{'originLatitude':91},{'cargoWeightTons':5.123},{'originName':'x'*201}]:
        reply=book({**booking,**invalid},uuid.uuid4().hex)
        check('invalid booking values rejected before SQL write '+next(iter(invalid)),reply[0] in (400,422),{'http':reply[0]})
    rollback_key=uuid.uuid4().hex
    reply=book(booking,rollback_key)
    check('duplicate shipment code fails without new request record',reply[0] not in (200,201),{'http':reply[0]})
    with stack.db(config) as connection,connection.cursor() as cur:
        cur.execute('SELECT COUNT(*) FROM shipment_booking_request WHERE request_key=%s',(rollback_key,))
        check('failed shipment creation rolls back request claim',cur.fetchone()[0]==0)
        cur.execute('SELECT COUNT(*) FROM shipment WHERE shipment_code=%s',(booking['shipmentCode'],))
        check('exactly one matching SQL shipment persisted',cur.fetchone()[0]==1)
    reply=book({**booking,'shipmentCode':'RETRY-'+uuid.uuid4().hex[:10]},rollback_key)
    check('rolled-back key accepts corrected booking',reply[0]==200,{'http':reply[0]})
    code='SIMPLE-'+uuid.uuid4().hex[:8]
    ship=call('customer creates own shipment','/shipments','POST',{'shipmentCode':code,'customerId':'QA-A','originName':'Synthetic HCM','originLatitude':10.83,'originLongitude':106.75,'destinationName':'Synthetic Dong Nai','destinationLatitude':10.95,'destinationLongitude':106.82,'cargoWeightTons':5,'cargoVolumeM3':10},'alice')
    sid=ship['id']
    call('other customer cannot read shipment','/shipments/customer/QA-A',actor='bob',expected=(403,))
    routes=call('operator plans route','/routing/calculate/'+sid,'POST')
    call('operator selects route','/routing/select','POST',{'shipmentId':sid,'selectedCandidateId':routes[0]['candidateId'],'decisionType':'INITIAL'})
    version=call('selected version','/routing/versions/'+sid+'/active')
    call('operator dispatches vehicle and driver','/shipments/dispatch','POST',{'dispatchCode':code+'-D','shipmentId':sid,'vehicleId':config['vehicle'],'driverId':config['driver'],'assignedRouteVersionId':version['id']})
    trips=call('created trip exists','/tracking/trips');trip=next(t for t in trips if t['shipmentId']==sid);tid=trip['id']
    pod={'tripId':tid,'shipmentId':sid,'recipientName':'Synthetic Receiver','actualDistanceKm':100}
    call('scheduled trip cannot be delivered','/carbon/pod','POST',pod,'driver',(409,))
    call('other driver cannot submit POD','/carbon/pod','POST',pod,'otherDriver',(403,))
    call('scheduled trip cannot be completed','/tracking/trips/'+tid+'/complete','PUT',{'totalDistanceKm':120,'emptyRunningDistanceKm':20},'driver',(409,))
    call('post-trip fuel blocked before completion','/carbon/calculate','POST',calculation(tid),'driver',(409,))
    call('departure blocked before inspection','/tracking/trips/'+tid+'/start','PUT',actor='driver',expected=(422,))
    call('driver records six real checklist fields','/assets/inspections/pre-trip','POST',{'vehicleId':config['vehicle'],'driverId':config['driver'],'shipmentId':sid,'tirePressurePassed':True,'brakeSystemPassed':True,'lightingSystemPassed':True,'fluidLevelPassed':True,'cargoSecuringPassed':True,'emergencyKitPassed':True,'remarks':'Synthetic test only'},'driver')
    call('assigned driver starts','/tracking/trips/'+tid+'/start','PUT',actor='driver')
    wrong={**pod,'shipmentId':str(uuid.uuid4())}
    call('POD shipment must match trip','/carbon/pod','POST',wrong,'driver',(422,))
    planning={'tripId':tid,'calculationType':'PLANNING','cargoPayloadTons':5,'totalDistanceKm':100,'emptyRunningDistanceKm':0}
    result=call('missing planning metadata blocks factor','/carbon/calculate','POST',planning)
    check('missing factors are unknown, not zero',result['calculationStatus']=='BLOCKED' and result['totalCo2eKg'] is None)
    with stack.db(config) as connection,connection.cursor() as cur:
        cur.execute("INSERT INTO emission_factor(id,factor_code,fuel_type,vehicle_category,euro_standard,empty_factor_kg_per_km,full_factor_kg_per_km,default_tonne_km_factor,accounting_boundary,source_reference) VALUES(%s,'SYNTHETIC_ONLY','DIESEL','HDV','EURO_5',0.55,1.2,0.08,'WTW','SYNTHETIC_NOT_PRODUCTION')",(str(uuid.uuid4()),))
    result=call('planning uses explicitly matched factor','/carbon/calculate','POST',{**planning,'fuelType':'DIESEL','euroStandard':'EURO_5'})
    check('planning remains a labeled distance model',result['calculationMethod']=='DISTANCE_FACTOR_ESTIMATE' and float(result['totalCo2eKg'])==40)
    call('empty km cannot exceed total km','/carbon/calculate','POST',{**planning,'emptyRunningDistanceKm':120},expected=(422,))
    call('negative km rejected','/carbon/calculate','POST',{**planning,'totalDistanceKm':-1},expected=(400,422))
    container='TEST-'+uuid.uuid4().hex[:8]
    with stack.db(config) as connection,connection.cursor() as cur:
        cur.execute("INSERT INTO container(id,container_code,container_type,tare_weight_tons,max_payload_tons,status,assigned_shipment_id,assigned_vehicle_id,assigned_driver_id) VALUES(%s,%s,'DRY_40FT',4,20,'IN_TRANSIT',%s,%s,%s)",(str(uuid.uuid4()),container,sid,config['vehicle'],config['driver']))
    call('trip POD waits for linked container handover','/carbon/pod','POST',pod,'driver',(409,))
    call('other driver cannot sign container POD','/assets/containers/'+container+'/epod','POST',{'recipientName':'Synthetic Receiver','signature':'SYNTHETIC'},'otherDriver',(403,404))
    call('assigned driver signs container POD','/assets/containers/'+container+'/epod','POST',{'recipientName':'Synthetic Receiver','signature':'SYNTHETIC'},'driver')
    with stack.db(config) as connection,connection.cursor() as cur:
        cur.execute('SELECT status FROM driver WHERE id=%s',(config['driver'],));driver_status=cur.fetchone()[0]
        cur.execute('SELECT status FROM vehicle WHERE id=%s',(config['vehicle'],));vehicle_status=cur.fetchone()[0]
    check('container delivery does not release vehicle or driver early',driver_status in ('ASSIGNED','ON_TRIP') and vehicle_status in ('ASSIGNED','IN_TRANSIT'),{'driver':driver_status,'vehicle':vehicle_status})
    p=call('POD records delivery only','/carbon/pod','POST',pod,'driver')
    check('manual km are labeled declared',p['distanceSource']=='DRIVER_DECLARED')
    delivered=call('trip stays open after delivery','/tracking/trips/'+tid)
    shipment=call('shipment delivery agrees with trip','/shipments/'+sid)
    check('delivery does not complete whole cycle',delivered['status']=='DELIVERED' and shipment['status']=='DELIVERED' and delivered.get('endTime') is None)
    call('GPS remains accepted on the empty return leg','/tracking/telemetry','POST',{'tripId':tid,'vehicleId':config['vehicle'],'routeVersionId':version['id'],'externalEventId':str(uuid.uuid4()),'timestamp':datetime.datetime.now(datetime.timezone.utc).isoformat(),'longitude':106.75,'latitude':10.83,'speedKmh':0},'driver')
    fleet=call('read fleet during return interval','/tracking/fleet/live')
    check('delivered but unfinished trip stays in active fleet',any(row.get('tripId')==tid for row in fleet))
    call('duplicate POD rejected','/carbon/pod','POST',pod,'driver',(409,))
    call('other customer cannot read carbon','/carbon/trips/'+tid,actor='bob',expected=(403,))
    call('own customer can read carbon','/carbon/trips/'+tid,actor='alice')
    call('customer cannot read aggregate report','/carbon/summary',actor='alice',expected=(403,))
    call('customer cannot read paged aggregate reports','/carbon/reports/page',actor='alice',expected=(403,))
    call('invalid empty km rejected on completion','/tracking/trips/'+tid+'/complete','PUT',{'totalDistanceKm':120,'emptyRunningDistanceKm':121},'driver',(422,))
    closed=call('driver closes entire cycle','/tracking/trips/'+tid+'/complete','PUT',{'totalDistanceKm':120,'emptyRunningDistanceKm':20},'driver')
    shipment=call('shipment after full completion','/shipments/'+sid)
    check('completion stores declared km separately from GPS',closed['status']=='COMPLETED' and shipment['status']=='COMPLETED' and float(closed['declaredDistanceKm'])==120 and float(closed['emptyRunningDistanceKm'])==20 and float(closed['actualDistanceMeters'])==0)
    with stack.db(config) as connection,connection.cursor() as cur:
        cur.execute('SELECT status FROM driver WHERE id=%s',(config['driver'],));driver_status=cur.fetchone()[0]
        cur.execute('SELECT status FROM vehicle WHERE id=%s',(config['vehicle'],));vehicle_status=cur.fetchone()[0]
    check('whole-trip completion releases driver and vehicle',driver_status=='AVAILABLE' and vehicle_status=='AVAILABLE',{'driver':driver_status,'vehicle':vehicle_status})
    call('completion retry is idempotent','/tracking/trips/'+tid+'/complete','PUT',{'totalDistanceKm':120,'emptyRunningDistanceKm':20},'driver')
    call('completed km cannot be silently overwritten','/tracking/trips/'+tid+'/complete','PUT',{'totalDistanceKm':999,'emptyRunningDistanceKm':20},'driver',(409,))
    result=call('calculate from declared diesel liters','/carbon/calculate','POST',calculation(tid),'driver')
    check('100L diesel returns 269.7197kg TTW CO2 only',round(float(result['ttwCo2Kg']),4)==269.7197 and result['totalCo2eKg'] is None and result['wtwCo2eKg'] is None and result['accountingBoundary']=='TTW_CO2')
    check('empty running is not added to measured quantity again',float(result['fuelConsumedLiters'])==100 and float(result['emptyRunningDistanceKm'])==20 and result['dataQualityTier']=='DECLARED_INPUT' and bool(result['factorSource']) and bool(result['factorVersion']))
    call('missing fuel is rejected','/carbon/calculate','POST',{'tripId':tid,'calculationType':'POST_TRIP_ACCOUNTING'},'driver',(422,))
    call('negative fuel is rejected','/carbon/calculate','POST',calculation(tid,-1),'driver',(400,422))
    call('client cannot override authoritative payload','/carbon/calculate','POST',{**calculation(tid),'cargoPayloadTons':99},'driver',(422,))
    call('client cannot override vehicle fuel','/carbon/calculate','POST',{**calculation(tid),'fuelType':'ELECTRIC'},'driver',(422,))
    call('other driver cannot recalculate carbon','/carbon/calculate','POST',calculation(tid),'otherDriver',(403,))
    updated=call('correct declared consumption','/carbon/calculate','POST',calculation(tid,90),'driver')
    month=closed['endTime'][:7]
    report=call('monthly report','/carbon/summary?month='+month)
    check('fuel correction replaces old result without double count',report['tripCount']==1 and round(float(report['totalCo2Kg']),4)==round(float(updated['ttwCo2Kg']),4))
    own=call('customer reads own monthly fuel report','/carbon/my-summary?month='+month,actor='alice')
    check('own customer total matches its trip',own['tripCount']==1 and float(own['totalCo2Kg'])==float(report['totalCo2Kg']))
    other=call('other customer report ignores forged customer query','/carbon/my-summary?month='+month+'&customerId=QA-A',actor='bob')
    check('other customer summary excludes this shipment',other['tripCount']==0)
    call('staff cannot impersonate a customer report','/carbon/my-summary?month='+month,expected=(403,))
    export=call('persist report snapshot','/carbon/reports/export?month='+month,'POST')
    check('report distinguishes CO2 from CO2e',export['totalCo2eKg'] is None and export['totalCo2Kg'] is not None and json.loads(export['filterParamsJson'])['scope']=='TTW_CO2')
    with concurrent.futures.ThreadPoolExecutor(max_workers=2) as pool:
        responses=list(pool.map(lambda n:request('/carbon/calculate','POST',calculation(tid,n),'driver'),[95,96]))
    check('concurrent requests return success or explicit conflict, not 500',all(r[0] in (200,409) for r in responses),[r[0] for r in responses])
    history=call('history after concurrent corrections','/carbon/trips/'+tid)
    current=[r for r in history if r['calculationType']=='POST_TRIP_ACCOUNTING' and r['calculationStatus']=='CALCULATED']
    check('only one current fuel result',len(current)==1)
    report=call('report after concurrency','/carbon/summary?month='+month)
    check('report agrees with single current result',report['tripCount']==1 and float(report['totalCo2Kg'])==float(current[0]['ttwCo2Kg']))
    # Deliberate fixture-only source correction: unsupported fuel must invalidate the report.
    with stack.db(config) as connection,connection.cursor() as cur:cur.execute("UPDATE vehicle SET fuel_type='ELECTRIC' WHERE id=%s",(config['vehicle'],))
    blocked=call('unsupported real vehicle fuel blocks accepted revision','/carbon/calculate','POST',calculation(tid),'driver')
    check('unsupported fuel is not a zero result',blocked['calculationStatus']=='BLOCKED' and blocked['ttwCo2Kg'] is None)
    report=call('report after blocked accepted revision','/carbon/summary?month='+month)
    check('blocked source correction removes stale result',report['tripCount']==0)
    call('cannot export fake zero report','/carbon/reports/export?month='+month,'POST',expected=(422,))
    call('OPERATOR receives 404 for absent observation rather than role denial','/carbon/energy/observations/'+str(uuid.uuid4())+'/review','POST',{'approve':True,'evidenceReference':'Synthetic independent review'},expected=(404,))
    if args.business_guards:
        guard_spec = importlib.util.spec_from_file_location('business_guards', ROOT/'scripts/business-guard-scenarios.py')
        guards = importlib.util.module_from_spec(guard_spec); guard_spec.loader.exec_module(guards)
        guards.run(stack, config, tokens, check)
        annotation_spec = importlib.util.spec_from_file_location('annotation_security', ROOT/'scripts/annotation-security-scenarios.py')
        annotations = importlib.util.module_from_spec(annotation_spec); annotation_spec.loader.exec_module(annotations)
        annotations.run(stack, config, tokens, check)
        release_spec = importlib.util.spec_from_file_location('public_release_regressions', ROOT/'scripts/public-release-regressions.py')
        release = importlib.util.module_from_spec(release_spec); release_spec.loader.exec_module(release)
        release.run(stack, config, tokens, check)
        readiness_spec = importlib.util.spec_from_file_location('domain_readiness', ROOT/'scripts/domain-readiness-regressions.py')
        readiness = importlib.util.module_from_spec(readiness_spec); readiness_spec.loader.exec_module(readiness)
        readiness.run(stack, config, tokens, check)
    check('workflow finished',True)
    completed=True
finally:
    evidence={'commit':subprocess.check_output(['git','rev-parse','HEAD'],cwd=ROOT,text=True).strip(),'workingTreeDirty':bool(subprocess.check_output(['git','status','--porcelain','--untracked-files=no'],cwd=ROOT,text=True).strip()),'scope':f'Synthetic {len(stack.SERVICES)+1}-JVM/IAM/MySQL/Redis workflow; OSRM replay; no field CO2 accuracy claim','checks':checks,'passed':completed and all(c['passed'] for c in checks),'count':len(checks)}
    target=ROOT/'docs/simplification/evidence/simple-carbon.json';target.parent.mkdir(parents=True,exist_ok=True);target.write_text(json.dumps(evidence,ensure_ascii=False,indent=2)+'\n')
    if stack.STATE.exists():stack.stop()
    print(json.dumps({'passed':evidence['passed'],'count':len(checks),'evidence':str(target)}),flush=True)
