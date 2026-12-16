#!/usr/bin/env python3
"""Install checksum-pinned Trivy 0.77.0 for Linux amd64 CI, without changing the OS."""
import argparse
import hashlib
from pathlib import Path
import platform
import tarfile
import urllib.request

p=argparse.ArgumentParser(description=__doc__)
p.add_argument('--directory',type=Path,required=True)
a=p.parse_args()
if platform.system()!='Linux' or platform.machine() not in ['x86_64','amd64']:
    raise SystemExit('This CI installer supports Linux amd64 only; use the official package for your host')
a.directory.mkdir(parents=True,exist_ok=True)
archive=a.directory/'trivy.tar.gz'
try:
    urllib.request.urlretrieve('https://github.com/aquasecurity/trivy/releases/download/v0.77.0/trivy_0.77.0_Linux-64bit.tar.gz',archive)
    with archive.open('rb') as f:digest=hashlib.file_digest(f,'sha256').hexdigest()
    if digest!='c9504e6ff8184b91e8e7266c84ad8538f76347f1e5488e07cb083855883cd9a6':
        raise SystemExit('Trivy archive checksum mismatch')
    with tarfile.open(archive) as tar:
        member=tar.getmember('trivy')
        if not member.isfile():raise SystemExit('Invalid scanner archive')
        tar.extract(member,a.directory,filter='data')
    (a.directory/'trivy').chmod(0o755)
    print('Installed checksum-verified Trivy 0.77.0')
finally:archive.unlink(missing_ok=True)
