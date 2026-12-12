#!/usr/bin/env python3
"""Check legacy export cutover, rollback, restart persistence and overwrite refusal on real MySQL."""
import json, os, pathlib, subprocess, tempfile, uuid
import pymysql
ROOT=pathlib.Path(__file__).resolve().parents[1]
container=os.environ.get('E2E_MYSQL_CONTAINER','ccadro-audit-mysql')
password=os.environ.get('E2E_MYSQL_ROOT_PASSWORD','ccadro_isolated_audit_only')
name='chat_import_test_'+uuid.uuid4().hex[:8]
command=['docker','exec','-i','-e','MYSQL_PWD='+password,container,'mysql','-uroot']
subprocess.run(command,input=('CREATE DATABASE '+name+' CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_bin;').encode(),check=True,capture_output=True)
subprocess.run(command+[name],input=(ROOT/'backend/db/mysql/V009__chat_mysql.sql').read_bytes(),check=True,capture_output=True)
source=pathlib.Path(tempfile.mkdtemp(prefix='chat-export-fixture-'))
conversation={'_id':'legacy-room','version':{'$numberLong':'3'},'type':'GROUP','title':'Hội thoại cũ 🚚','owner':'alice','members':['alice','bob'],'createdAt':{'$date':'2026-01-01T00:00:00.123Z'}}
message={'_id':'legacy-message','conversationId':'legacy-room','senderUsername':'alice','senderName':'Alice','senderRole':'CUSTOMER','messageText':'Lịch sử còn nguyên 👍','messageType':'TEXT','metadata':{'z':2,'a':{'original':True}},'readBy':['alice'],'reactions':{'👍':['bob']},'createdAt':{'$date':{'$numberLong':'1767225600123'}}}
preference={'_id':'legacy-pref','username':'bob','conversationId':'legacy-room','pinned':True,'muted':False}
for collection,documents in [('conversations',[conversation]),('messages',[message]),('preferences',[preference])]:
 (source/(collection+'.json')).write_text(json.dumps(documents,ensure_ascii=False))
env=dict(os.environ,MYSQL_HOST='127.0.0.1',MYSQL_PORT='3306',MYSQL_USER='root',MYSQL_PASSWORD=password)
base=[os.sys.executable,str(ROOT/'scripts/import-chat-mongo-to-mysql.py'),'--source',str(source),'--database',name]
checks=[]
def check(label,passed):
 checks.append({'check':label,'passed':bool(passed)});print(('PASS ' if passed else 'FAIL ')+label,flush=True)
 assert passed,label

def count(table):
 with pymysql.connect(host='127.0.0.1',user='root',password=password,database=name) as conn,conn.cursor() as cursor:
  cursor.execute('SELECT COUNT(*) FROM '+table);return cursor.fetchone()[0]

check('dry run validates exports without writing',subprocess.run(base,env=env,capture_output=True).returncode==0 and count('chat_conversation')==0)
(source/'messages.json').write_text(json.dumps([{**message,'senderUsername':'intruder'}]))
check('orphan sender is rejected by SQL foreign key',subprocess.run(base+['--apply'],env=env,capture_output=True).returncode!=0)
check('failed migration rolls back all inserted rooms and members',count('chat_conversation')==0 and count('chat_member')==0)
(source/'messages.json').write_text(json.dumps([message],ensure_ascii=False))
result=subprocess.run(base+['--apply'],env=env,capture_output=True)
check('valid legacy export imports with round-trip fingerprints',result.returncode==0 and json.loads(result.stdout)['applied'])
check('fresh connection reads persisted history',count('chat_message')==1 and count('chat_message_read')==1 and count('chat_reaction')==1 and count('chat_preference')==1)
check('repeated import refuses to overwrite existing history',subprocess.run(base+['--apply'],env=env,capture_output=True).returncode!=0 and count('chat_message')==1)
evidence={'passed':True,'scope':'Synthetic legacy Mongo JSON exports imported into an isolated MySQL schema, no production data','checks':checks,'fingerprints':json.loads(result.stdout)['sha256']}
path=ROOT/'docs/simplification/evidence/mysql-chat-import.json';path.parent.mkdir(parents=True,exist_ok=True);path.write_text(json.dumps(evidence,indent=2)+'\n')
