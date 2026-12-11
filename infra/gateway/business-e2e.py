#!/usr/bin/env python3
"""Real IAM and business HTTP regression through Gateway; isolated synthetic fixtures only."""
import datetime, hashlib, hmac, importlib.util, json, pathlib, uuid

spec = importlib.util.spec_from_file_location('stack', pathlib.Path(__file__).with_name('real-stack.py'))
stack = importlib.util.module_from_spec(spec)
spec.loader.exec_module(stack)
config = stack.state()
checks = []

def call(label, path, method='GET', body=None, actor='admin', expected=(200,), headers=None):
    code, value, response_headers = stack.request(18888, '/api/v1' + path, method, body,
                                                 tokens.get(actor), headers)
    checks.append({'scenario': label, 'status': code, 'passed': code in expected})
    if code not in expected:
        raise RuntimeError(label + ': HTTP ' + str(code) + ', application code ' + str(value.get('code')))
    return value.get('result'), response_headers

tokens = {}
result = {'passed': False, 'scope': 'Real loopback JVMs, MySQL, MongoDB, Redis and IAM; recorded OSRM HTTP response, synthetic GPS and sandbox payment. No broker delivery, provider settlement, calibrated carbon, TLS edge or production SLA claim.'}
try:
    for actor in ['admin', 'alice', 'bob', 'driver']:
        tokens[actor], _, _ = stack.login(config, actor)
        checks.append({'scenario': 'real IAM login: ' + actor, 'status': 200, 'passed': True})
    code = 'QA-' + uuid.uuid4().hex[:12]
    shipment, _ = call('customer creates own shipment', '/shipments', 'POST', {
        'shipmentCode': code, 'customerId': 'QA-A', 'originName': 'Synthetic HCM depot',
        'originLatitude': 10.83, 'originLongitude': 106.75,
        'destinationName': 'Synthetic Dong Nai depot', 'destinationLatitude': 10.95,
        'destinationLongitude': 106.82, 'cargoWeightTons': 5, 'cargoVolumeM3': 10}, 'alice')
    sid = shipment['id']
    call('cross-tenant read denied despite spoofed auth header', '/shipments/customer/QA-A', actor='bob',
         expected=(403,), headers={'X-Auth-Username': config['users']['alice'], 'X-Auth-Scope': 'ROLE_ADMIN'})
    routes, _ = call('calculate route through OSRM HTTP adapter replay', '/routing/calculate/' + sid, 'POST')
    assert routes, 'No modeled route candidates'
    chosen, _ = call('select official route version', '/routing/select', 'POST',
                     {'shipmentId': sid, 'selectedCandidateId': routes[0]['candidateId'], 'decisionType': 'INITIAL'})
    version, _ = call('read selected route version', '/routing/versions/' + sid + '/active')
    dispatch, _ = call('qualified vehicle and driver dispatch saga', '/shipments/dispatch', 'POST', {
        'dispatchCode': code + '-D', 'shipmentId': sid, 'vehicleId': config['vehicle'],
        'driverId': config['driver'], 'assignedRouteVersionId': version['id']})
    trips, _ = call('read trip created by dispatch', '/tracking/trips')
    trip = next(t for t in trips if t['shipmentId'] == sid)
    tid = trip['id']
    call('departure blocked before safety checklist', '/tracking/trips/' + tid + '/start', 'PUT', actor='driver', expected=(422,))
    call('assigned driver completes six-point pre-trip inspection', '/assets/inspections/pre-trip', 'POST', {
        'vehicleId': config['vehicle'], 'driverId': config['driver'], 'shipmentId': sid,
        'tirePressurePassed': True, 'brakeSystemPassed': True, 'lightingSystemPassed': True,
        'fluidLevelPassed': True, 'cargoSecuringPassed': True, 'emergencyKitPassed': True,
        'remarks': 'Synthetic fixture inspection; no physical vehicle assertion'}, 'driver')
    call('assigned driver starts trip', '/tracking/trips/' + tid + '/start', 'PUT', actor='driver')
    call('assigned driver submits synthetic GPS', '/tracking/telemetry', 'POST', {
        'tripId': tid, 'vehicleId': config['vehicle'], 'routeVersionId': version['id'],
        'externalEventId': str(uuid.uuid4()), 'timestamp': datetime.datetime.now(datetime.timezone.utc).isoformat(),
        'longitude': 106.75, 'latitude': 10.83, 'speedKmh': 0}, 'driver')
    call('customer forbidden from device ingestion', '/tracking/telemetry', 'POST', {
        'tripId': tid, 'timestamp': datetime.datetime.now(datetime.timezone.utc).isoformat(),
        'longitude': 106.75, 'latitude': 10.83}, 'bob', (403,))
    emission, _ = call('unknown factor fails carbon evidence gate', '/carbon/calculate', 'POST', {
        'tripId': tid, 'calculationType': 'PLANNING', 'cargoPayloadTons': 5,
        'totalDistanceKm': 20, 'emptyRunningDistanceKm': 3,  # Explicit synthetic planning assumption
        'fuelType': 'UNKNOWN', 'euroStandard': 'UNKNOWN'})
    assert emission.get('calculationStatus') == 'BLOCKED', 'Missing factor must never produce a verified footprint'
    payment, _ = call('sandbox creates pending payment', '/payments', 'POST', {
        'shipmentCode': code, 'customerId': 'QA-A', 'paymentMethod': 'VIETQR_NAPAS',
        'baseFreightVnd': 100000, 'instantConfirm': False}, 'alice', (201,))
    assert payment['paymentStatus'] == 'PENDING'
    transaction = payment['transactionCode']
    amount = payment['totalAmountVnd']
    callback = {'transactionCode': transaction, 'gatewayReference': 'SYNTHETIC-' + code,
                'paidAmountVnd': amount, 'payerName': 'Synthetic QA', 'signature': 'invalid'}
    call('sandbox rejects invalid webhook signature', '/payments/webhook/SANDBOX', 'POST', callback,
         actor=None, expected=(400, 401, 403))
    callback['signature'] = hmac.new(config['webhook'].encode(), (transaction + '|' + str(amount)).encode(), hashlib.sha256).hexdigest()
    paid, _ = call('sandbox signed callback confirms payment', '/payments/webhook/SANDBOX', 'POST', callback, actor=None)
    duplicate, _ = call('sandbox duplicate callback is idempotent', '/payments/webhook/SANDBOX', 'POST', callback, actor=None)
    assert paid['paymentStatus'] == duplicate['paymentStatus'] == 'PAID'
    result.update(passed=True, routeProvider='OSRM recorded response replay', carbonOutcome='BLOCKED for unknown factor',
                  payment='synthetic signed callback; duplicate remains PAID')
finally:
    result['checks'] = checks
    (stack.ROOT / 'docs/gateway/evidence/business-e2e.json').write_text(json.dumps(result, indent=2) + '\n')
print(json.dumps(result))
