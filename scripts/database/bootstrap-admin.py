#!/usr/bin/env python3
"""Provision the first administrator of an EMPTY MySQL install; never modify existing users.
Supply MYSQL_* environment values (or export .env). Password is read without echo.
"""
import argparse, getpass, os, uuid
from pathlib import Path
import bcrypt
import pymysql

p=argparse.ArgumentParser(description=__doc__);p.add_argument('--username',default='admin');p.add_argument('--email',required=True);a=p.parse_args()
password=os.getenv('BOOTSTRAP_ADMIN_PASSWORD') or getpass.getpass('New administrator password (12+ characters): ')
if len(password)<12:raise SystemExit('Password must have at least 12 characters')
if '@' not in a.email or not a.username.strip():raise SystemExit('Valid username and email are required')
pin=os.getenv('MYSQL_SERVER_PUBLIC_KEY_FILE')
c=pymysql.connect(host=os.getenv('MYSQL_HOST','localhost'),port=int(os.getenv('MYSQL_PORT','3306')),user=os.getenv('MYSQL_USER','ccadro'),password=os.environ['MYSQL_PASSWORD'],database=os.getenv('MYSQL_DATABASE','ccadro'),server_public_key=Path(pin).read_bytes() if pin else None)
try:
 with c.cursor()as q:
  q.execute('SELECT COUNT(*) FROM users')
  if q.fetchone()[0]:raise SystemExit('Database already has users; existing accounts were left unchanged')
  q.execute("SELECT name FROM roles WHERE name='ADMIN'")
  if q.fetchone() is None:raise SystemExit('Run MySQL schema migrations first')
  identifier=str(uuid.uuid4())
  q.execute("INSERT INTO users(id,username,password,email,first_name,last_name,status) VALUES(%s,%s,%s,%s,'System','Administrator','ACTIVE')",(identifier,a.username.strip(),bcrypt.hashpw(password.encode(),bcrypt.gensalt(rounds=12)).decode(),a.email))
  q.execute("INSERT INTO user_roles(user_id,role_name) VALUES(%s,'ADMIN')",(identifier,))
 c.commit();print('First administrator created. Password was not logged.')
finally:c.close()
