#!/usr/bin/env python3
"""Create synthetic demo records through real session-authenticated HTTP. Loopback only."""
import json
import os
import re
import time
import urllib.error
from http_client import ApiClient
import urllib.parse
import urllib.request
import uuid
base=os.environ.get('MVP_SMOKE_URL','http://127.0.0.1:8088').rstrip('/')
assert urllib.parse.urlparse(base).hostname in ('127.0.0.1','localhost'), 'Use only an isolated local demo'
password=os.environ['MVP_SMOKE_PASSWORD']
checks=[]
def check(name,valid):
    assert valid,name
    checks.append(name)
for attempt in range(60):
    try:
        with urllib.request.urlopen(base+'/actuator/health',timeout=2) as response:
            if response.status==200:break
    except (OSError,urllib.error.URLError):pass
    time.sleep(1)
else:raise RuntimeError('Demo app did not become healthy')
with urllib.request.urlopen(base,timeout=10) as response:
    html=response.read().decode()
check('packaged app serves React entry page','/assets/' in html and 'id="root"' in html)
for asset in re.findall(r'(?:src|href)="(/assets/[^"]+)"',html):
    with urllib.request.urlopen(base+asset,timeout=10) as response:
        assert response.status==200
check('packaged React assets are available',True)
operator=ApiClient(base,'operator',password);suffix=uuid.uuid4().hex[:8]
for role,prefix in [('CUSTOMER','c'),('DRIVER','d')]:
    account=operator.call('/api/accounts',{'username':prefix+suffix,'password':password,'displayName':'Synthetic '+role,'role':role},201)
    if role=='DRIVER':driver_id=account['id']
customer=ApiClient(base,'c'+suffix,password);driver=ApiClient(base,'d'+suffix,password)
shipment=customer.call('/api/shipments',{'origin':'Synthetic origin','destination':'Synthetic destination','cargoWeightTons':5},201)
sid=shipment['id'];path=f'/api/shipments/{sid}'
vehicle=operator.call('/api/vehicles',{'plateNumber':'TEST-'+suffix,'maxPayloadTons':10,'active':True},201)
operator.call(path+'/assign',{'vehicleId':vehicle['id'],'driverId':driver_id})
driver.call(path+'/start',{})
delivered=driver.call(path+'/deliver',{'recipientName':'Synthetic receiver'})
check('delivery leaves return interval open',delivered['status']=='DELIVERED' and delivered['completedAt'] is None)
completed=driver.call(path+'/complete',{'totalDistanceKm':120,'emptyDistanceKm':20})
check('completion is separate and missing carbon stays unknown',completed['status']=='COMPLETED' and customer.call(path+'/carbon')['co2Kg'] is None)
fuel=driver.call(path+'/fuel',{'openingLiters':200,'refilledLiters':50,'closingLiters':140,'removedLiters':10,'evidenceReference':'Synthetic tank balance only, not real fleet measurements','wholeTripConfirmed':True},201)
check('tank balance accounts for refill and removal',fuel['consumedLiters']==100 and fuel['carbon']['co2Kg'] is None)
driver.call(f"/api/fuel/{fuel['id']}/review",{'approve':True,'note':'Must not self-approve'},403)
check('driver cannot approve fuel',True)
approved=operator.call(f"/api/fuel/{fuel['id']}/review",{'approve':True,'note':'Independent synthetic reconciliation'})
check('TTW reference counts whole-trip fuel once',approved['carbon']['co2Kg']==269.72 and approved['carbon']['scope']=='TTW_CO2_REFERENCE')
customer.call(path+'/fuel',expected=403)
check('customer sees carbon summary without raw tank records',customer.call(path+'/carbon')['status']=='APPROVED')
report=operator.call('/api/reports/co2')
check('report includes current approved version once',len([r for r in report if r['shipmentId']==sid])==1)
print(json.dumps({'passed':True,'checks':checks,'count':len(checks),'scope':'Synthetic local session/CSRF/MySQL workflow; no field accuracy claim'},ensure_ascii=False))
