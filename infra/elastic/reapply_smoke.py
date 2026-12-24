#!/usr/bin/env python3
"""Reapply this isolated deployment and verify that credentials and existing logs survive."""
import subprocess
import sys

from manage import HERE, ROOT, STREAM, Stack

stack = Stack(ROOT / '.local/elastic')
files = ['elastic_password', 'filebeat_api_key', 'kibana_token', 'kibana_user_password']
before = {name: (stack.state / name).read_bytes() for name in files}
count = stack.api('GET', '/' + STREAM + '/_count')['count']
subprocess.run([sys.executable, str(HERE / 'manage.py'), 'start'], check=True)
if any((stack.state / name).read_bytes() != content for name, content in before.items()):
    raise SystemExit('Deployment reapplication changed credentials unexpectedly')
if stack.api('GET', '/' + STREAM + '/_count')['count'] < count:
    raise SystemExit('Deployment reapplication lost existing log events')
if stack.kibana_api('GET', '/api/data_views/data_view/verdant-logs')['data_view']['id'] != 'verdant-logs':
    raise SystemExit('Expected Kibana data view is unavailable after reapplication')
print('PASS reapplying deployment retains credentials, data and the Kibana data view')
