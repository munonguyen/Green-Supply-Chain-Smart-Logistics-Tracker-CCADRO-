#!/usr/bin/env python3
"""Create a new private deployment config; never overwrite existing credentials."""
import argparse
import base64
import os
import pathlib
import re
import secrets
import subprocess
from config import ROOT, SECRET_KEYS, validate_host

p = argparse.ArgumentParser(description=__doc__)
p.add_argument('--host', required=True)
p.add_argument('--email', required=True)
p.add_argument('--output', type=pathlib.Path, required=True)
a = p.parse_args()
validate_host(a.host)
if not re.fullmatch(r'[a-zA-Z0-9_.+\-]+@[a-zA-Z0-9.\-]+\.[a-zA-Z]+', a.email):
    raise SystemExit('Valid ACME email required')
sha = subprocess.check_output(['git', 'rev-parse', 'HEAD'], cwd=ROOT, text=True).strip()
values = {'PUBLIC_HOST': a.host, 'ACME_EMAIL': a.email, 'RELEASE_TAG': sha, 'MYSQL_DATABASE': 'verdant',
          'KAFKA_CLUSTER_ID': base64.urlsafe_b64encode(secrets.token_bytes(16)).decode().rstrip('=')}
values.update({'TLS_DIRECTORY':str(a.output.resolve().parent/'tls'), 'ACME_DIRECTORY':str(a.output.resolve().parent/'acme')})
values.update({key: secrets.token_hex(64 if key == 'JWT_SIGNER_KEY' else 32) for key in SECRET_KEYS})
fd = os.open(a.output, os.O_WRONLY | os.O_CREAT | os.O_EXCL, 0o600)
with os.fdopen(fd, 'w') as f:
    f.write('# Private; keep outside Git, separate from image locks and backups.\n')
    f.writelines(f'{key}={value}\n' for key, value in values.items())
print('Created private configuration. No secrets were printed.')
