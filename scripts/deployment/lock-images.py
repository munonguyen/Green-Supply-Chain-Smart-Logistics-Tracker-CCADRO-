#!/usr/bin/env python3
"""Resolve official image tags to immutable manifest digests without downloading layers."""
import argparse
import json
import os
import pathlib
import re
import subprocess
from config import IMAGE_TAGS

p = argparse.ArgumentParser(description=__doc__)
p.add_argument('--output', type=pathlib.Path, required=True)
a = p.parse_args()
if a.output.exists():
    raise SystemExit('Image lock already exists; write a new release file instead')
locked = {}
for key, tag in IMAGE_TAGS.items():
    manifest = subprocess.check_output(['docker', 'buildx', 'imagetools', 'inspect', tag,
                                       '--format', '{{json .Manifest}}'], text=True)
    digest = json.loads(manifest).get('digest', '')
    if not re.fullmatch(r'sha256:[0-9a-f]{64}', digest):
        raise SystemExit('No verifiable manifest digest for ' + key)
    locked[key] = tag + '@' + digest
fd = os.open(a.output, os.O_WRONLY | os.O_CREAT | os.O_EXCL, 0o600)
with os.fdopen(fd, 'w') as f:
    f.writelines(f'{key}={value}\n' for key, value in locked.items())
print('Locked official base image manifests. Scan these exact digests before release.')
