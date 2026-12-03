#!/usr/bin/env python3
"""Verify every captured remote branch tip is an ancestor of the current checkout."""
import json
import subprocess
from pathlib import Path

root = Path(__file__).resolve().parents[1]
manifest = json.loads((root / 'docs/integration/remote-branches.json').read_text())
missing = []
for ref in manifest['remoteBranches']:
    result = subprocess.run(
        ['git', 'merge-base', '--is-ancestor', ref['commit'], 'HEAD'],
        cwd=root, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL,
    )
    if result.returncode:
        missing.append(ref['branch'])
print(json.dumps({
    'baseline': manifest['baseline'],
    'capturedBranches': len(manifest['remoteBranches']),
    'missing': missing,
    'result': 'FAIL' if missing else 'PASS',
}, ensure_ascii=False, indent=2))
raise SystemExit(bool(missing))
