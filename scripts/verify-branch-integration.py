#!/usr/bin/env python3
"""Verify captured tips, or their tree-identical recorded rewrites, in HEAD history."""
import csv
import json
import subprocess
from pathlib import Path

root = Path(__file__).resolve().parents[1]
manifest = json.loads((root / 'docs/integration/remote-branches.json').read_text())
mapping_file = root / 'docs/development/history-rewrite/commit-map-20261210.csv'
with mapping_file.open() as source:
    rewritten = {row['old']: row['new'] for row in csv.DictReader(source)}


def ancestor(commit):
    return subprocess.run(
        ['git', 'merge-base', '--is-ancestor', commit, 'HEAD'],
        cwd=root, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL,
    ).returncode == 0


def tree(commit):
    result = subprocess.run(
        ['git', 'rev-parse', '--verify', commit + '^{tree}'],
        cwd=root, capture_output=True, text=True,
    )
    return result.stdout.strip() if result.returncode == 0 else None


missing = []
details = []
mapped = 0
for ref in manifest['remoteBranches']:
    original = ref['commit']
    if ancestor(original):
        continue
    replacement = rewritten.get(original)
    if replacement and ancestor(replacement):
        original_tree = tree(original)
        if original_tree and original_tree == tree(replacement):
            mapped += 1
            continue
        reason = 'Original object unavailable or recorded rewrite changed its source tree'
    else:
        reason = 'Neither captured tip nor its recorded rewrite is an ancestor of HEAD'
    missing.append(ref['branch'])
    details.append({'branch': ref['branch'], 'reason': reason})
print(json.dumps({
    'baseline': manifest['baseline'],
    'resolvedBaselineCommit': rewritten.get(manifest['baseline']['commit'], manifest['baseline']['commit']),
    'capturedBranches': len(manifest['remoteBranches']),
    'verifiedThroughTreeIdenticalRewrite': mapped,
    'missing': missing,
    'failureDetails': details,
    'objectRequirement': 'Fetch all branches including backup/integrate-before-redate-20261210 to compare original trees.',
    'result': 'FAIL' if missing else 'PASS',
}, ensure_ascii=False, indent=2))
raise SystemExit(bool(missing))
