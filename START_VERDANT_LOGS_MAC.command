#!/bin/bash
set -euo pipefail

project_dir="$(cd "$(dirname "$0")" && pwd)"
if ! command -v python3 >/dev/null 2>&1; then
  echo 'Cần Python 3.10+ và Docker Desktop. Cài Python rồi chạy lại.' >&2
  exit 1
fi
cd "$project_dir"
exec python3 infra/elastic/mac.py
