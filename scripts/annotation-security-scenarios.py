"""Acceptance for service annotations and extracted query/write boundaries on isolated fixtures."""
import json
import re
import uuid


def run(stack, config, tokens, check):
    # Bypass the Gateway deliberately: service filters must reject forged identity metadata too.
    for index, service in enumerate(stack.SERVICES[1:], start=1):
        rows = json.loads((stack.ROOT / 'backend' / service / 'src/test/resources/service-permission-baseline.json').read_text())
        route = next(row for row in rows if row['verb'] == 'GET' and not row['publicIngress'])
        path = re.sub(r'\{[^}]+\}', str(uuid.uuid4()), route['path'])
        for label, headers in (
            ('forged identity headers', {'X-Auth-Username': config['users']['admin'], 'X-Auth-Scope': 'ROLE_ADMIN'}),
            ('invalid peer credential', {'X-Internal-Token': 'invalid-fixture-credential'}),
        ):
            status, _, _ = stack.request(18000 + index, path, headers=headers)
            check(service + ' rejects direct ' + label, status == 401, {'http': status})

    def api(path, method='GET', body=None, actor='admin', expected=(200, 201)):
        status, raw, _ = stack.request(18888, '/api/v1' + path, method, body, tokens[actor])
        check('annotation workflow ' + method + ' ' + path.split('?')[0], status in expected, {'http': status})
        return raw.get('result')

    # Servlet async responses must retain verified authentication on both direct and Gateway dispatch.
    for port in (18000, 18888):
        status, body, _ = stack.request(port, '/api/v1/admin/system/health', token=tokens['admin'])
        report = body.get('result') or {}
        check('reactive runtime health preserves admin response through ' + str(port),
              status == 200 and report.get('expectedServiceCount') == 12 and len(report.get('services', [])) == 12,
              {'http': status})
        for account, role in (('alice', 'customer'), ('driver', 'driver')):
            status, _, _ = stack.request(port, '/api/v1/admin/system/health', token=tokens[account])
            check('reactive runtime health denies ' + role + ' through ' + str(port), status == 403, {'http': status})
        status, _, _ = stack.request(port, '/api/v1/admin/system/health', headers={
            'X-Auth-Username': config['users']['admin'], 'X-Auth-Scope': 'ROLE_ADMIN'})
        check('reactive runtime health rejects forged principal through ' + str(port), status == 401, {'http': status})

    def sql(statement, values=()):
        with stack.db(config) as connection, connection.cursor() as cursor:
            cursor.execute(statement, values or None)
            return cursor.fetchall() if cursor.description else cursor.rowcount

    # Exercise the named JPA/JDBC parameters and preserve tenant ownership after extraction.
    shipment = sql("SELECT id FROM shipment WHERE customer_id='QA-A' AND NOT is_deleted ORDER BY created_at,id LIMIT 1")[0][0]
    code = 'ANNOTATION-' + uuid.uuid4().hex[:10]
    api('/assets/containers', 'POST', {'containerCode': code + '-INVALID', 'containerType': 'DRY_40FT'}, expected=(400,))
    api('/assets/containers', 'POST', {'containerCode': code + '-INVALID', 'containerType': 'DRY_40FT', 'tareWeightTons': -1, 'maxPayloadTons': 20}, expected=(400,))
    check('invalid container weights never reach SQL', sql('SELECT COUNT(*) FROM container WHERE container_code=%s', (code + '-INVALID',))[0][0] == 0)
    container = api('/assets/containers', 'POST', {
        'containerCode': code, 'containerType': 'DRY_40FT', 'tareWeightTons': 2,
        'maxPayloadTons': 20, 'ownerName': 'Synthetic owner', 'isoType': '45G1',
        'telematicsModel': 'Fixture device',
    })
    sql('UPDATE container SET assigned_shipment_id=%s,assigned_driver_id=%s WHERE container_code=%s', (shipment, config['driver'], code))
    own = api('/assets/customer/containers?shipmentIds=' + shipment, actor='alice')
    check('customer container query returns its assigned container', isinstance(own, list) and any(row['containerCode'] == code for row in own))
    other = api('/assets/customer/containers?shipmentIds=' + shipment, actor='bob')
    check('customer container query cannot read another customer container', other == [])
    drivers = api('/assets/customer/drivers/page?size=20', actor='alice')
    check('customer driver query binds customerId correctly', isinstance(drivers, dict) and any(row['id'] == config['driver'] for row in drivers.get('content', [])))

    # Lock, update and append audit note must share the application-service transaction.
    previous = {key: str(container.get(key) or '') for key in ('responsibleCompanyId', 'ownerName', 'isoType', 'telematicsModel')}
    previous['sealNumber'] = container.get('eSealNumber') or ''
    updated = api('/assets/containers/' + code + '/profile', 'PUT', {
        'ownerName': 'Updated synthetic owner', 'isoType': previous['isoType'],
        'telematicsModel': previous['telematicsModel'], 'sealNumber': previous['sealNumber'],
        'previousValues': previous, 'reason': 'Synthetic annotation transaction acceptance',
    })
    check('profile application service persists corrected owner', isinstance(updated, dict) and updated.get('ownerName') == 'Updated synthetic owner')
    note = api('/assets/containers/' + code + '/dispatch-notes', 'POST', {'category': 'OPERATIONS', 'content': ' Synthetic note '})
    check('dispatch note persists the verified actor', isinstance(note, dict) and note.get('createdBy') == config['users']['admin'] and note.get('content') == 'Synthetic note')
    api('/assets/containers/' + code + '/dispatch-notes', actor='driver', expected=(403,))
    notes = sql('SELECT COUNT(*) FROM container_dispatch_note WHERE container_code=%s', (code,))
    check('profile audit and dispatch note both committed', notes[0][0] == 2)

    # The queue already owns its atomic transaction; the extracted service must keep its SQL audit intact.
    event = str(uuid.uuid4())
    sql("INSERT INTO outbox_event(id,aggregate_type,aggregate_id,event_type,kafka_topic,status) VALUES(%s,'TRACKING_ALERT',%s,'FIXTURE','fixture','FAILED_DLQ')", (event, str(uuid.uuid4())))
    api('/notifications/relay/TRACKING_ALERT/' + event + '/retry', 'POST', {'reason': 'Synthetic acceptance'})
    audit = sql('SELECT actor,reason FROM relay_retry_audit WHERE event_id=%s', (event,))
    check('relay retry audit uses the actor column and verified principal', len(audit) == 1 and audit[0] == (config['users']['admin'], 'Synthetic acceptance'))
    api('/notifications/relay/TRACKING_ALERT/' + event + '/retry', 'POST', {'reason': 'Repeat must conflict'}, expected=(409,))
    check('repeated relay retry cannot duplicate the audit', sql('SELECT COUNT(*) FROM relay_retry_audit WHERE event_id=%s', (event,))[0][0] == 1)
