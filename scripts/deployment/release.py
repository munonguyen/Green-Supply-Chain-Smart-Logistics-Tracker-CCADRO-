#!/usr/bin/env python3
"""Build/start an immutable single-host pilot release using private generated configuration."""
import argparse
import datetime as dt
import getpass
import hashlib
import json
import os
from pathlib import Path
import subprocess
from config import ROOT, environment, compose
from kafka_topics import provision_topics


def image_ids(env):
    model=json.loads(compose(env,'--profile','ops','config','--format','json',capture_output=True,text=True).stdout)
    names={s['image'] for s in model['services'].values()}
    return {name:subprocess.check_output(['docker','image','inspect',name,'--format','{{.Id}}'],text=True).strip() for name in sorted(names)}


def validate_scan(report, manifest):
    if report.get('passed') is not True or report.get('release') != manifest['release']:
        raise ValueError('An accepted image scan for this release is required')
    rows = report.get('images', [])
    identifiers = {row['image']: row['imageId'] for row in rows}
    if len(rows) != len(identifiers) or identifiers != manifest['images']:
        raise ValueError('Image scan does not match every exact release image ID')
    if any(row.get('severity', {}).get(level, 0) for row in rows for level in ['HIGH', 'CRITICAL']):
        raise ValueError('High/Critical image findings block startup')
    updated = dt.datetime.fromisoformat(report['vulnerabilityDatabase']['UpdatedAt'].replace('Z', '+00:00'))
    age = dt.datetime.now(dt.timezone.utc) - updated
    if age < -dt.timedelta(minutes=10) or age > dt.timedelta(hours=48):
        raise ValueError('Refresh the vulnerability database and scan before startup (maximum age 48 hours)')


def main():
    p=argparse.ArgumentParser(description=__doc__)
    p.add_argument('--config',type=Path,required=True)
    p.add_argument('--images',type=Path,required=True)
    p.add_argument('--manifest',type=Path,required=True)
    p.add_argument('action',choices=['build','start','status','bootstrap','reload-tls'])
    p.add_argument('--admin-email')
    p.add_argument('--scan-report',type=Path)
    a=p.parse_args()
    env=environment(a.config,a.images)
    if a.action=='status':
        compose(env,'ps','--all');return
    subprocess.run(['python3',str(ROOT/'scripts/deployment/preflight.py'),'--config',str(a.config),'--images',str(a.images)],check=True)
    if a.action=='build':
        head=subprocess.check_output(['git','rev-parse','HEAD'],cwd=ROOT,text=True).strip()
        if head!=env['RELEASE_TAG'] or subprocess.check_output(['git','status','--porcelain','--untracked-files=all','--','backend','frontend','infra/domain','scripts/deployment'],cwd=ROOT,text=True).strip():
            raise ValueError('Build the reviewed clean commit specified by RELEASE_TAG')
        if a.manifest.exists():raise ValueError('Manifest already exists; preserve the previous release for rollback')
        compose(env,'--profile','ops','pull','--ignore-buildable')
        compose(env,'--profile','ops','build')
        manifest={'release':head,'images':image_ids(env),'jarSha256':{str(p.relative_to(ROOT)):hashlib.file_digest(p.open('rb'),'sha256').hexdigest() for p in (ROOT/'backend').glob('*/target/*-SNAPSHOT.jar')}}
        a.manifest.parent.mkdir(parents=True,exist_ok=True)
        with a.manifest.open('x') as f:json.dump(manifest,f,indent=2);f.write('\n')
        print('Release image IDs and artifact hashes recorded. Scan these images and retain CI acceptance before starting.')
        return
    manifest=json.loads(a.manifest.read_text())
    if manifest['release']!=env['RELEASE_TAG'] or manifest['images']!=image_ids(env):
        raise ValueError('Release manifest does not match the exact local image IDs')
    if a.action=='reload-tls':
        compose(env,'exec','-T','ingress','nginx','-t')
        compose(env,'exec','-T','ingress','nginx','-s','reload')
        return
    if a.action=='start':
        if not a.scan_report:raise ValueError('--scan-report is required before public startup')
        validate_scan(json.loads(a.scan_report.read_text()),manifest)
        compose(env,'up','-d','--wait','--wait-timeout','300','mysql','redis','kafka','eureka-server')
        provision_topics(env)
        # Flyway validates checksums and owns its schema lock; never clean/baseline a live DB.
        compose(env,'run','--rm','--no-deps','migrate',timeout=150)
        names=['identity','asset','shipment','routing','tracking','carbon','incident','notification','payment','hub-shipper','chat']
        compose(env,'up','-d','--no-deps','--no-build','--pull','never','--wait','--wait-timeout','240',*[n+'-service' for n in names])
        compose(env,'up','-d','--no-deps','--no-build','--pull','never','--wait','--wait-timeout','120','api-gateway','web')
        compose(env,'up','-d','--no-deps','--no-build','--pull','never','--wait','--wait-timeout','60','ingress')
    else:
        if not a.admin_email:raise ValueError('--admin-email is required for an empty-install bootstrap')
        env['BOOTSTRAP_ADMIN_PASSWORD']=getpass.getpass('First Admin password (12+ characters): ')
        if len(env['BOOTSTRAP_ADMIN_PASSWORD'])<12:raise ValueError('Use at least 12 characters')
        compose(env,'--profile','ops','run','--rm','-T','--no-deps','--env','BOOTSTRAP_ADMIN_PASSWORD','bootstrap-admin','--email',a.admin_email)


if __name__=='__main__':
    try:main()
    except ValueError as exc:raise SystemExit(str(exc))
    except Exception:raise SystemExit('Release operation failed. Inspect private service state; no volumes were deleted.')
