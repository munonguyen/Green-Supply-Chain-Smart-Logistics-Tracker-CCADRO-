#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
python3 scripts/dev-process.py stop-all
if [[ "${1:-}" == --all ]]; then
  source scripts/lib/dev-env.sh
  docker compose --env-file "$TASK_ENV_FILE" down
fi
echo 'Owned development processes stopped. No process was selected by port.'
