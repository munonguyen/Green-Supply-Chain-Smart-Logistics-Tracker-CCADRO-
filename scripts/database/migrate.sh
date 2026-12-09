#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/../.."
if [[ -f .env ]]; then set -a; source .env; set +a; fi
: "${MYSQL_PASSWORD:?Set MYSQL_PASSWORD in .env}"
export MYSQL_PASSWORD="${MYSQL_MIGRATION_PASSWORD:-${MYSQL_ROOT_PASSWORD:?Set a schema migration credential}}"
mvn -N -f backend/pom.xml flyway:migrate \
  -DMYSQL_HOST="${MYSQL_HOST:-localhost}" -DMYSQL_PORT="${MYSQL_PORT:-3306}" \
  -DMYSQL_DATABASE="${MYSQL_DATABASE:-ccadro}" -DMYSQL_USER="${MYSQL_MIGRATION_USER:-root}"
