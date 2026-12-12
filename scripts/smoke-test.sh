#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
source scripts/lib/dev-env.sh
exec python3 scripts/smoke-test.py "$@"
