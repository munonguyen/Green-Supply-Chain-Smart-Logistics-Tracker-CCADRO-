"""Bounded diagnostics for the synthetic GitHub job only; never collects application files."""
import json
import os
import subprocess
from manage import Stack, ROOT

if os.environ.get('GITHUB_ACTIONS') != 'true':
    raise SystemExit('This diagnostic is restricted to synthetic CI runs')
stack = Stack(ROOT / '.local/elastic')
credentials = []
for name in ['elastic_password', 'kibana_user_password', 'kibana_token', 'kibana_encryption_key', 'filebeat_api_key']:
    file = stack.state / name
    if file.exists() and file.read_text().strip():
        credentials.append(file.read_text().strip())
for name in ['elasticsearch', 'filebeat', 'kibana']:
    try:
        text = stack.compose('logs', '--no-color', '--tail', '45', name, capture=True).stdout
        for secret in credentials:
            text = text.replace(secret, '[REDACTED]')
        print(name + ' synthetic startup diagnostics:\n' + text[-18000:])
    except (OSError, subprocess.CalledProcessError):
        print(name + ': diagnostics unavailable')
