#!/usr/bin/env python3
"""Run one built service in a terminal. Uses only that service's DB credential from .env."""
from pathlib import Path
import os
import sys
root=Path(__file__).resolve().parents[1]
services={'identity':('identity-gateway',8088),'logistics':('logistics-service',8091),'carbon':('carbon-service',8092)}
if len(sys.argv)!=2 or sys.argv[1] not in services:raise SystemExit('Usage: python3 scripts/run-service.py identity|logistics|carbon')
name=sys.argv[1];module,port=services[name]
settings={}
for line in (root/'.env').read_text().splitlines():
    if line.strip() and not line.lstrip().startswith('#'):
        key,value=line.split('=',1);settings[key.strip()]=value.strip().strip('\"\'')
jar=root/f'backend/{module}/target/{module}-1.0.0-SNAPSHOT.jar'
if not jar.exists():raise SystemExit('Build first: mvn -B -f backend/pom.xml package')
env={**os.environ,'SERVER_PORT':str(port),'DB_URL':f"jdbc:mysql://127.0.0.1:{settings.get('MYSQL_PORT','3307')}/verdant_{name}?connectionTimeZone=UTC&forceConnectionTimeZoneToSession=true&treatMysqlDatetimeAsTimestamp=true",'DB_USER':'verdant_'+name,'DB_PASSWORD':settings[name.upper()+'_DB_PASSWORD'],'INTERNAL_JWT_SECRET':settings['INTERNAL_JWT_SECRET'],'APP_DEMO_ENABLED':settings.get('APP_DEMO_ENABLED','false'),'IDENTITY_URL':'http://127.0.0.1:8088','LOGISTICS_URL':'http://127.0.0.1:8091','CARBON_URL':'http://127.0.0.1:8092'}
if name=='identity':env['APP_INITIAL_PASSWORD']=settings['APP_INITIAL_PASSWORD']
java=str(Path(os.environ['JAVA_HOME'])/'bin/java') if os.environ.get('JAVA_HOME') else 'java'
os.execvpe(java,[java,'-jar',str(jar)],env)
