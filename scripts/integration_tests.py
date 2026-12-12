#!/usr/bin/env python3
"""Synthetic acceptance tests against all three running services through the gateway."""
import concurrent.futures
import json
import os
import threading
import unittest
import urllib.error
import urllib.request
import uuid
from http_client import ApiClient

BASE=os.environ.get('MVP_TEST_URL','http://127.0.0.1:18088')
PASSWORD=os.environ['MVP_TEST_PASSWORD']
class WorkflowTests(unittest.TestCase):
    def setUp(self):
        self.op=ApiClient(BASE,'operator',PASSWORD)
        suffix=uuid.uuid4().hex[:8]
        self.op.call('/api/accounts',{'username':'c'+suffix,'displayName':'Synthetic customer','password':PASSWORD,'role':'CUSTOMER'},201)
        self.driver_id=self.op.call('/api/accounts',{'username':'d'+suffix,'displayName':'Synthetic driver','password':PASSWORD,'role':'DRIVER'},201)['id']
        self.customer=ApiClient(BASE,'c'+suffix,PASSWORD)
        self.driver=ApiClient(BASE,'d'+suffix,PASSWORD)
    def shipment(self):
        return self.customer.call('/api/shipments',{'origin':'Synthetic origin','destination':'Synthetic destination','cargoWeightTons':5},201)['id']
    def vehicle(self,capacity=10):
        return self.op.call('/api/vehicles',{'plateNumber':'T-'+uuid.uuid4().hex[:8],'maxPayloadTons':capacity,'active':True},201)['id']
    def assign(self,sid,vehicle=None):
        self.op.call(f'/api/shipments/{sid}/assign',{'vehicleId':vehicle or self.vehicle(),'driverId':self.driver_id})
    def finish(self,sid):
        self.driver.call(f'/api/shipments/{sid}/start',{})
        self.driver.call(f'/api/shipments/{sid}/deliver',{'recipientName':'Synthetic receiver'})
        return self.driver.call(f'/api/shipments/{sid}/complete',{'totalDistanceKm':120,'emptyDistanceKm':20})
    def fuel(self,closing=140):
        return {'openingLiters':200,'refilledLiters':50,'closingLiters':closing,'removedLiters':10,'evidenceReference':'Synthetic full-cycle tank reconciliation','wholeTripConfirmed':True}
    def report_for(self,sid):
        return [r for r in self.op.call('/api/reports/co2') if r['shipmentId']==sid]
    def test_full_workflow_and_ttw_reference(self):
        sid=self.shipment();vehicle=self.vehicle();self.assign(sid,vehicle)
        self.driver.call(f'/api/shipments/{sid}/start',{})
        delivered=self.driver.call(f'/api/shipments/{sid}/deliver',{'recipientName':'Synthetic receiver'})
        self.assertEqual(delivered['status'],'DELIVERED');self.assertIsNone(delivered['completedAt'])
        self.assertFalse(next(v for v in self.op.call('/api/vehicles') if v['id']==vehicle)['available'])
        self.driver.call(f'/api/shipments/{sid}/complete',{'totalDistanceKm':120,'emptyDistanceKm':20})
        self.assertIsNone(self.customer.call(f'/api/shipments/{sid}/carbon')['co2Kg'])
        fuel=self.driver.call(f'/api/shipments/{sid}/fuel',self.fuel(),201)
        self.assertEqual(fuel['consumedLiters'],100);self.assertIsNone(fuel['carbon']['co2Kg'])
        approved=self.op.call(f"/api/fuel/{fuel['id']}/review",{'approve':True,'note':'Independent synthetic review'})
        self.assertEqual(approved['carbon']['co2Kg'],269.72);self.assertEqual(approved['carbon']['scope'],'TTW_CO2_REFERENCE')
        self.assertEqual(len(self.report_for(sid)),1)
    def test_customer_and_driver_ownership(self):
        sid=self.shipment();self.assign(sid)
        suffix=uuid.uuid4().hex[:8]
        for role,prefix in [('CUSTOMER','c'),('DRIVER','d')]:
            name=prefix+suffix;self.op.call('/api/accounts',{'username':name,'password':PASSWORD,'displayName':'Unassigned user','role':role},201)
            stranger=ApiClient(BASE,name,PASSWORD);stranger.call(f'/api/shipments/{sid}',expected=403)
            if role=='DRIVER':stranger.call(f'/api/shipments/{sid}/start',{},403)
            else:self.assertEqual(stranger.call('/api/shipments')['items'],[])
        self.customer.call(f'/api/shipments/{sid}/fuel',expected=403)
        self.driver.call('/api/vehicles',{'plateNumber':'DENIED','maxPayloadTons':10,'active':True},403,headers={'X-Auth-Scope':'ROLE_OPERATOR'})
    def test_invalid_state_and_distance(self):
        sid=self.shipment();self.assign(sid)
        self.driver.call(f'/api/shipments/{sid}/complete',{'totalDistanceKm':20,'emptyDistanceKm':0},409)
        self.driver.call(f'/api/shipments/{sid}/fuel',self.fuel(),409)
        self.driver.call(f'/api/shipments/{sid}/start',{})
        self.driver.call(f'/api/shipments/{sid}/deliver',{'recipientName':'Receiver'})
        self.driver.call(f'/api/shipments/{sid}/complete',{'totalDistanceKm':20,'emptyDistanceKm':21},422)
        self.assertEqual(self.driver.call(f'/api/shipments/{sid}')['status'],'DELIVERED')
    def test_busy_resources_and_overweight(self):
        a=self.shipment();b=self.shipment();small=self.vehicle(2)
        self.op.call(f'/api/shipments/{a}/assign',{'vehicleId':small,'driverId':self.driver_id},422)
        vehicle=self.vehicle();self.assign(a,vehicle)
        self.op.call(f'/api/shipments/{b}/assign',{'vehicleId':vehicle,'driverId':self.driver_id},409)
        self.op.call(f'/api/shipments/{b}/assign',{'vehicleId':self.vehicle(),'driverId':self.driver_id},409)
    def concurrent(self,left,right,expected=(200,409)):
        barrier=threading.Barrier(2)
        def run(action):barrier.wait();return action()
        with concurrent.futures.ThreadPoolExecutor(max_workers=2) as pool:
            a=pool.submit(run,left);b=pool.submit(run,right)
            results=[a.result(timeout=15),b.result(timeout=15)]
        # Each call validates its actual HTTP response; one must win and the other conflict.
        self.assertEqual(sorted(x['status'] for x in results),sorted(expected))
    def post_status(self,path,data):
        # A separate opener/session per concurrent caller avoids sharing mutable cookie jars.
        client=ApiClient(BASE,'operator',PASSWORD)
        headers={client.token['headerName']:client.token['token'],'Content-Type':'application/json','Accept':'application/json'}
        request=urllib.request.Request(BASE+path,data=json.dumps(data).encode(),headers=headers)
        try:
            with client.opener.open(request,timeout=12) as response:return {'status':response.status}
        except urllib.error.HTTPError as error:return {'status':error.code}
    def test_concurrent_dispatch(self):
        a=self.shipment();b=self.shipment();v=self.vehicle();body={'vehicleId':v,'driverId':self.driver_id}
        self.concurrent(lambda:self.post_status(f'/api/shipments/{a}/assign',body),lambda:self.post_status(f'/api/shipments/{b}/assign',body))
    def test_concurrent_driver_across_two_vehicles(self):
        a=self.shipment();b=self.shipment();v1=self.vehicle();v2=self.vehicle()
        self.concurrent(lambda:self.post_status(f'/api/shipments/{a}/assign',{'vehicleId':v1,'driverId':self.driver_id}),lambda:self.post_status(f'/api/shipments/{b}/assign',{'vehicleId':v2,'driverId':self.driver_id}))
    def test_fuel_correction_and_independent_review(self):
        sid=self.shipment();self.assign(sid);self.finish(sid)
        first=self.driver.call(f'/api/shipments/{sid}/fuel',self.fuel(),201)
        self.driver.call(f"/api/fuel/{first['id']}/review",{'approve':True,'note':'Must not approve own fuel'},403)
        self.op.call(f"/api/fuel/{first['id']}/review",{'approve':True,'note':'Independent review'})
        second=self.driver.call(f'/api/shipments/{sid}/fuel',self.fuel(130),201)
        self.assertIsNone(self.customer.call(f'/api/shipments/{sid}/carbon')['co2Kg']);self.assertEqual(self.report_for(sid),[])
        self.op.call(f"/api/fuel/{first['id']}/review",{'approve':False,'note':'Already reviewed'},409)
        self.op.call(f"/api/fuel/{second['id']}/review",{'approve':True,'note':'Corrected source reviewed'})
        self.assertEqual(len(self.report_for(sid)),1);self.assertEqual(len(self.driver.call(f'/api/shipments/{sid}/fuel')),2)
    def test_simultaneous_fuel_reviews(self):
        sid=self.shipment();self.assign(sid);self.finish(sid)
        fuel=self.driver.call(f'/api/shipments/{sid}/fuel',self.fuel(),201);path=f"/api/fuel/{fuel['id']}/review"
        self.concurrent(lambda:self.post_status(path,{'approve':True,'note':'First independent review'}),lambda:self.post_status(path,{'approve':False,'note':'Second independent review'}))
    def test_bad_balance_and_missing_confirmation(self):
        sid=self.shipment();self.assign(sid);self.finish(sid)
        self.driver.call(f'/api/shipments/{sid}/fuel',self.fuel(300),422)
        data=self.fuel();data['wholeTripConfirmed']=False;self.driver.call(f'/api/shipments/{sid}/fuel',data,422)
        self.assertEqual(self.driver.call(f'/api/shipments/{sid}/fuel'),[])
    def test_csrf_and_cookie_auth_are_required(self):
        self.op.call('/api/vehicles',{'plateNumber':'X'*70000,'maxPayloadTons':10,'active':True},413)
        self.op.call('/api/vehicles',{'plateNumber':'DENIED','maxPayloadTons':10,'active':True},403,csrf=False)
        request=urllib.request.Request(BASE+'/api/shipments',headers={'X-Auth-Scope':'ROLE_OPERATOR'})
        with self.assertRaises(urllib.error.HTTPError) as error:urllib.request.urlopen(request,timeout=10)
        self.assertEqual(error.exception.code,401)
        self.op.call('/api/auth/logout',{},204);self.op.call('/api/shipments',expected=401)
    def test_internal_api_rejects_browser_session(self):
        self.op.call('/internal/accounts/1',expected=401)
        for name in ['MVP_LOGISTICS_TEST_URL','MVP_CARBON_TEST_URL']:
            if os.environ.get(name):
                request=urllib.request.Request(os.environ[name]+'/api/shipments',headers={'Authorization':'Bearer invalid','X-Auth-Scope':'ROLE_OPERATOR'})
                with self.assertRaises(urllib.error.HTTPError) as error:urllib.request.urlopen(request,timeout=10)
                self.assertEqual(error.exception.code,401)
if __name__=='__main__':unittest.main(verbosity=2)
