#!/usr/bin/env python3
"""Run the actual single-host images in a disposable GitHub runner; never on a real host.
TLS uses a local CA trusted explicitly by the client. No DNS or public ACME changes.
"""
import argparse
import base64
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
from kafka_topics import provision_topics
from preflight import validate_model


def ci_tls_fixture(stage, host):
    tls_dir=stage/'tls';tls_dir.mkdir();acme_dir=stage/'acme';acme_dir.mkdir()
    ca=stage/'ca.crt';ca_key=stage/'ca.key';leaf_key=tls_dir/'privkey.pem';csr=stage/'leaf.csr';leaf=stage/'leaf.crt';ext=stage/'leaf.ext';ca_config=stage/'ca.cnf'
    ca_config.write_text('[req]\ndistinguished_name=dn\nx509_extensions=ca_ext\nprompt=no\n[dn]\nCN=Verdant CI CA\n[ca_ext]\nbasicConstraints=critical,CA:TRUE,pathlen:0\nkeyUsage=critical,keyCertSign,cRLSign\nsubjectKeyIdentifier=hash\nauthorityKeyIdentifier=keyid:always\n')
    ext.write_text('subjectAltName=DNS:'+host+'\nbasicConstraints=critical,CA:FALSE\nkeyUsage=critical,digitalSignature,keyEncipherment\nextendedKeyUsage=serverAuth\nsubjectKeyIdentifier=hash\nauthorityKeyIdentifier=keyid,issuer\n')
    def openssl(*args):subprocess.run(['openssl',*map(str,args)],check=True,capture_output=True)
    openssl('req','-x509','-newkey','rsa:2048','-nodes','-days','1','-config',ca_config,'-keyout',ca_key,'-out',ca)
    openssl('req','-new','-newkey','rsa:2048','-nodes','-subj','/CN='+host,'-keyout',leaf_key,'-out',csr)
    openssl('x509','-req','-in',csr,'-CA',ca,'-CAkey',ca_key,'-CAcreateserial','-days','1','-extfile',ext,'-out',leaf)
    openssl('verify','-x509_strict','-CAfile',ca,'-verify_hostname',host,leaf)
    (tls_dir/'fullchain.pem').write_bytes(leaf.read_bytes()+ca.read_bytes());leaf_key.chmod(0o600)
    return tls_dir, acme_dir, ca


def https_connection(host, tls, port=443):
    conn=http.client.HTTPSConnection(host,port,timeout=30,context=tls)
    conn._create_connection=lambda address,timeout,*args,**kwargs: socket.create_connection(('127.0.0.1',port),timeout,*args,**kwargs)
    return conn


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
        tls_dir,acme_dir,ca=ci_tls_fixture(stage,host)
        model['name']='verdant-domain-ci'
        for port in model['services']['ingress']['ports']:port['host_ip']='127.0.0.1'
        for volume in model['services']['ingress']['volumes']:
            if volume['target']=='/run/tls':volume['source']=str(tls_dir)
            if volume['target']=='/var/lib/acme':volume['source']=str(acme_dir)
        file=stage/'compose.json';file.write_text(json.dumps(model));file.chmod(0o600)
        command=['docker','compose','--env-file','/dev/null','-f',str(file),'-p','verdant-domain-ci']
        def run(*args,**kwargs):return subprocess.run(command+list(args),env=env,check=True,**kwargs)
        def mysql(sql,success=True):
            result=run('exec','-T','mysql','sh','-c','MYSQL_PWD="$APP_DB_PASSWORD" exec mysql -uverdant_app -Nse "$1" "$MYSQL_DATABASE"','app-sql',sql,capture_output=True,text=True) if success else subprocess.run(command+['exec','-T','mysql','sh','-c','MYSQL_PWD="$APP_DB_PASSWORD" exec mysql -uverdant_app -Nse "$1" "$MYSQL_DATABASE"','app-sql',sql],env=env,capture_output=True,text=True)
            return result
        passed=False
        try:
            run('--profile','ops','build')
            run('up','-d','--wait','--wait-timeout','240','mysql','redis','kafka','eureka-server')
            topics = provision_topics(env, run)
            check('All business and dead-letter topics exist with the reviewed partition layout', len(topics) == 10)
            for compression in ['lz4','snappy']:
                topic='verdant-ci-'+compression
                run('exec','-T','kafka','/opt/kafka/bin/kafka-topics.sh','--bootstrap-server','localhost:9092','--create','--topic',topic,'--partitions','1','--replication-factor','1',timeout=30,capture_output=True)
                run('exec','-T','kafka','/opt/kafka/bin/kafka-console-producer.sh','--bootstrap-server','localhost:9092','--topic',topic,'--producer-property','compression.type='+compression,input='verified-ci-message\n',text=True,timeout=30,capture_output=True)
                received=run('exec','-T','kafka','/opt/kafka/bin/kafka-console-consumer.sh','--bootstrap-server','localhost:9092','--topic',topic,'--from-beginning','--max-messages','1','--timeout-ms','20000',text=True,timeout=30,capture_output=True)
                check('Pinned Kafka broker produces and consumes a real '+compression+' message',received.stdout.strip()=='verified-ci-message')
            run('run','--rm','--no-deps','migrate',timeout=150)
            business=[name for name in model['services'] if name.endswith('-service')]
            run('up','-d','--no-deps','--wait','--wait-timeout','240',*business)
            run('up','-d','--no-deps','--wait','--wait-timeout','120','api-gateway','web')
            run('up','-d','--no-deps','--wait','--wait-timeout','60','ingress')
            check('All 13 Java processes, web, ingress and infrastructure become healthy',True)
            check('Fresh migrated database has no seeded users',mysql('SELECT count(*) FROM users').stdout.strip()=='0')
            check('Runtime DB account cannot create a table',mysql('CREATE TABLE runtime_must_not_create(id INT)',False).returncode!=0)
            env['BOOTSTRAP_ADMIN_PASSWORD']=secrets.token_hex(24)
            run('--profile','ops','run','--rm','-T','--env','BOOTSTRAP_ADMIN_PASSWORD','bootstrap-admin','--email','admin@example.invalid',capture_output=True)
            check('Explicit empty-install bootstrap creates exactly one Admin',mysql('SELECT count(*) FROM users').stdout.strip()=='1')
            tls=ssl.create_default_context(cafile=str(ca));tls.minimum_version=ssl.TLSVersion.TLSv1_2
            def connect():return https_connection(host,tls)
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
            check('Cookie refresh rotates behind the actual Nginx ingress image',status==200 and h.get('Set-Cookie','').split(';',1)[0]!=cookie and 'refreshToken' not in data['result'])
            access=data['result']['token'];cookie=h.get('Set-Cookie','').split(';',1)[0]
            role_tokens = {}
            for role in ['OPERATOR','REVIEWER','DRIVER','CUSTOMER']:
                username='ci_'+role.lower();password=secrets.token_hex(16)
                status,_,_,_=request('/api/v1/users','POST',{'username':username,'password':password,'email':username+'@example.invalid','firstName':'CI','lastName':role,'roles':[role]},token=access)
                check('Admin can provision '+role,status==200)
                status,_,value,_=request('/api/v1/auth/token','POST',{'username':username,'password':password})
                check(role+' logs in using the actual Identity image',status==200)
                role_token=value['result']['token'];role_tokens[role]=role_token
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
            # A real business event must traverse the actual publisher, broker and inbox consumer.
            # Synthetic recipients and sandbox mode prohibit real email delivery.
            customer_token=role_tokens['CUSTOMER']
            evidence=base64.b64encode(b'%PDF-1.4\nSynthetic CI registration evidence\n%%EOF').decode()
            status,_,value,_=request('/api/v1/companies/onboarding/me','POST',{
                'companyName':'Synthetic domain acceptance','taxCode':'9999900022',
                'businessLicenseNumber':'CI-ONLY','companyEmail':'legal@example.invalid',
                'companyPhone':'0900000000','address':'Synthetic address',
                'representativeName':'Synthetic Representative','representativeTitle':'Director',
                'registrationPdfBase64':evidence,'authorityPdfBase64':evidence},token=customer_token)
            check('Customer submits synthetic company evidence',status==200)
            application=value['result']['id']
            status,_,_,_=request('/api/v1/companies/onboarding/'+application+'/review','POST',{
                'approve':True,'registryChecked':True,'authorityChecked':True,'contactVerified':True,
                'evidenceReference':'Synthetic CI registry check'},token=access)
            check('Admin verifies synthetic business identity',status==200)
            status,_,value,_=request('/api/v1/users/me',token=customer_token)
            check('Customer profile has the approved business association',status==200 and bool(value['result']['customerId']))
            customer=value['result']['customerId']
            status,_,value,_=request('/api/v1/contracts','POST',{
                'contractType':'MASTER_MSA','customerId':customer,'customerName':'Synthetic domain acceptance',
                'creditLimitVnd':1000000,'autoSign':False},token=customer_token)
            check('Customer creates a real draft cooperation contract',status==201)
            number=value['result']['contractNumber']
            status,_,value,_=request('/api/v1/contracts/'+number+'/verification/invite','POST',token=access)
            check('Admin issues the contract and commits its email outbox',status==200)
            # Generated number is checked before constructing this CI-only SQL assertion.
            if not __import__('re').fullmatch(r'[A-Za-z0-9_-]+',number):raise ValueError('Unexpected contract number')
            deadline=time.monotonic()+75
            delivered=False
            while time.monotonic()<deadline:
                outcome=mysql("SELECT count(*) FROM contract_mail_outbox o JOIN contract_mail_inbox i ON i.id=o.id WHERE o.contract_number='"+number+"' AND o.status='PUBLISHED' AND i.status='PENDING'").stdout.strip()
                if outcome=='1':delivered=True;break
                time.sleep(1)
            check('Contract outbox publishes to Kafka and reaches the idempotent inbox',delivered)
            check('Sandbox never invents provider confirmation',mysql("SELECT count(*) FROM contract_mail_inbox WHERE status='SENT'").stdout.strip()=='0')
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
            if not passed:
                state=subprocess.run(command+['ps','--all','--format','json'],env=env,capture_output=True,text=True)
                for line in state.stdout.splitlines():
                    row=json.loads(line)
                    print({k:row.get(k) for k in ['Service','State','Health','ExitCode']},flush=True)
                diagnostics=subprocess.run(command+['logs','--no-color','--tail','20'],env=env,capture_output=True,text=True).stdout
                for secret in [v for k,v in env.items() if any(part in k for part in ['PASSWORD','TOKEN','SIGNER_KEY']) and len(v)>8]:
                    diagnostics=diagnostics.replace(secret,'[REDACTED]')
                print(diagnostics,flush=True)
            a.output.parent.mkdir(parents=True,exist_ok=True)
            a.output.write_text(json.dumps({'passed':passed,'checks':checks,'scope':'Actual single-host images on disposable CI; local CA, synthetic users. Not public DNS/ACME, offsite recovery or capacity acceptance.'},indent=2)+'\n')
            # This project exists only in this guarded disposable runner; no production volumes are selected.
            subprocess.run(command+['down','--volumes','--remove-orphans'],env=env,stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL)


if __name__=='__main__':
    try:main()
    except Exception as exc:
        if isinstance(exc,ssl.SSLCertVerificationError):print('TLS verification: '+exc.verify_message,flush=True)
        raise SystemExit('CI deployment acceptance failed ('+type(exc).__name__+'); review check labels and private runner logs. Credentials were not printed.')
