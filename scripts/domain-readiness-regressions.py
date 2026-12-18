"""Real HTTP/MySQL regressions for domain readiness; synthetic users and portal delivery only."""
import base64
import concurrent.futures
import hashlib
import http.client
import json
import uuid


def run(stack, config, tokens, check):
    def call(label, path, method='GET', body=None, actor='admin', expected=200, port=18888):
        status, response, headers = stack.request(port, '/api/v1' + path, method, body, tokens.get(actor))
        check(label, status == expected, {'http': status, 'expected': expected})
        return response.get('result'), headers

    def sql(statement, params=()):
        with stack.db(config) as connection, connection.cursor() as cursor:
            cursor.execute(statement, params)
            return cursor.fetchall() if cursor.description else cursor.rowcount

    for actor in ('admin', 'releaseReviewer', 'operator', 'alice', 'driver'):
        expected = 200 if actor in ('admin', 'releaseReviewer') else 403
        for route in ('/applications', '/applications/page'):
            for port in (18000, 18888):
                call('recruitment policy agrees at both boundaries: ' + actor + route + str(port), route, actor=actor, expected=expected, port=port)

    for port in (18000, 18888):
        call('staff pagination supports optional branch: ' + str(port), '/staff/page', port=port)

    # Controller advice must handle framework failures across every business JVM, not just Identity.
    routes = [(18000, '/users/me'), (18001, '/assets/vehicles/page'), (18002, '/shipments/page'),
              (18003, '/routing/candidates/' + str(uuid.uuid4())), (18004, '/tracking/trips/page'),
              (18005, '/carbon/summary'), (18006, '/incidents/page'), (18007, '/notifications/page'),
              (18008, '/contracts/page'), (18009, '/hub-shipper/workspace/page'), (18010, '/chat/contacts')]
    for port, path in routes:
        _, headers = call('unsupported method preserves 405: ' + str(port), path, 'POST', expected=405, port=port)
        check('405 includes Allow: ' + str(port), bool(next((value for key, value in headers.items() if key.lower() == 'allow'), '')))
        call('unknown route stays 404: ' + str(port), '/domain-readiness-missing-route', expected=404, port=port)
    for port in (18000, 18888):
        for content_type, body, expected in [('application/json', b'{private malformed body', 400),
                                             ('text/plain', b'private invalid media', 415)]:
            connection = http.client.HTTPConnection('127.0.0.1', stack.network_port(port), timeout=20)
            try:
                connection.request('POST', '/api/v1/auth/token', body, {'Content-Type': content_type})
                response = connection.getresponse(); raw = response.read()
                check('invalid login payload has correct HTTP: ' + str(port) + content_type,
                      response.status == expected and b'private' not in raw, {'http': response.status, 'expected': expected})
            finally:
                connection.close()

    for port in (18005, 18888):
        call('missing energy observation is 404, not semantic 422: ' + str(port),
             '/carbon/energy/observations/' + str(uuid.uuid4()), expected=404, port=port)
    actor = 'portalCustomer'
    username = 'portal_' + uuid.uuid4().hex[:8]
    call('provision portal customer', '/users', 'POST', {'username': username, 'password': config['password'],
         'email': username + '@example.invalid', 'roles': ['CUSTOMER']})
    config['users'][actor] = username
    tokens[actor], _, _ = stack.login(config, actor)
    evidence = base64.b64encode(b'%PDF-1.4\nSynthetic registry evidence only\n%%EOF').decode()
    application, _ = call('portal customer submits company evidence', '/companies/onboarding/me', 'POST', {
        'companyName': 'Synthetic portal acceptance', 'taxCode': '9999900033', 'businessLicenseNumber': 'PORTAL-TEST',
        'companyEmail': 'legal@example.invalid', 'companyPhone': '0900000000', 'address': 'Synthetic address',
        'representativeName': 'Synthetic Representative', 'representativeTitle': 'Director',
        'registrationPdfBase64': evidence, 'authorityPdfBase64': evidence}, actor=actor)
    call('admin verifies portal company', '/companies/onboarding/' + application['id'] + '/review', 'POST', {
        'approve': True, 'registryChecked': True, 'authorityChecked': True, 'contactVerified': True,
        'evidenceReference': 'Synthetic independent registry check'})
    profile, _ = call('read approved customer association', '/users/me', actor=actor)
    contract, _ = call('create cooperation contract', '/contracts', 'POST', {
        'contractType': 'MASTER_MSA', 'customerId': profile['customerId'], 'customerName': 'Synthetic portal acceptance',
        'creditLimitVnd': 1000000, 'autoSign': False}, actor=actor, expected=201)
    path = '/contracts/' + contract['contractNumber'] + '/verification'
    call('customer cannot issue its own contract', path + '/invite', 'POST', actor=actor, expected=403)
    review, _ = call('admin issues immutable PDF', path + '/invite', 'POST')
    document, _ = call('owner downloads real PDF', path + '/document', actor=actor)
    digest = hashlib.sha256(base64.b64decode(document)).hexdigest()
    check('issued document matches stored hash', digest == review['document_sha256'])
    payload = {'representativeName': 'Synthetic Representative', 'documentSha256': digest, 'signedPdfBase64': document}
    call('submission waits for actual delivery evidence', path + '/submission', 'POST', payload, actor, expected=409)
    call('receipt requires valid SHA256', path + '/receipt', 'POST', {'documentSha256': 'bad'}, actor, expected=400)
    call('stale receipt rejected', path + '/receipt', 'POST', {'documentSha256': '0' * 64}, actor, expected=409)
    call('foreign customer cannot acknowledge delivery', path + '/receipt', 'POST', {'documentSha256': digest}, 'bob', expected=403)
    call('admin cannot acknowledge on customer behalf', path + '/receipt', 'POST', {'documentSha256': digest}, expected=403)
    call('unknown contract receipt is 404', '/contracts/ABSENT/verification/receipt', 'POST', {'documentSha256': digest}, actor, expected=404)
    if __import__('os').getenv('E2E_BROWSER_REGRESSIONS') == 'true':
        import importlib.util
        from pathlib import Path
        spec = importlib.util.spec_from_file_location('portal_browser', Path(__file__).with_name('domain-browser-regressions.py'))
        browser = importlib.util.module_from_spec(spec); spec.loader.exec_module(browser)
        browser.run(stack, config, contract['contractNumber'], actor, check)
    with concurrent.futures.ThreadPoolExecutor(max_workers=4) as pool:
        replies = list(pool.map(lambda _: stack.request(18888, '/api/v1' + path + '/receipt', 'POST', {'documentSha256': digest}, tokens[actor]), range(4)))
    check('concurrent receipt retries are idempotent', all(reply[0] == 200 and reply[1]['result']['portal_received_by_me'] is True for reply in replies))
    check('one immutable delivery receipt persists', sql('SELECT count(*) FROM contract_portal_receipts WHERE contract_number=%s', (contract['contractNumber'],))[0][0] == 1)
    call('malformed PDF never reaches review', path + '/submission', 'POST', {**payload, 'signedPdfBase64': 'invalid'}, actor, expected=400)
    submitted, _ = call('portal delivery unlocks submission without SMTP', path + '/submission', 'POST', payload, actor)
    check('signed return waits for independent review', submitted['status'] == 'PENDING_REVIEW')
    decision = {'approve': True, 'signerAuthorityChecked': True, 'signatureValidated': True, 'documentMatched': True,
                'evidenceReference': 'Synthetic manual review fixture; no real signature certification'}
    call('issuer cannot self-approve', path + '/review', 'POST', decision, expected=409)
    call('customer cannot use admin archive', '/contracts/' + contract['contractNumber'], 'DELETE', actor=actor, expected=403)
    call('retired signing API is explicitly gone', '/contracts/' + contract['contractNumber'] + '/sign', 'POST',
         {'signedByUsername': username}, expected=410)
    check('no sandbox email becomes SENT', sql("SELECT count(*) FROM contract_mail_inbox WHERE status='SENT'")[0][0] == 0)
    check('submission cannot activate contract by itself', sql('SELECT contract_status FROM b2b_contracts WHERE contract_number=%s', (contract['contractNumber'],))[0][0] == 'DRAFT')
    second_admin = 'independent_' + uuid.uuid4().hex[:8]
    call('provision independent contract reviewer', '/users', 'POST', {'username': second_admin, 'password': config['password'],
         'email': second_admin + '@example.invalid', 'roles': ['ADMIN']})
    config['users']['independentAdmin'] = second_admin
    tokens['independentAdmin'], _, _ = stack.login(config, 'independentAdmin')
    call('incomplete independent decision is rejected', path + '/review', 'POST', {**decision, 'signatureValidated': False}, 'independentAdmin', expected=409)
    rejected, _ = call('independent reviewer requests correction', path + '/review', 'POST', {'approve': False, 'reason': 'Synthetic return document correction'}, 'independentAdmin')
    check('rejection remains draft', rejected['status'] == 'REJECTED')
    call('recipient can resubmit same acknowledged version', path + '/submission', 'POST', payload, actor)
    approved, _ = call('independent manual review completes simulated cooperation workflow', path + '/review', 'POST', decision, 'independentAdmin')
    check('manual review is clearly identified and contract activated once', approved['status'] == 'APPROVED' and approved['verification_method'] == 'MANUAL_INDEPENDENT_REVIEW' and sql('SELECT contract_status FROM b2b_contracts WHERE contract_number=%s', (contract['contractNumber'],))[0][0] == 'SIGNED_ACTIVE')
    call('repeated decision conflicts without duplicate activation', path + '/review', 'POST', decision, 'independentAdmin', expected=409)
    shipment, _ = call('approved partner creates its own shipment', '/shipments', 'POST', {
        'shipmentCode': 'PORTAL-' + uuid.uuid4().hex[:8], 'customerId': profile['customerId'],
        'originName': 'Synthetic pickup', 'originLatitude': 10.83, 'originLongitude': 106.75,
        'destinationName': 'Synthetic delivery', 'destinationLatitude': 10.95, 'destinationLongitude': 106.82,
        'cargoWeightTons': 5}, actor)
    spot, _ = call('create trip contract under approved partnership', '/contracts', 'POST', {
        'contractType': 'SPOT_TRIP', 'shipmentCode': shipment['shipmentCode'], 'customerId': profile['customerId'],
        'customerName': 'Synthetic portal acceptance', 'contractValueVnd': 1000, 'autoSign': False}, actor, expected=201)
    spot_path = '/contracts/' + spot['contractNumber'] + '/verification'
    trip_review, _ = call('issue trip contract PDF', spot_path + '/invite', 'POST')
    trip_pdf, _ = call('download trip contract PDF', spot_path + '/document', actor=actor)
    call('record trip contract portal receipt', spot_path + '/receipt', 'POST', {'documentSha256': trip_review['document_sha256']}, actor)
    call('submit trip contract returned PDF', spot_path + '/submission', 'POST', {
        'representativeName': 'Synthetic Representative', 'documentSha256': trip_review['document_sha256'], 'signedPdfBase64': trip_pdf}, actor)
    call('independent simulated review approves trip contract', spot_path + '/review', 'POST', decision, 'independentAdmin')
    payment, _ = call('approved contracts permit Net30 reservation without provider payment', '/payments', 'POST', {
        'shipmentCode': shipment['shipmentCode'], 'customerId': profile['customerId'], 'customerName': 'Synthetic portal acceptance',
        'paymentMethod': 'GREEN_CREDIT_NET30', 'baseFreightVnd': 1000, 'powertrainType': 'DIESEL', 'instantConfirm': False}, actor, expected=201)
    check('Net30 persists as debt and reserves exact contract credit', payment['paymentStatus'] == 'NET30_CREDIT' and
          sql('SELECT used_credit_vnd FROM b2b_contracts WHERE contract_number=%s', (contract['contractNumber'],))[0][0] == 1080 and
          sql('SELECT credit_contract_id FROM payment_transactions WHERE transaction_code=%s', (payment['transactionCode'],))[0][0] == contract['id'])
