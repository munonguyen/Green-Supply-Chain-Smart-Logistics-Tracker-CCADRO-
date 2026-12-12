#!/usr/bin/env python3
"""Create local development credentials once. Never overwrite an existing .env."""
from pathlib import Path
import secrets
path=Path(__file__).resolve().parents[1]/'.env'
if path.exists():
    print('.env already exists; left unchanged.')
else:
    lines=[f'{name}={secrets.token_urlsafe(32)}' for name in ['MYSQL_ROOT_PASSWORD','IDENTITY_DB_PASSWORD','LOGISTICS_DB_PASSWORD','CARBON_DB_PASSWORD','INTERNAL_JWT_SECRET','APP_INITIAL_PASSWORD']]
    lines+=['APP_DEMO_ENABLED=true','MYSQL_PORT=3307','APP_PORT=8088','SESSION_COOKIE_SECURE=false']
    with path.open('x',encoding='utf-8') as output:
        path.chmod(0o600)
        output.write('\n'.join(lines)+'\n')
    print('Created .env. Read APP_INITIAL_PASSWORD there before logging in. Do not commit this file.')
