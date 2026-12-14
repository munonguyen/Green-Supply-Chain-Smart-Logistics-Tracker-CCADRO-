"""Additional acceptance scenarios for verify-simple-carbon.py --business-guards.

Only synthetic fixtures in the runner's isolated schema. SQL injection below models
specific durable crash/legacy states; normal user actions still use real Gateway JWTs.
"""
import base64
import concurrent.futures
import datetime
import threading
import uuid


def run(stack, config, tokens, check):
    def api(path, method='GET', body=None, actor='admin', headers=None, port=18888):
        status, data, _ = stack.request(port, '/api/v1' + path, method, body, tokens.get(actor), headers)
        return status, data.get('result'), data

    def call(label, path, method='GET', body=None, actor='admin', expected=(200, 201), **kwargs):
        status, result, raw = api(path, method, body, actor, **kwargs)
        check(label, status in expected, {'http': status, 'message': raw.get('message') if status not in expected else None})
        return result

    def sql(statement, args=()):
        with stack.db(config) as connection, connection.cursor() as cursor:
            cursor.execute(statement, args or None)
            return cursor.fetchall() if cursor.description else cursor.rowcount

    def unique(prefix):
        return prefix + uuid.uuid4().hex[:10]

    def booking():
        return call('create isolated workflow shipment', '/shipments', 'POST', {
            'shipmentCode': unique('GUARD-'), 'customerId': 'QA-A', 'originName': 'Synthetic pickup',
            'originLatitude': 10.83, 'originLongitude': 106.75, 'destinationName': 'Synthetic delivery',
            'destinationLatitude': 10.95, 'destinationLongitude': 106.82, 'cargoWeightTons': 5}, 'alice')

    def plan(shipment):
        candidates = call('calculate route candidates', '/routing/calculate/' + shipment, 'POST', actor='operator')
        payload = {'shipmentId': shipment, 'selectedCandidateId': candidates[0]['candidateId'], 'decisionType': 'INITIAL'}
        call('select initial route', '/routing/select', 'POST', payload, 'operator')
        return call('read active route', '/routing/versions/' + shipment + '/active', actor='operator'), payload

    # Company codes are stable customer identities, while display data remains editable.
    company = call('create QA-A company', '/companies', 'POST', {
        'companyCode': 'QA-A', 'companyName': 'Synthetic company', 'taxCode': '1234567890'})
    user = sql('SELECT id FROM users WHERE username=%s', (config['users']['alice'],))[0][0]
    call('bind existing customer account', '/users/' + user, 'PUT', {'companyId': company['id']})
    call('reject rename of used company identity', '/companies/' + company['id'], 'PUT', {
        'companyCode': 'QA-RENAMED', 'companyName': 'Synthetic company'}, expected=(409,))
    renamed = call('allow company display name change', '/companies/' + company['id'], 'PUT', {'companyCode': 'QA-A', 'companyName': 'New synthetic name'})
    check('company code and customer history identity retained', renamed['companyCode'] == 'QA-A' and
          sql('SELECT customer_id FROM users WHERE id=%s', (user,))[0][0] == 'QA-A')
    tokens['alice'], _, _ = stack.login(config, 'alice')
    history = call('customer still reads existing shipment history', '/shipments/customer/QA-A', actor='alice')
    check('existing customer shipment history remains visible', len(history) > 0)
    username = unique('applicant_')
    call('create separate onboarding applicant', '/users', 'POST', {
        'username': username, 'password': config['password'], 'email': username + '@example.invalid', 'roles': ['CUSTOMER']})
    config['users']['applicant'] = username
    tokens['applicant'], _, _ = stack.login(config, 'applicant')
    pdf = base64.b64encode(b'%PDF-1.4\nSynthetic fixture only\n%%EOF').decode()
    application = call('submit company onboarding', '/companies/onboarding/me', 'POST', {
        'companyName': 'Synthetic applicant', 'taxCode': '9999999999', 'businessLicenseNumber': 'SYNTHETIC-ONLY',
        'companyEmail': 'applicant@example.invalid', 'companyPhone': '0900000000', 'address': 'Synthetic address',
        'representativeName': 'Synthetic applicant', 'representativeTitle': 'Director',
        'registrationPdfBase64': pdf, 'authorityPdfBase64': pdf}, 'applicant')
    call('approve application with existing companies on MySQL', '/companies/onboarding/' + application['id'] + '/review', 'POST', {
        'approve': True, 'registryChecked': True, 'authorityChecked': True, 'contactVerified': True,
        'evidenceReference': 'Synthetic independent registry evidence'})
    check('approved application actually committed', sql('SELECT status FROM company_applications WHERE id=%s', (application['id'],))[0][0] == 'APPROVED')

    # New debt points to the precise reservation owner. No archiving to release debt.
    def msa():
        identifier, number = str(uuid.uuid4()), unique('GUARD-MSA-')
        sql("INSERT INTO b2b_contracts(id,contract_number,contract_type,customer_id,customer_name,credit_limit_vnd,used_credit_vnd,contract_status) VALUES(%s,%s,'MASTER_MSA','QA-A','Synthetic customer',1000000,0,'SIGNED_ACTIVE')", (identifier, number))
        sql("INSERT INTO contract_review(contract_number,status,invited_by,recipient_email,document_snapshot,document_sha256) VALUES(%s,'APPROVED','synthetic-checker','billing@example.invalid','{}',%s)", (number, 'a' * 64))
        return identifier
    original = msa()
    payments = []
    for amount in (1000, 2000):
        payments.append(call('create Net30 debt', '/payments', 'POST', {
            'shipmentCode': unique('NET-'), 'customerId': 'QA-A', 'customerName': 'Synthetic customer',
            'paymentMethod': 'GREEN_CREDIT_NET30', 'baseFreightVnd': amount, 'powertrainType': 'DIESEL', 'instantConfirm': False}, 'alice'))
    codes = [p['transactionCode'] for p in payments]
    def credit(identifier):
        return int(sql('SELECT used_credit_vnd FROM b2b_contracts WHERE id=%s', (identifier,))[0][0])
    check('two debts reserve exactly 3240 VND on original MSA', credit(original) == 3240 and
          all(sql('SELECT credit_contract_id FROM payment_transactions WHERE transaction_code=%s', (code,))[0][0] == original for code in codes))
    for _ in range(2):
        call('debt cannot be soft deleted', '/payments/' + codes[0], 'DELETE', expected=(409,))
    call('restore of already active debt is harmless', '/payments/' + codes[0] + '/restore', 'POST')
    check('delete and active-restore leave reserved debt unchanged', credit(original) == 3240)
    sql('UPDATE payment_transactions SET is_deleted=1 WHERE transaction_code=%s', (codes[0],))
    call('legacy hidden debt cannot be blindly restored', '/payments/' + codes[0] + '/restore', 'POST', expected=(409,))
    check('blocked legacy restore has no SQL side effects', credit(original) == 3240 and
          sql('SELECT is_deleted FROM payment_transactions WHERE transaction_code=%s', (codes[0],))[0][0] == 1)
    sql('UPDATE payment_transactions SET is_deleted=0 WHERE transaction_code=%s', (codes[0],))
    sql("UPDATE b2b_contracts SET contract_status='EXPIRED' WHERE id=%s", (original,))
    newer = msa()
    call('settle debt after original MSA expires', '/payments/' + codes[0] + '/confirm', 'POST', {'gatewayReference': 'SYNTHETIC-RECONCILED'})
    check('settlement releases original MSA only', credit(original) == 2160 and credit(newer) == 0)
    sql('UPDATE payment_transactions SET credit_contract_id=NULL WHERE transaction_code=%s', (codes[1],))
    call('unknown legacy reservation requires reconciliation', '/payments/' + codes[1] + '/confirm', 'POST', {'gatewayReference': 'SYNTHETIC'}, expected=(409,))
    check('failed legacy settlement rolls back status and credit', credit(original) == 2160 and
          sql('SELECT payment_status FROM payment_transactions WHERE transaction_code=%s', (codes[1],))[0][0] == 'NET30_CREDIT')

    # Duty and incident ownership are derived from trusted IAM actor, never supplied IDs.
    other = str(uuid.uuid4())
    sql("INSERT INTO driver(id,driver_code,full_name,account_username,status) VALUES(%s,%s,'Synthetic other',%s,'AVAILABLE')", (other, unique('OTHER-'), config['users']['otherDriver']))
    call('driver cannot change another driver status', '/assets/drivers/' + other + '/status?status=INACTIVE', 'PUT', actor='driver', expected=(403,))
    check('foreign driver unchanged in SQL', sql('SELECT status FROM driver WHERE id=%s', (other,))[0][0] == 'AVAILABLE')
    for state in ('INACTIVE', 'AVAILABLE'):
        call('driver changes own free duty ' + state, '/assets/drivers/' + config['driver'] + '/status?status=' + state, 'PUT', actor='driver')
    incident = {'incidentCode': unique('INC-'), 'driverId': other, 'incidentType': 'SYNTHETIC', 'severity': 'MODERATE', 'description': 'Synthetic isolated incident'}
    call('driver cannot report against another driver', '/incidents', 'POST', incident, 'driver', (403,))
    check('foreign incident was never persisted', sql('SELECT COUNT(*) FROM field_incident WHERE incident_code=%s', (incident['incidentCode'],))[0][0] == 0)
    foreign = call('other driver reports own incident', '/incidents', 'POST', incident, 'otherDriver')
    own = call('driver reports own incident', '/incidents', 'POST', {**incident, 'incidentCode': unique('INC-'), 'driverId': config['driver']}, 'driver')
    call('cannot read other driver incident', '/incidents/' + foreign['id'], actor='driver', expected=(403,))
    visible = call('driver incident list', '/incidents?includeDeleted=true', actor='driver')
    check('legacy incident list scoped to own driver', len(visible) == 1 and visible[0]['id'] == own['id'])
    paged = call('driver paged incidents ignore foreign driver filter', '/incidents/page?driverId=' + other, actor='driver')
    check('paged incident list scoped to own driver', len(paged['content']) == 1 and paged['content'][0]['id'] == own['id'])

    event = {'eventId': str(uuid.uuid4()), 'eventType': 'SYNTHETIC_INTERNAL', 'severity': 'INFO', 'sourceService': 'shipment-service',
             'targetRole': 'OPERATOR', 'title': 'Synthetic only', 'message': 'Synthetic internal delivery test'}
    call('public Gateway hides internal notification dispatch', '/notifications/dispatch', 'POST', event, 'driver', (404,), headers={'X-Internal-Token': config['internal']})
    call('direct internal dispatch requires token', '/notifications/dispatch', 'POST', event, expected=(403,), port=18007)
    call('authorized internal HTTP dispatch succeeds', '/notifications/dispatch', 'POST', event, headers={'X-Internal-Token': config['internal']}, port=18007)
    call('internal event retry is idempotent', '/notifications/dispatch', 'POST', event, headers={'X-Internal-Token': config['internal']}, port=18007)
    check('retried internal event has one notification', sql('SELECT COUNT(*) FROM emergency_notification WHERE event_id=%s', (event['eventId'],))[0][0] == 1)

    vehicle, first, second = str(uuid.uuid4()), str(uuid.uuid4()), str(uuid.uuid4())
    suffix = unique('M-')
    sql("INSERT INTO vehicle(id,vehicle_code,plate_number,fuel_type,euro_standard,max_payload_tons,empty_weight_tons,status) VALUES(%s,%s,%s,'DIESEL','EURO_5',20,12,'MAINTENANCE')", (vehicle, suffix, suffix))
    for job in (first, second):
        sql("INSERT INTO vehicle_maintenance(id,vehicle_id,maintenance_type,scheduled_date,status,description) VALUES(%s,%s,'CORRECTIVE',CURRENT_DATE,'IN_PROGRESS','Synthetic repair')", (job, vehicle))
    call('complete first of two repairs', '/assets/maintenances/' + first + '/complete', 'PUT')
    check('remaining repair keeps vehicle locked', sql('SELECT status FROM vehicle WHERE id=%s', (vehicle,))[0][0] == 'MAINTENANCE')
    call('repeat repair completion is idempotent', '/assets/maintenances/' + first + '/complete', 'PUT')
    call('complete final repair', '/assets/maintenances/' + second + '/complete', 'PUT')
    check('vehicle released after final repair with no trip', sql('SELECT status FROM vehicle WHERE id=%s', (vehicle,))[0][0] == 'AVAILABLE')

    # Model the durable first-commit state after process loss. Never edit real operational data.
    sql("UPDATE vehicle SET fuel_type='DIESEL' WHERE id=%s", (config['vehicle'],))
    shipment = booking()['id']
    call('unassigned shipment can still be archived', '/shipments/' + shipment, 'DELETE', actor='operator')
    check('unassigned archival is persisted', sql('SELECT is_deleted FROM shipment WHERE id=%s', (shipment,))[0][0] == 1)
    call('restore unassigned shipment', '/shipments/' + shipment + '/restore', 'POST', actor='operator')
    route, initial_route_payload = plan(shipment)
    code, saga = unique('RECOVER-'), str(uuid.uuid4())
    payload = {'dispatchCode': code, 'shipmentId': shipment, 'vehicleId': config['vehicle'], 'driverId': config['driver']}
    for table in ('vehicle', 'driver'):
        sql('UPDATE ' + table + " SET status='ASSIGNED' WHERE id=%s", (config[table],))
    sql("INSERT INTO dispatch_order(id,dispatch_code,shipment_id,vehicle_id,driver_id,status) VALUES(%s,%s,%s,%s,%s,'PROCESSING')", (str(uuid.uuid4()), code, shipment, config['vehicle'], config['driver']))
    sql("INSERT INTO saga_state_log(id,shipment_id,vehicle_id,driver_id,current_step,saga_status,claim_token,claim_expires_at,updated_at) VALUES(%s,%s,%s,%s,'STEP_2_LOCK_ROUTE','STARTED',%s,NOW()+INTERVAL 2 MINUTE,NOW())", (saga, shipment, config['vehicle'], config['driver'], str(uuid.uuid4())))
    call('cannot reselect initial route while dispatch is processing', '/routing/select', 'POST', initial_route_payload, 'operator', (409,))
    recovery = {'evidenceReference': 'Synthetic independent reconciliation of original assignment'}
    call('operator cannot authorize interrupted dispatch recovery', '/shipments/dispatch/' + code + '/recover', 'POST', recovery, 'operator', (403,))
    call('admin cannot recover a live claim', '/shipments/dispatch/' + code + '/recover', 'POST', recovery, expected=(409,))
    sql('UPDATE saga_state_log SET claim_expires_at=NOW()-INTERVAL 10 MINUTE,updated_at=NOW()-INTERVAL 10 MINUTE WHERE id=%s', (saga,))
    call('ordinary retry does not silently steal interrupted claim', '/shipments/dispatch', 'POST', payload, 'operator', (400, 409, 422))
    call('admin reconciles expired claim', '/shipments/dispatch/' + code + '/recover', 'POST', recovery)
    check('recovery persists audit and retains resource reservation', sql('SELECT COUNT(*) FROM dispatch_recovery_audit WHERE saga_id=%s AND actor=%s', (saga, config['users']['admin']))[0][0] == 1 and
          sql('SELECT status FROM vehicle WHERE id=%s', (config['vehicle'],))[0][0] == 'ASSIGNED')
    call('resume same dispatch code', '/shipments/dispatch', 'POST', payload, 'operator')
    trip = sql('SELECT id FROM trip WHERE shipment_id=%s', (shipment,))[0][0]
    check('recovery creates one trip and succeeds saga', sql('SELECT COUNT(*) FROM trip WHERE shipment_id=%s', (shipment,))[0][0] == 1 and
          sql('SELECT saga_status,claim_token FROM saga_state_log WHERE id=%s', (saga,))[0] == ('SUCCEEDED', None))
    # Also model a lost response after Tracking committed a SCHEDULED trip.
    sql("UPDATE dispatch_order SET status='PROCESSING' WHERE dispatch_code=%s", (code,))
    sql("UPDATE saga_state_log SET saga_status='STARTED',claim_token=%s,claim_expires_at=NOW()-INTERVAL 10 MINUTE WHERE id=%s", (str(uuid.uuid4()), saga))
    sql('UPDATE trip SET vehicle_id=%s WHERE id=%s', (vehicle, trip))
    call('mismatched committed trip blocks automatic recovery', '/shipments/dispatch/' + code + '/recover', 'POST', recovery, expected=(409,))
    check('failed recovery does not create audit or alter claim state', sql('SELECT COUNT(*) FROM dispatch_recovery_audit WHERE saga_id=%s', (saga,))[0][0] == 1 and
          sql('SELECT saga_status FROM saga_state_log WHERE id=%s', (saga,))[0][0] == 'STARTED')
    sql('UPDATE trip SET vehicle_id=%s WHERE id=%s', (config['vehicle'], trip))
    sql('UPDATE trip SET is_deleted=1 WHERE id=%s', (trip,))
    call('hidden legacy trip blocks automatic recovery', '/shipments/dispatch/' + code + '/recover', 'POST', recovery, expected=(409,))
    check('hidden legacy trip recovery does not write audit', sql('SELECT COUNT(*) FROM dispatch_recovery_audit WHERE saga_id=%s', (saga,))[0][0] == 1)
    sql('UPDATE trip SET is_deleted=0 WHERE id=%s', (trip,))
    call('recover matching already committed trip', '/shipments/dispatch/' + code + '/recover', 'POST', recovery)
    call('resume after lost Tracking response reuses original trip', '/shipments/dispatch', 'POST', payload, 'operator')
    check('second recovery keeps exactly the same trip', sql('SELECT id FROM trip WHERE shipment_id=%s', (shipment,)) == ((trip,),))
    repair = str(uuid.uuid4())
    sql("INSERT INTO vehicle_maintenance(id,vehicle_id,maintenance_type,scheduled_date,status,description) VALUES(%s,%s,'CORRECTIVE',CURRENT_DATE,'IN_PROGRESS','Synthetic repair during assignment')", (repair, config['vehicle']))
    sql("UPDATE vehicle SET status='MAINTENANCE' WHERE id=%s", (config['vehicle'],))
    call('complete repair while trip is scheduled', '/assets/maintenances/' + repair + '/complete', 'PUT')
    check('repair completion restores ASSIGNED rather than AVAILABLE', sql('SELECT status FROM vehicle WHERE id=%s', (config['vehicle'],))[0][0] == 'ASSIGNED')
    call('cannot free assigned driver through status shortcut', '/assets/drivers/' + config['driver'] + '/status?status=AVAILABLE', 'PUT', actor='driver', expected=(409,))
    call('cannot soft delete active trip', '/tracking/trips/' + trip, 'DELETE', actor='operator', expected=(409,))
    call('cannot soft delete assigned shipment', '/shipments/' + shipment, 'DELETE', actor='operator', expected=(409,))
    call('start still requires inspection', '/tracking/trips/' + trip + '/start', 'PUT', actor='driver', expected=(422,))
    gps = {'tripId': trip, 'vehicleId': config['vehicle'], 'routeVersionId': route['id'], 'timestamp': datetime.datetime.now(datetime.timezone.utc).isoformat(), 'longitude': 106.75, 'latitude': 10.83, 'speedKmh': 10}
    for packet in (gps, {**gps, 'externalEventId': str(uuid.uuid4())}):
        call('GPS cannot start scheduled trip with or without event ID', '/tracking/telemetry', 'POST', packet, 'driver', (400, 409, 422))
    check('blocked telemetry and deletes do not mutate trip or shipment', sql('SELECT status,is_deleted,start_time FROM trip WHERE id=%s', (trip,))[0] == ('SCHEDULED', 0, None) and
          sql('SELECT is_deleted FROM shipment WHERE id=%s', (shipment,))[0][0] == 0)
    call('own driver cannot attach incident to another driver trip', '/incidents', 'POST', {**incident, 'incidentCode': unique('INC-'), 'driverId': other, 'tripId': trip}, 'otherDriver', (403,))
    call('valid inspection on recovered dispatch', '/assets/inspections/pre-trip', 'POST', {
        'vehicleId': config['vehicle'], 'driverId': config['driver'], 'shipmentId': shipment,
        **{key: True for key in ('tirePressurePassed', 'brakeSystemPassed', 'lightingSystemPassed', 'fluidLevelPassed', 'cargoSecuringPassed', 'emergencyKitPassed')}}, 'driver')
    call('driver starts recovered trip', '/tracking/trips/' + trip + '/start', 'PUT', actor='driver')
    call('POD on recovered trip works', '/carbon/pod', 'POST', {'tripId': trip, 'shipmentId': shipment, 'recipientName': 'Synthetic receiver', 'actualDistanceKm': 100}, 'driver')
    call('complete recovered trip after empty return', '/tracking/trips/' + trip + '/complete', 'PUT', {'totalDistanceKm': 120, 'emptyRunningDistanceKm': 20}, 'driver')
    check('normal lifecycle after recovery releases resources', sql('SELECT status FROM vehicle WHERE id=%s', (config['vehicle'],))[0][0] == 'AVAILABLE' and
          sql('SELECT status FROM driver WHERE id=%s', (config['driver'],))[0][0] == 'AVAILABLE')

    shipment = booking()['id']
    _, payload = plan(shipment)
    gate = threading.Barrier(4)
    def select(_):
        gate.wait()
        return api('/routing/select', 'POST', payload, 'operator')[0]
    with concurrent.futures.ThreadPoolExecutor(max_workers=4) as pool:
        responses = list(pool.map(select, range(4)))
    versions = sql('SELECT version_number,is_active FROM route_version WHERE shipment_id=%s', (shipment,))
    check('concurrent route writes return success or conflict, never 500', all(s in (200, 409) for s in responses), responses)
    check('concurrent routing preserves unique versions and one active', sum(v[1] for v in versions) == 1 and len({v[0] for v in versions}) == len(versions))
    call('active route remains readable after concurrent selection', '/routing/versions/' + shipment + '/active', actor='operator')
