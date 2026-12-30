#!/usr/bin/env python3
"""Fill only blank secret fields, keep existing keys stable, and never print credentials."""
import base64
import os
from pathlib import Path
import secrets
import sys

target = Path(sys.argv[1] if len(sys.argv) > 1 else '.env.production')
if not target.exists():
    target.write_text(Path('infra/production/.env.production.example').read_text())
keys = {'MYSQL_PASSWORD', 'MYSQL_ROOT_PASSWORD', 'REDIS_PASSWORD', 'MONGO_ROOT_PASSWORD',
        'MONGO_APP_PASSWORD', 'JWT_SIGNER_KEY', 'DOCUMENT_SIGNING_KEY', 'CCADRO_INTERNAL_TOKEN', 'CHAT_TICKET_SECRET'}
result = []
for line in target.read_text().splitlines():
    name, separator, value = line.partition('=')
    if separator and name in keys and not value.strip():
        value = base64.b64encode(secrets.token_bytes(48)).decode() if name == 'DOCUMENT_SIGNING_KEY' else secrets.token_urlsafe(64)
        line = name + '=' + value
    result.append(line)
# Atomic replacement preserves readers of the old file; restrictive mode is set before writing.
temporary = target.with_suffix(target.suffix + '.tmp')
descriptor = os.open(temporary, os.O_WRONLY | os.O_CREAT | os.O_EXCL, 0o600)
with os.fdopen(descriptor, 'w') as output:
    output.write('\n'.join(result) + '\n')
os.replace(temporary, target)
print(f'Updated {target}; existing nonblank values preserved. Configure the domain and providers before deployment.')
