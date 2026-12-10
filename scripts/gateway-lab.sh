#!/usr/bin/env bash
set -euo pipefail
TASK_ROOT=$(cd "$(dirname "$0")/.." && pwd)
cd "$TASK_ROOT"
compose=(docker compose --env-file infra/gateway/images.env -f infra/gateway/compose.yaml)
case "${1:-}" in
  up) "${compose[@]}" up --build -d --wait ;;
  test)
    if [[ "${WAF_MODE:-On}" != On ]]; then echo 'Acceptance requires blocking WAF mode On' >&2; exit 1; fi
    python3 infra/gateway/acceptance.py
    python3 infra/gateway/restore-drill.py
    python3 infra/gateway/registry-failover.py
    python3 infra/gateway/load-test.py
    ;;
  down) "${compose[@]}" down ;;
  *) echo 'Usage: scripts/gateway-lab.sh up|test|down' >&2; exit 2 ;;
esac
