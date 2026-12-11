#!/usr/bin/env python3
"""Synthetic Carbon HTTP/SQL workflow. Only loopback service + carbon_ledger_test_* schemas.
Requires pymysql; intentionally bypasses IAM only in this isolated lab. No production accuracy claim.
"""
import datetime as dt
import hashlib
import json
import os
import re
import time
import urllib.error
import urllib.parse
import urllib.request
import uuid
from pathlib import Path
import pymysql

base = os.environ.get('CARBON_SMOKE_URL', 'http://127.0.0.1:18085')
url = urllib.parse.urlparse(base)
assert url.scheme == 'http' and url.hostname == '127.0.0.1' and url.port, 'Only explicit loopback HTTP allowed'
schema = os.environ['CARBON_SMOKE_DB']
assert re.fullmatch(r'carbon_ledger_test_[A-Za-z0-9_]+', schema), 'Isolated test schema required'
conn = pymysql.connect(host='127.0.0.1', port=int(os.environ.get('CARBON_SMOKE_DB_PORT', '3306')),
                       user=os.environ.get('CARBON_SMOKE_DB_USER', 'root'), password=os.environ['CARBON_SMOKE_DB_PASSWORD'],
                       database=schema, autocommit=True)
checks = []
def check(label, valid):
    assert valid, label
    checks.append(label)
def api(path, body=None, actor='smoke-auditor', role='ESG_AUDITOR', expected=200):
    data = None if body is None else json.dumps(body, ensure_ascii=False).encode()
    request = urllib.request.Request(base + '/api/v1/carbon' + path, data=data,
        headers={'Content-Type': 'application/json', 'X-Auth-Username': actor, 'X-Auth-Scope': 'ROLE_' + role})
    try:
        with urllib.request.urlopen(request, timeout=20) as response: status, raw = response.status, response.read()
    except urllib.error.HTTPError as error: status, raw = error.code, error.read()
    parsed = json.loads(raw)
    assert status == expected, f'{path}: HTTP {status}, expected {expected}: {parsed}'
    return parsed.get('result', parsed)

for attempt in range(45):
    try:
        with urllib.request.urlopen(base + '/actuator/health', timeout=2) as health:
            if health.status == 200: break
    except (OSError, urllib.error.URLError): pass
    time.sleep(1)
else: raise RuntimeError('Owned Carbon app did not become healthy')

vehicle, shipment, driver, trip = [str(uuid.uuid4()) for _ in range(4)]
start = dt.datetime.now(dt.timezone.utc).replace(microsecond=0) - dt.timedelta(hours=4)
end = start + dt.timedelta(hours=2)
iso = lambda t: t.isoformat().replace('+00:00', 'Z')
with conn.cursor() as cursor:
    cursor.execute("INSERT INTO vehicle(id,vehicle_code,plate_number,fuel_type,euro_standard,max_payload_tons,empty_weight_tons) VALUES(%s,%s,'SYNTHETIC','DIESEL','EURO_5',20,10)", (vehicle, vehicle))
    cursor.execute("INSERT INTO driver(id,driver_code,full_name,account_username) VALUES(%s,%s,'Synthetic Driver','smoke-driver')", (driver, driver))
    cursor.execute("INSERT INTO shipment(id,shipment_code,customer_id,origin_name,origin_geom,destination_name,destination_geom,cargo_weight_tons) VALUES(%s,%s,'TEST_ONLY','Origin',ST_GeomFromText('POINT(10 106)',4326),'Destination',ST_GeomFromText('POINT(11 107)',4326),10)", (shipment, shipment))
    cursor.execute("INSERT INTO trip(id,trip_code,shipment_id,vehicle_id,driver_id,status,start_time,actual_distance_meters) VALUES(%s,%s,%s,%s,%s,'EN_ROUTE',%s,120000)", (trip, trip, shipment, vehicle, driver, start.replace(tzinfo=None)))

pod = {'tripId': trip, 'shipmentId': shipment, 'recipientName': 'Synthetic Receiver', 'actualDistanceKm': 100}
received = api('/pod', pod, actor='smoke-driver', role='DRIVER')
check('ePOD stores declared delivery distance', received['distanceSource'] == 'DELIVERY_DECLARED')
with conn.cursor() as cursor:
    cursor.execute('SELECT status,end_time FROM trip WHERE id=%s', (trip,))
    status, ended = cursor.fetchone()
    cursor.execute('SELECT COUNT(*) FROM emission_calculation WHERE trip_id=%s', (trip,))
    count = cursor.fetchone()[0]
check('ePOD leaves return interval open and creates no model accounting', status == 'EN_ROUTE' and ended is None and count == 0)
api('/pod', pod, actor='smoke-driver', role='DRIVER', expected=409)
check('duplicate ePOD is rejected', True)
# Simulates the distinct Tracking completion boundary; this script runs Carbon only.
with conn.cursor() as cursor:
    cursor.execute("UPDATE trip SET status='COMPLETED',end_time=%s WHERE id=%s", (end.replace(tzinfo=None), trip))

parameters = dict(fuelType='DIESEL',emptyMassKg=10000,maxGrossMassKg=30000,dragAreaM2=7,rollingResistance=.006,
    engineEfficiency=.4,drivetrainEfficiency=.9,fuelEnergyMjPerLiter=35.8,movingNoLoadLitersPerHour=1,
    idleLitersPerHour=2,coldStartExtraLiters=.1,auxiliaryLitersPerHour=0,heightMeters=4,widthMeters=2.5,lengthMeters=15)
profile = api('/energy/profiles/' + vehicle, {'parameters':parameters,'evidenceReference':'SYNTHETIC_ONLY technical profile','expectedRevision':-1}, actor='smoke-engineer')
segments = [dict(distanceMeters=120000,movingSeconds=7200,idleEngineOnSeconds=0,engineOffSeconds=0,stopStartCount=0,gradePercent=0,headwindMetersPerSecond=0,coldStart=False,auxiliaryOn=False)]
observation = api('/energy/observations',dict(tripId=trip,profileId=profile['id'],measuredFrom=iso(start),measuredTo=iso(end),method='TANK_BALANCE',counterOrTankStart=200,counterOrTankEnd=140,refueledLiters=50,removedLiters=10,actualPayloadKg=10000,payloadEvidenceReference='SYNTHETIC_ONLY weighbridge',segments=segments,evidenceReference='SYNTHETIC_ONLY tank opening/refill/ending/removal'),actor='smoke-operator',role='OPERATOR')
check('tank balance equals 100 litres including refill and removal', float(observation['actual_main_liters']) == 100)
api('/energy/observations/' + observation['id'] + '/review',{'approve':True,'evidenceReference':'SYNTHETIC_ONLY independent fuel review'})
factor = api('/ledger/factors',dict(code='SYNTHETIC_HTTP_ONLY',version=str(uuid.uuid4()),fuelType='DIESEL',unit='LITER',energyBoundary='TANK_CONSUMED',country='VN',activityYear=start.year,fuelBlend='TEST_BLEND',validFrom=f'{start.year}-01-01T00:00:00Z',validTo=f'{start.year+1}-01-01T00:00:00Z',ttwCo2KgPerUnit=2.5,ttwCo2eKgPerUnit=3,wttCo2eKgPerUnit=1,gwpBasis='Synthetic fixture only, not a published GWP dataset',sourceReference='SYNTHETIC_ONLY: not usable for production',sourceSha256=hashlib.sha256(b'SYNTHETIC_ONLY').hexdigest(),applicabilityEvidence='SYNTHETIC_ONLY applicability evidence'), actor='smoke-engineer')
api('/ledger/evidence/' + factor['id'] + '/review',{'approve':True,'evidenceReference':'SYNTHETIC_ONLY independent factor review'})
mid = start + dt.timedelta(seconds=6000)
operations = api('/ledger/trips/' + trip + '/operations',{'from':iso(start),'to':iso(end),'allocationPolicy':'SINGLE_SHIPMENT_WHOLE_INTERVAL_V1','evidenceReference':'SYNTHETIC_ONLY complete operation cycle','legs':[
    {'kind':'LOADED','from':iso(start),'to':iso(mid),'distanceKm':100,'payloadTons':10,'evidenceReference':'SYNTHETIC_ONLY loaded GPS and load'},
    {'kind':'EMPTY','from':iso(mid),'to':iso(end),'distanceKm':20,'payloadTons':0,'evidenceReference':'SYNTHETIC_ONLY empty return GPS'}]},actor='smoke-operator',role='OPERATOR')
api('/ledger/evidence/' + operations['id'] + '/review',{'approve':True,'evidenceReference':'SYNTHETIC_ONLY independent cycle review'})
publish = dict(operationsId=operations['id'],fuelObservationId=observation['id'],mainFactorId=factor['id'],auxiliaryCoverage='NONE_DECLARED',scopeEvidenceReference='SYNTHETIC_ONLY verified full cycle without auxiliaries',country='VN',fuelBlend='TEST_BLEND',expectedVersion=0)
run = api('/ledger/trips/' + trip + '/publish', publish)
check('100 litres counts loaded and empty interval exactly once', run['eligibleAmounts']['wtwCo2eKg'] == 400 and run['output']['emptyRunningDistanceKm'] == 20)
retry = api('/ledger/trips/' + trip + '/publish', publish)
check('same-input retry returns same run', run['id'] == retry['id'])
accounting = api('/calculate', {'tripId':trip,'calculationType':'POST_TRIP_ACCOUNTING'})
check('main accounting API uses approved energy ledger', accounting['calculationMethod'] == 'RECONCILED_ENERGY_V1' and accounting['totalCo2eKg'] == 400)
check('historical snapshot recomputes without live factor lookup', api('/ledger/runs/' + run['id'] + '/replay')['reproducible'])
estimate = api('/calculate', {'tripId':trip,'calculationType':'PLANNING','cargoPayloadTons':5,'totalDistanceKm':20,'emptyRunningDistanceKm':3,'fuelType':'UNKNOWN','euroStandard':'UNKNOWN'})
check('explicit planning empty distance preserves missing-factor block', estimate['calculationStatus'] == 'BLOCKED' and estimate.get('totalCo2eKg') is None)
metadata = api('/reports/export?exportedBy=spoofed-actor', {})
check('report export uses authenticated actor and JSON snapshot', metadata['exportedBy'] == 'smoke-auditor' and metadata['exportFormat'] == 'JSON')
params = metadata['filterParamsJson']
params = json.loads(params) if isinstance(params, str) else params
report = api('/ledger/reports/' + params['ledgerReportId'])
check('report content is retrievable with matching hash', report['content_hash'] == metadata['fileHash'])
api('/ledger/evidence/' + factor['id'] + '/withdraw', {})
stale = api('/ledger/trips/' + trip)
check('withdrawal blocks current totals but retains historical output', stale['status'] == 'STALE_EVIDENCE' and stale['eligibleAmounts'] is None and stale['output']['amounts']['wtwCo2eKg'] == 400)
check('withdrawn-factor history remains reproducible', api('/ledger/runs/' + run['id'] + '/replay')['reproducible'])
result = {'passed':True,'checks':checks,'checkCount':len(checks),'scope':'Carbon packaged JVM + MySQL; direct loopback trusted test headers; Tracking completion simulated by isolated fixture SQL. Not a real IAM/Gateway/device/fleet/accuracy test.', 'tripId':trip,'runId':run['id']}
output = Path(os.environ.get('CARBON_SMOKE_EVIDENCE','/tmp/carbon-ledger-http-evidence.json'))
output.write_text(json.dumps(result,ensure_ascii=False,indent=2)+'\n')
conn.close()
print(json.dumps({'passed':True,'checkCount':len(checks),'evidence':str(output)}))
