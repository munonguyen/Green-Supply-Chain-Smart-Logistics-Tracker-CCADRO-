#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
[[ "${CCADRO_ALLOW_DATABASE_RESET:-false}" == true ]] || { echo 'This destroys local data. Set CCADRO_ALLOW_DATABASE_RESET=true explicitly.' >&2; exit 1; }
set -a; source .env; set +a
export MYSQL_PASSWORD="${MYSQL_MIGRATION_PASSWORD:-${MYSQL_ROOT_PASSWORD:?Set a schema migration credential}}"
# Flyway knows the configured schema; credentials remain in the environment.
mvn -N -f backend/pom.xml flyway:clean -Dflyway.cleanDisabled=false \
 -DMYSQL_HOST="${MYSQL_HOST:-localhost}" -DMYSQL_PORT="${MYSQL_PORT:-3306}" \
 -DMYSQL_DATABASE="${MYSQL_DATABASE:-ccadro}" -DMYSQL_USER="${MYSQL_MIGRATION_USER:-root}"
./scripts/database/migrate.sh
