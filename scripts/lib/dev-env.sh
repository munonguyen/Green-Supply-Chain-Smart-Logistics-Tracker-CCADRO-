# Sourced from root scripts after cd to repository root.
TASK_ENV_FILE=${CCADRO_ENV_FILE:-.env}
[[ -f "$TASK_ENV_FILE" ]] || { echo "Missing $TASK_ENV_FILE; run make setup first." >&2; exit 1; }
set -a
source "$TASK_ENV_FILE"
set +a
export DB_HOST=${MYSQL_HOST:-127.0.0.1} DB_PORT=${MYSQL_PORT:-3306}
export DB_NAME=${MYSQL_DATABASE:-ccadro} DB_USER=${MYSQL_USER:-ccadro}
export DB_PASSWORD=${MYSQL_PASSWORD:?Run make setup to generate credentials}
