#!/usr/bin/env python3
"""Run three owned JVMs on isolated, disposable MySQL schemas. Never targets an existing app DB."""
from pathlib import Path
import os
import re
import secrets
import shutil
import socket
import subprocess
import tempfile
import time
import urllib.request
import uuid
import pymysql
from http_client import ApiClient

root=Path(__file__).resolve().parents[1]
host=os.environ.get('MVP_TEST_MYSQL_HOST','127.0.0.1')
assert host in ('127.0.0.1','localhost')
port=int(os.environ.get('MVP_TEST_MYSQL_PORT','3306'))
admin=pymysql.connect(host=host,port=port,user=os.environ.get('MVP_TEST_MYSQL_USER','root'),password=os.environ['MVP_TEST_MYSQL_PASSWORD'],autocommit=True)
run=uuid.uuid4().hex[:8]
password=secrets.token_urlsafe(24);key=secrets.token_urlsafe(32)
names=['identity','logistics','carbon']
modules={'identity':'identity-gateway','logistics':'logistics-service','carbon':'carbon-service'}
# Reserve free ports per run so overlapping local checks cannot hit each other's apps.
reserved_ports={22,8000,8001,8080,8081,8082,8083,8085,9222,31460,50002}
reservations={}
for name in names:
    while True:
        listener=socket.socket();listener.bind(('127.0.0.1',0))
        if listener.getsockname()[1] not in reserved_ports:
            reservations[name]=listener;break
        listener.close()
ports={name:listener.getsockname()[1] for name,listener in reservations.items()}
urls={name:f'http://127.0.0.1:{ports[name]}' for name in names}
credentials={};processes={};logs={};environments={}
java=str(Path(os.environ['JAVA_HOME'])/'bin/java') if os.environ.get('JAVA_HOME') else 'java'
logdir=Path(os.environ.get('MVP_TEST_LOG_DIR','/tmp/verdant-mvp-tests'))/run;logdir.mkdir(parents=True,exist_ok=True)
def wait_health(name):
    for _ in range(90):
        if processes[name].poll() is not None:raise RuntimeError(f'{name} exited; read {logdir/name}.log')
        try:
            with urllib.request.urlopen(f'http://127.0.0.1:{ports[name]}/actuator/health',timeout=2) as response:
                if response.status==200:return
        except OSError:pass
        time.sleep(1)
    raise RuntimeError(f'{name} health timeout')
def start(name,jars):
    reservations[name].close()
    logs[name]=open(logdir/(name+'.log'),'a')
    processes[name]=subprocess.Popen([java,'-Xmx256m','-jar',str(jars/name)],env=environments[name],stdout=logs[name],stderr=logs[name])
try:
    with admin.cursor() as cursor:
        for name in names:
            db=f'verdant_mvp_test_{run}_{name}';user=f'vmvp_{run}_{name}';secret=secrets.token_urlsafe(24)
            assert re.fullmatch(r'verdant_mvp_test_[a-z0-9_]+',db)
            cursor.execute(f'CREATE DATABASE `{db}` CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci')
            cursor.execute('CREATE USER %s@\'%%\' IDENTIFIED BY %s',(user,secret))
            cursor.execute(f'GRANT ALL ON `{db}`.* TO %s@\'%%\'',(user,))
            credentials[name]=(db,user,secret)
    with tempfile.TemporaryDirectory(prefix='verdant-microservices-') as directory:
        jars=Path(directory)
        for name,module in modules.items():
            shutil.copy2(root/f'backend/{module}/target/{module}-1.0.0-SNAPSHOT.jar',jars/name)
            db,user,secret=credentials[name]
            environments[name]={**os.environ,'DB_URL':f'jdbc:mysql://{host}:{port}/{db}?connectionTimeZone=UTC&forceConnectionTimeZoneToSession=true&treatMysqlDatetimeAsTimestamp=true','DB_USER':user,'DB_PASSWORD':secret,'INTERNAL_JWT_SECRET':key,'APP_INITIAL_PASSWORD':password,'APP_DEMO_ENABLED':'true','SERVER_PORT':str(ports[name]),'IDENTITY_URL':urls['identity'],'LOGISTICS_URL':urls['logistics'],'CARBON_URL':urls['carbon']}
            start(name,jars)
        for name in names:wait_health(name)
        # Each application's DB account must be denied access to another service's schema.
        db,user,secret=credentials['logistics']
        own=pymysql.connect(host=host,port=port,user=user,password=secret,database=db)
        try:
            with own.cursor() as cursor:
                try:cursor.execute(f"SELECT COUNT(*) FROM `{credentials['identity'][0]}`.app_account")
                except pymysql.err.OperationalError as error:assert error.args[0] in (1044,1142)
                except pymysql.err.ProgrammingError as error:assert error.args[0] in (1044,1142)
                else:raise AssertionError('Logistics unexpectedly accessed Identity data')
        finally:own.close()
        print('Private database permissions: PASS',flush=True)
        env={**os.environ,'MVP_TEST_URL':urls['identity'],'MVP_TEST_PASSWORD':password,'MVP_LOGISTICS_TEST_URL':urls['logistics'],'MVP_CARBON_TEST_URL':urls['carbon']}
        subprocess.run([os.environ.get('PYTHON','python3'),str(root/'scripts/integration_tests.py')],env=env,check=True)
        client=ApiClient(urls['identity'],'operator',password)
        before_restart=client.call('/api/reports/co2')
        assert before_restart, 'Persistence check requires approved report rows'
        processes['carbon'].terminate();processes['carbon'].wait(timeout=10);logs['carbon'].close()
        client.call('/api/shipments');client.call('/api/reports/co2',expected=503)
        print('Carbon outage leaves Logistics available and returns 503 for Carbon: PASS',flush=True)
        start('carbon',jars);wait_health('carbon')
        assert client.call('/api/reports/co2')==before_restart, 'Carbon report changed after restart'
        print('Carbon restart retains approved records in its own database: PASS',flush=True)
finally:
    for listener in reservations.values():listener.close()
    for process in processes.values():
        if process.poll() is None:
            process.terminate()
            try:process.wait(timeout=10)
            except subprocess.TimeoutExpired:process.kill();process.wait(timeout=5)
    for log in logs.values():log.close()
    with admin.cursor() as cursor:
        for db,user,_ in credentials.values():
            assert db.startswith('verdant_mvp_test_'+run+'_') and user.startswith('vmvp_'+run+'_')
            cursor.execute(f'DROP DATABASE `{db}`');cursor.execute('DROP USER %s@\'%%\'',(user,))
    admin.close()
