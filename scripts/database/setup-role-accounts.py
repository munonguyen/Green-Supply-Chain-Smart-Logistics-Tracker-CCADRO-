#!/usr/bin/env python3
"""Explicit local test account reset. Keeps existing business bindings; never runs at startup."""
import os,uuid,bcrypt,pymysql
if os.getenv('CCADRO_ENABLE_TEST_ACCOUNTS')!='true' or os.getenv('CCADRO_ENV') not in('development','test'):
 raise SystemExit('Local test opt-in required: CCADRO_ENABLE_TEST_ACCOUNTS=true and CCADRO_ENV=development/test')
roles=['ADMIN','OPERATOR','DISPATCHER','DRIVER','SAFETY_MANAGER','ESG_AUDITOR','CUSTOMER','SHIPPER','HUB_MANAGER','HUB_SHIPPER','HUB_AUDITOR']
c=pymysql.connect(host=os.getenv('MYSQL_HOST','localhost'),port=int(os.getenv('MYSQL_PORT','3306')),user=os.getenv('MYSQL_USER','ccadro'),password=os.environ['MYSQL_PASSWORD'],database=os.getenv('MYSQL_DATABASE','ccadro'),cursorclass=pymysql.cursors.DictCursor)
password=bcrypt.hashpw(b'123',bcrypt.gensalt(rounds=10)).decode()
try:
 with c.cursor()as q:
  q.execute('SELECT name FROM roles');known={r['name']for r in q.fetchall()}
  if not set(roles)<=known:raise SystemExit('Apply authorization reference migrations first')
  q.execute("INSERT INTO hub_functional_roles(role_code,role_title,description) VALUES('SHIPPER','Shipper','Local test role') ON DUPLICATE KEY UPDATE role_code=role_code")
  for role in roles:
   username=role.lower();q.execute("SELECT u.* FROM users u JOIN user_roles r ON r.user_id=u.id WHERE r.role_name=%s AND NOT u.is_deleted ORDER BY (u.username=%s) DESC,(u.assigned_hub_code IS NOT NULL) DESC,(u.customer_id IS NOT NULL) DESC,u.username LIMIT 1",(role,username));template=q.fetchone()or{}
   fields=['assigned_hub_code','assigned_shipper_code','company_id','customer_id','company_name']
   q.execute("INSERT INTO users(id,username,password,email,first_name,last_name,status,"+','.join(fields)+") VALUES(%s,%s,%s,%s,%s,'Local test','ACTIVE',"+','.join('%s'for _ in fields)+") ON DUPLICATE KEY UPDATE password=VALUES(password),status='ACTIVE',failed_login_attempts=0,locked_until=NULL,is_deleted=false,deleted_at=NULL,deleted_by=NULL,must_change_password=false,password_changed_at=NOW(),updated_at=NOW(),"+','.join(x+'=VALUES('+x+')'for x in fields),(str(uuid.uuid4()),username,password,username+'@role-test.ccadro.invalid',role,*[template.get(x)for x in fields]))
   q.execute('SELECT id FROM users WHERE username=%s',(username,));user=q.fetchone()['id'];q.execute('DELETE FROM user_roles WHERE user_id=%s',(user,));q.execute('INSERT INTO user_roles VALUES(%s,%s)',(user,role))
   q.execute("UPDATE hub_accounts SET password_hash=%s,functional_role=%s,status='ACTIVE',failed_login_attempts=0,locked_until=NULL,updated_at=NOW() WHERE user_id=%s",(password,role,user))
   q.execute("UPDATE user_sessions SET revoked=true,revoked_at=NOW(),revoke_reason='LOCAL_TEST_ACCOUNT_RESET' WHERE username=%s AND NOT revoked",(username,))
 c.commit();print('Reset only the explicitly selected local test profiles; business bindings preserved.')
finally:c.close()
