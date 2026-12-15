#!/usr/bin/env python3
"""Run the actual single-host images in a disposable GitHub runner; never on a real host.
TLS uses a local CA trusted explicitly by the client. No DNS or public ACME changes.
"""
import argparse
import http.client
import json
import os
from pathlib import Path
import secrets
import socket
import ssl
import subprocess
import sys
import tempfile
import time
from config import ROOT, environment, compose
from preflight import validate_model


def main():
    p=argparse.ArgumentParser(description=__doc__)
    p.add_argument('--config',type=Path,required=True)
    p.add_argument('--images',type=Path,required=True)
    p.add_argument('--output',type=Path,required=True)
    a=p.parse_args()
    if os.getenv('GITHUB_ACTIONS')!='true':
        raise ValueError('This destructive fixture lifecycle is restricted to a disposable GitHub Actions runner')
    env=environment(a.config,a.images)
    host=env['PUBLIC_HOST']
    if not host.endswith('.example.invalid'):
        raise ValueError('CI requires a reserved synthetic hostname')
    model=json.loads(compose(env,'--profile','ops','config','--format','json',capture_output=True,text=True).stdout)
    validate_model(model,'https://'+host)
    checks=[]
    def check(label,ok):
        checks.append({'check':label,'passed':bool(ok)})
        print(('PASS ' if ok else 'FAIL ')+label,flush=True)
        if not ok:raise AssertionError(label)
    with tempfile.TemporaryDirectory(prefix='verdant-domain-ci-') as temp:
        stage=Path(temp)
        caddy=stage/'Caddyfile'
        caddy.write_text((ROOT/'infra/domain/Caddyfile').read_text().replace('{$PUBLIC_HOST} {','{$PUBLIC_HOST} {\n\ttls internal'))
        model['name']='verdant-domain-ci'
        for port in model['services']['ingress']['ports']:port['host_ip']='127.0.0.1'
        for volume in model['services']['ingress']['volumes']:
            if volume['target']=='/etc/caddy/Caddyfile':volume['source']=str(caddy)
        file=stage/'compose.json';file.write_text(json.dumps(model));file.chmod(0o600)
        command=['docker','compose','--env-file','/dev/null','-f',str(file),'-p','verdant-domain-ci']
        def run(*args,**kwargs):return subprocess.run(command+list(args),env=env,check=True,**kwargs)
        def mysql(sql,success=True):
            result=run('exec','-T','mysql','sh','-c','MYSQL_PWD="$APP_DB_PASSWORD" exec mysql -uverdant_app -Nse "$1" "$MYSQL_DATABASE"','app-sql',sql,capture_output=True,text=True) if success else subprocess.run(command+['exec','-T','mysql','sh','-c','MYSQL_PWD="$APP_DB_PASSWORD" exec mysql -uverdant_app -Nse "$1" "$MYSQL_DATABASE"','app-sql',sql],env=env,capture_output=True,text=True)
            return result
        passed=False
        try:
            run('--profile','ops','build')
            run('up','-d','--wait','--wait-timeout','420')
            check('All 13 Java processes, web, ingress and infrastructure become healthy',True)
            check('Fresh migrated database has no seeded users',mysql('SELECT count(*) FROM users').stdout.strip()=='0')
            check('Runtime DB account cannot create a table',mysql('CREATE TABLE runtime_must_not_create(id INT)',False).returncode!=0)
            env['BOOTSTRAP_ADMIN_PASSWORD']=secrets.token_hex(24)
            run('--profile','ops','run','--rm','-T','--env','BOOTSTRAP_ADMIN_PASSWORD','bootstrap-admin','--email','admin@example.invalid',capture_output=True)
            check('Explicit empty-install bootstrap creates exactly one Admin',mysql('SELECT count(*) FROM users').stdout.strip()=='1')
            ca=run('exec','-T','ingress','cat','/data/caddy/pki/authorities/local/root.crt',capture_output=True).stdout
            cert=stage/'root.crt';cert.write_bytes(ca)
            tls=ssl.create_default_context(cafile=str(cert));tls.minimum_version=ssl.TLSVersion.TLSv1_2
            def connect():
                conn=http.client.HTTPSConnection(host,443,timeout=30,context=tls)
                conn._create_connection=lambda address,timeout,*args: socket.create_connection(('127.0.0.1',443),timeout)
                return conn
            def request(path,method='GET',body=None,token=None,cookie=None,origin=None):
                conn=connect()
                headers={'Origin':origin or 'https://'+host,'Content-Type':'application/json'}
                if token:headers['Authorization']='Bearer '+token
                if cookie:headers['Cookie']=cookie
                try:
                    conn.request(method,path,json.dumps(body) if body is not None else None,headers)
                    response=conn.getresponse();data=response.read()
                    try:value=json.loads(data)
                    except ValueError:value=None
                    return response.status,response.headers,value,data
                finally:conn.close()
            status,h,_,body=request('/review')
            check('Built SPA deep link and SAN certificate verify with explicit CA',status==200 and b'<html' in body)
            status,_,_,_=request('/actuator/health');check('Technical route is hidden',status==404)
            status,h,data,_=request('/api/v1/auth/token','POST',{'username':'admin','password':env['BOOTSTRAP_ADMIN_PASSWORD']})
            check('Production login succeeds and hides the refresh field',status==200 and 'refreshToken' not in data['result'])
            access=data['result']['token'];raw=h.get('Set-Cookie','');cookie=raw.split(';',1)[0]
            check('Refresh cookie is Secure HttpOnly SameSite Lax','; Secure' in raw and 'HttpOnly' in raw and 'SameSite=Lax' in raw)
            status,_,_,_=request('/api/v1/auth/refresh','POST',{'refreshToken':cookie.partition('=')[2]})
            check('JSON-only refresh is rejected',status==401)
            status,_,_,_=request('/api/v1/auth/refresh','POST',{},cookie=cookie,origin='https://foreign.invalid')
            check('Foreign Origin refresh is rejected',status==403)
            status,h,data,_=request('/api/v1/auth/refresh','POST',{},token=access,cookie=cookie)
            check('Cookie refresh rotates behind the actual Caddy image',status==200 and h.get('Set-Cookie','').split(';',1)[0]!=cookie and 'refreshToken' not in data['result'])
            access=data['result']['token'];cookie=h.get('Set-Cookie','').split(';',1)[0]
            for role in ['OPERATOR','REVIEWER','DRIVER','CUSTOMER']:
                username='ci_'+role.lower();password=secrets.token_hex(16)
                status,_,_,_=request('/api/v1/users','POST',{'username':username,'password':password,'email':username+'@example.invalid','firstName':'CI','lastName':role,'roles':[role]},token=access)
                check('Admin can provision '+role,status==200)
                status,_,value,_=request('/api/v1/auth/token','POST',{'username':username,'password':password})
                check(role+' logs in using the actual Identity image',status==200)
                role_token=value['result']['token']
                status,_,value,_=request('/api/v1/users/me',token=role_token)
                check(role+' can read its own profile',status==200 and value['result']['username']==username)
                status,_,value,_=request('/api/v1/users/page',token=role_token)
                if role=='OPERATOR':
                    rows=value['result']['content'] if isinstance(value['result'],dict) else value['result']
                    check('Operator directory omits personal and security metadata',status==200 and all('nationalId' not in r and 'failedLoginAttempts' not in r for r in rows))
                else:check(role+' cannot read the system account directory',status==403)
            for path in ['/api/v1/assets/vehicles/page','/api/v1/shipments/page','/api/v1/tracking/trips/page','/api/v1/carbon/summary']:
                status,_,_,_=request(path,token=access)
                check('Real service route '+path,status==200)
            status,_,_,_=request('/api/v1/auth/logout','POST',{},token=access,cookie=cookie)
            check('Cookie logout succeeds',status==200)
            status,_,_,_=request('/api/v1/users/me',token=access)
            check('Logged-out access is revoked',status==401)
            # Assert actual Docker host bindings, not only the intended Compose model.
            for line in run('ps','--all','--format','json',capture_output=True,text=True).stdout.splitlines():
                row=json.loads(line)
                if row['Service']!='ingress':
                    check('No host port on '+row['Service'],all(not port.get('PublishedPort') for port in row.get('Publishers') or []))
            passed=True
        finally:
            a.output.parent.mkdir(parents=True,exist_ok=True)
            a.output.write_text(json.dumps({'passed':passed,'checks':checks,'scope':'Actual single-host images on disposable CI; local CA, synthetic users. Not public DNS/ACME, offsite recovery or capacity acceptance.'},indent=2)+'\n')
            # This project exists only in this guarded disposable runner; no production volumes are selected.
            subprocess.run(command+['down','--volumes','--remove-orphans'],env=env,stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL)


if __name__=='__main__':
    try:main()
    except Exception:
        raise SystemExit('CI deployment acceptance failed; review check labels and private runner logs. Credentials were not printed.')
