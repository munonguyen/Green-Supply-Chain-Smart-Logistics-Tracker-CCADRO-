#!/usr/bin/env python3
"""Report executed JUnit cases; fail if a required integration suite was absent or entirely skipped."""
import argparse
import json
from pathlib import Path
import sys
import xml.etree.ElementTree as ET

parser = argparse.ArgumentParser()
parser.add_argument('root', type=Path)
parser.add_argument('--require', nargs='*', default=[])
parser.add_argument('--json', type=Path)
args = parser.parse_args()
rows = []
for path in sorted(args.root.glob('**/target/surefire-reports/TEST-*.xml')):
    suite = ET.parse(path).getroot()
    cases = list(suite.iter('testcase'))
    rows.append({'suite': suite.get('name'), 'tests': len(cases),
                 'skipped': sum(c.find('skipped') is not None for c in cases),
                 'failed': sum(c.find('failure') is not None or c.find('error') is not None for c in cases),
                 'seconds': float(suite.get('time', 0))})
totals = {key: sum(row[key] for row in rows) for key in ('tests', 'skipped', 'failed', 'seconds')}
missing = [name for name in args.require if not any(row['suite'].endswith('.' + name)
           and row['tests'] > row['skipped'] for row in rows)]
result = {'totals': totals, 'requiredSuitesNotExecuted': missing, 'suites': rows}
if args.json:
    args.json.parent.mkdir(parents=True, exist_ok=True)
    args.json.write_text(json.dumps(result, ensure_ascii=False, indent=2) + '\n')
print('| Suite | Cases | Skipped | Failed | Seconds |\n|---|---:|---:|---:|---:|')
for row in rows:
    print(f"| {row['suite']} | {row['tests']} | {row['skipped']} | {row['failed']} | {row['seconds']:.3f} |")
print(f"\nExecuted: {totals['tests'] - totals['skipped']}; skipped: {totals['skipped']}; failed: {totals['failed']}.")
if missing:
    print('\nRequired suites did not execute: ' + ', '.join(missing))
sys.exit(bool(missing or totals['failed'] or not rows))
