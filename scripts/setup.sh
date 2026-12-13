#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
TASK_ENV_FILE=${CCADRO_ENV_FILE:-.env}
for tool in java mvn node npm python3 docker curl; do
  command -v "$tool" >/dev/null || { echo "Missing required tool: $tool" >&2; exit 1; }
done
docker compose version >/dev/null
[[ -f "$TASK_ENV_FILE" ]] || cp .env.example "$TASK_ENV_FILE"
export CCADRO_ENV_FILE=$TASK_ENV_FILE
# Development-only secrets are generated once, outside version control.
python3 - <<'PY'
from pathlib import Path
import secrets,os,re
p=Path(os.environ['CCADRO_ENV_FILE']);s=p.read_text()
for key,size in [('MYSQL_PASSWORD',32),('MYSQL_ROOT_PASSWORD',48),('JWT_SIGNER_KEY',64),('CCADRO_INTERNAL_TOKEN',32),('CCADRO_PAYMENT_WEBHOOK_SECRET',32)]:
    match=re.search('^'+key+'=(.*)$',s,re.M)
    if not match or not match[1].strip():
        line=key+'='+secrets.token_hex(size)
        s=re.sub('^'+key+'=.*$',line,s,flags=re.M) if match else s+'\n'+line+'\n'
p.write_text(s);os.chmod(p,0o600)
PY
source scripts/lib/dev-env.sh
source scripts/chat-env.sh
docker compose --env-file "$TASK_ENV_FILE" up -d --wait --wait-timeout 180
bash scripts/kafka-topics.sh
./scripts/database/migrate.sh
python3 -m venv .venv
.venv/bin/python -m pip install -r scripts/database/requirements.txt
mvn -f backend/pom.xml package -DskipTests
npm --prefix frontend ci
npm --prefix frontend run build
printf 'Setup complete. Run make start. For a new empty database, see docs/MYSQL_MIGRATION.md to provision an administrator.\n'
