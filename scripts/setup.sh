#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
[[ -f .env ]] || cp .env.example .env
# Development-only secrets are generated once, outside version control.
python3 - <<'PY'
from pathlib import Path
import secrets,os,re,base64
p=Path('.env');s=p.read_text()
for key,size in [('MYSQL_PASSWORD',32),('MYSQL_ROOT_PASSWORD',48),('JWT_SIGNER_KEY',64),('DOCUMENT_SIGNING_KEY',48)]:
    match=re.search('^'+key+'=(.*)$',s,re.M)
    if not match or not match[1].strip():
        value=base64.b64encode(secrets.token_bytes(size)).decode() if key=='DOCUMENT_SIGNING_KEY' else secrets.token_hex(size)
        line=key+'='+value
        s=re.sub('^'+key+'=.*$',line,s,flags=re.M) if match else s+'\n'+line+'\n'
p.write_text(s);os.chmod(p,0o600)
PY
set -a; source .env; set +a
source scripts/chat-env.sh
docker compose up -d --wait --wait-timeout 180
./scripts/database/migrate.sh
mvn -f backend/pom.xml test-compile
npm --prefix frontend ci
printf 'Setup complete. Run make start. For a new empty database, see docs/MYSQL_MIGRATION.md to provision an administrator.\n'
