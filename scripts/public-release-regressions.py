"""Public-readiness regressions on the existing owned synthetic stack; no SMS/email/provider sends."""
import concurrent.futures
import uuid


def run(stack, config, tokens, check):
    def call(label, path, method='GET', body=None, actor='admin', expected=(200,), port=18888, headers=None, token=None):
        status, raw, response_headers = stack.request(port, '/api/v1' + path, method, body,
                                                     token if token is not None else tokens.get(actor), headers)
        check(label, status in expected, {'http': status})
        return raw.get('result'), response_headers

    def sql(statement, params=()):
        with stack.db(config) as connection, connection.cursor() as cursor:
            cursor.execute(statement, params)
            return cursor.fetchall() if cursor.description else cursor.rowcount

    reviewer = 'release_reviewer_' + uuid.uuid4().hex[:8]
    call('release admin provisions reviewer', '/users', 'POST', {
        'username': reviewer, 'password': config['password'], 'email': reviewer + '@example.invalid', 'roles': ['REVIEWER']})
    config['users']['releaseReviewer'] = reviewer
    tokens['releaseReviewer'], _, _ = stack.login(config, 'releaseReviewer')
    suffix = uuid.uuid4().hex[:10]
    candidate = {'fullName': 'Synthetic public-readiness applicant', 'email': 'release_' + suffix + '@example.invalid',
                 'phone': '0900000000', 'nationalId': 'REL-' + suffix, 'appliedRoleCode': 'OPERATOR'}
    with concurrent.futures.ThreadPoolExecutor(max_workers=4) as pool:
        replies = list(pool.map(lambda _: stack.request(18888, '/api/v1/careers/apply', 'POST', candidate), range(4)))
    check('concurrent recruitment has one winner and explicit duplicate responses',
          sum(reply[0] == 200 for reply in replies) == 1 and all(reply[0] in (200, 400, 409) for reply in replies),
          {'http': [reply[0] for reply in replies]})
    check('SQL enforces one open application for candidate',
          sql('SELECT count(*) FROM job_applications WHERE email=%s', (candidate['email'],))[0][0] == 1)
    submitted = next(reply[1]['result'] for reply in replies if reply[0] == 200)
    application = submitted['application']
    for stage in ('SCREENING', 'INTERVIEW_OR_DRIVE_TEST', 'COMPLIANCE_CHECKING'):
        call('release reviewer advances ' + stage, '/applications/' + application['id'] + '/stage', 'PATCH',
             {'applicationStatus': stage}, 'releaseReviewer')
    approved, _ = call('release reviewer onboards candidate', '/applications/' + application['id'] + '/approve',
                       'POST', {}, 'releaseReviewer')
    password = approved['temporaryPassword']
    check('onboarding credential is independent of lookup PIN and meets policy',
          len(password) >= 12 and password != 'Ccadro@' + submitted['lookupPin'])
    username = approved['onboardedUsername']
    auth, auth_headers = call('new employee logs in with temporary credential', '/auth/token', 'POST',
                             {'username': username, 'password': password}, actor=None)
    token = auth['token']
    check('new employee has mandatory rotation flag', auth['mustChangePassword'] is True)
    claims, _ = call('temporary token introspection has no business grants', '/auth/introspect', 'POST', {'token': token}, actor=None, port=18000)
    check('central introspection restricts setup session', claims['scope'] == 'PASSWORD_CHANGE_REQUIRED')
    for port in (18888, 18000):
        profile, _ = call('temporary employee can read own profile via ' + str(port), '/users/me', port=port, token=token)
        check('profile retains mandatory flag across reload ' + str(port), profile.get('mustChangePassword') is True)
        call('temporary employee cannot update own business profile via ' + str(port), '/users/me', 'PUT',
             {'firstName': 'Blocked'}, expected=(403,), port=port, token=token)
    for port in (18888, 18001):
        call('temporary employee cannot read fleet via ' + str(port), '/assets/vehicles/page', expected=(403,), port=port, token=token)
    for port in (18888, 18000):
        call('weak password rejected during setup via ' + str(port), '/auth/change-password', 'POST',
             {'currentPassword': password, 'newPassword': 'a1B'}, expected=(400,), port=port, token=token)
    cookie = next((value for key, value in auth_headers.items() if key.lower() == 'set-cookie'), '').split(';', 1)[0]
    call('setup refresh requires browser Origin', '/auth/refresh', 'POST', {}, actor=None,
         headers={'Cookie': cookie}, token=token, expected=(403,))
    call('setup refresh rejects foreign Origin', '/auth/refresh', 'POST', {}, actor=None,
         headers={'Cookie': cookie, 'Origin': 'https://foreign.example.invalid'}, token=token, expected=(403,))
    rotated, _ = call('cookie refresh preserves restricted setup session', '/auth/refresh', 'POST', {}, actor=None,
                      headers={'Cookie': cookie, 'Origin': 'http://localhost:5173'}, token=token)
    token = rotated['token']
    call('refreshed temporary token cannot access fleet', '/assets/vehicles/page', expected=(403,), token=token)
    replacement = 'Release-fixture-' + uuid.uuid4().hex
    call('employee rotates credential through allowed endpoint', '/auth/change-password', 'POST',
         {'currentPassword': password, 'newPassword': replacement}, token=token)
    call('rotation revokes previous token', '/users/me', expected=(401,), token=token)
    auth, _ = call('employee signs in again after rotation', '/auth/token', 'POST',
                   {'username': username, 'password': replacement}, actor=None)
    check('rotation clears setup flag', auth['mustChangePassword'] is False)
    call('employee business access is restored after rotation', '/assets/vehicles/page', token=auth['token'])

    # Use the completed trip from the real delivery/empty-return scenario, not a fabricated relation.
    trip, shipment = sql("""SELECT t.id,s.shipment_code FROM trip t JOIN shipment s ON s.id=t.shipment_id
        WHERE t.driver_id=%s AND t.status='COMPLETED' AND s.status='COMPLETED' AND s.customer_id='QA-A'
        AND NOT t.is_deleted AND NOT s.is_deleted ORDER BY t.created_at,t.id LIMIT 1""", (config['driver'],))[0]
    path = '/assets/drivers/' + config['driver']
    rows, _ = call('customer sees eligible delivered trip', path + '/reviewable-trips', actor='alice')
    check('eligible list includes correct trip', any(row['tripId'] == trip for row in rows))
    rows, _ = call('unrelated customer has no eligible trip', path + '/reviewable-trips', actor='bob')
    check('eligible list remains tenant scoped', rows == [])
    payload = {'tripId': trip, 'rating': 2, 'comment': 'Synthetic verified feedback', 'authorName': 'Synthetic customer'}
    before = sql('SELECT count(*) FROM driver_review WHERE driver_id=%s', (config['driver'],))[0][0]
    call('unrelated customer cannot submit trip review', path + '/reviews', 'POST', payload, 'bob', expected=(403,))
    call('fabricated trip cannot be reviewed', path + '/reviews', 'POST', {**payload, 'tripId': str(uuid.uuid4())}, 'alice', expected=(403,))
    call('missing trip cannot be replaced by invented shipment', path + '/reviews', 'POST',
         {'rating': 1, 'shipmentCode': 'NONEXISTENT'}, 'alice', expected=(400,))
    call('operator cannot impersonate customer feedback', path + '/reviews', 'POST', payload, 'operator', expected=(403,))
    call('customer cannot forge shipment reference', path + '/reviews', 'POST', {**payload, 'shipmentCode': 'NONEXISTENT'}, 'alice', expected=(409,))
    check('invalid review attempts never persist', sql('SELECT count(*) FROM driver_review WHERE driver_id=%s', (config['driver'],))[0][0] == before)
    with concurrent.futures.ThreadPoolExecutor(max_workers=4) as pool:
        replies = list(pool.map(lambda _: stack.request(18888, '/api/v1' + path + '/reviews', 'POST', payload, tokens['alice']), range(8)))
    check('concurrent feedback retries return the same committed ID',
          all(reply[0] == 200 for reply in replies) and len({reply[1]['result']['id'] for reply in replies}) == 1,
          {'http': [reply[0] for reply in replies]})
    review = replies[0][1]['result']
    check('one review and authoritative shipment persisted', sql('SELECT shipment_code,submitted_by FROM driver_review WHERE trip_id=%s', (trip,)) == ((shipment, config['users']['alice']),))
    call('changed feedback retry conflicts', path + '/reviews', 'POST', {**payload, 'rating': 5}, 'alice', expected=(409,))
    rows, _ = call('reviewed trip no longer offered for another rating', path + '/reviewable-trips', actor='alice')
    check('rated trip excluded from eligible list', all(row['tripId'] != trip for row in rows))
    check('driver rating matches actual persisted reviews',
          sql('SELECT rating FROM driver WHERE id=%s', (config['driver'],))[0][0] ==
          sql('SELECT ROUND(AVG(rating),2) FROM driver_review WHERE driver_id=%s', (config['driver'],))[0][0])
    handling = {'status': 'IN_PROGRESS', 'correctiveAction': 'Synthetic investigation', 'version': 0}
    call('reviewer handles verified customer feedback', '/assets/quality-reviews/' + review['id'] + '/handling',
         'PATCH', handling, 'releaseReviewer')
    call('stale feedback update is rejected', '/assets/quality-reviews/' + review['id'] + '/handling',
         'PATCH', handling, 'releaseReviewer', expected=(409,))
    call('reviewer resolves verified feedback', '/assets/quality-reviews/' + review['id'] + '/handling',
         'PATCH', {**handling, 'status': 'RESOLVED', 'version': 1, 'resolution': 'Synthetic verified resolution'}, 'releaseReviewer')
    check('reviewer actions preserve two audit entries', sql('SELECT count(*) FROM quality_review_actions WHERE review_id=%s AND actor=%s', (review['id'], reviewer))[0][0] == 2)
