#!/usr/bin/env python3
"""Read-only access checks plus login/logout against a loopback development gateway."""
import json
import os
import urllib.error
import urllib.parse
import urllib.request

base = os.environ.get('CCADRO_TEST_GATEWAY', 'http://127.0.0.1:8888').rstrip('/')
parsed = urllib.parse.urlparse(base)
if parsed.hostname not in ('127.0.0.1', 'localhost', '::1') or parsed.username or parsed.password:
    raise SystemExit('Only loopback development/test gateways are supported.')
roles = ('ADMIN', 'OPERATOR', 'DISPATCHER', 'DRIVER', 'SAFETY_MANAGER', 'ESG_AUDITOR',
         'CUSTOMER', 'SHIPPER', 'HUB_MANAGER', 'HUB_SHIPPER', 'HUB_AUDITOR')


def request(path, body=None, token=None):
    headers = {'Content-Type': 'application/json'}
    if token:
        headers['Authorization'] = 'Bearer ' + token
    req = urllib.request.Request(base + path, headers=headers,
                                 data=json.dumps(body).encode() if body is not None else None)
    try:
        with urllib.request.urlopen(req, timeout=12) as response:
            return response.status, json.load(response)
    except urllib.error.HTTPError as error:
        return error.code, {}


failures = []
for role in roles:
    username = os.environ.get('CCADRO_TEST_' + role + '_USERNAME', role.lower())
    status, response = request('/api/v1/auth/token', {'username': username, 'password': os.environ.get('CCADRO_TEST_' + role + '_PASSWORD', '123')})
    auth = response.get('result', {})
    token = auth.get('token')
    valid = status == 200 and auth.get('role') == role and bool(token)
    if token:
        me_status, me = request('/api/v1/users/me', token=token)
        profile = me.get('result', {})
        group = next((r.get('businessRole') for r in profile.get('roles', []) if r['name'] == role), None)
        expected_group = role if role in ('ADMIN', 'DRIVER', 'CUSTOMER') else 'DRIVER' if role == 'HUB_SHIPPER' else 'OPERATOR'
        allowed = {
            'ADMIN': '/roles', 'OPERATOR': '/assets/containers', 'DISPATCHER': '/shipments',
            'SAFETY_MANAGER': '/assets/containers', 'ESG_AUDITOR': '/carbon/benchmarks',
            'DRIVER': '/tracking/trips', 'CUSTOMER': '/shipments/customer/' + urllib.parse.quote(profile.get('customerId') or '', safe=''),
        }.get(role, '/hub-shipper/workspace')
        flow_status, _ = request('/api/v1' + allowed, token=token)
        valid = valid and me_status == 200 and group == expected_group and auth.get('businessRole') == expected_group and flow_status == 200
        if role != 'ADMIN':
            denied, _ = request('/api/v1/roles', token=token)
            valid = valid and denied == 403
        print(f'  {group or "?"} · {allowed.split("?")[0]} HTTP {flow_status}')
        request('/api/v1/auth/logout', {'token': token}, token=token)
        revoked_status, _ = request('/api/v1/users/me', token=token)
        valid = valid and revoked_status == 401
    print(f'{username:16} login/profile/workspace/logout: {"PASS" if valid else "FAIL"} (HTTP {status})')
    if not valid:
        failures.append(username)
raise SystemExit(1 if failures else 0)
