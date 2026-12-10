#!/usr/bin/env python3
"""Restore an isolated Redis fixture; never touch production or application databases."""
import hashlib,json,pathlib,subprocess,tempfile,time
ROOT=pathlib.Path(__file__).resolve().parents[2]
SOURCE='verdant-gateway-lab-quota-redis-1'
TARGET='verdant-gateway-lab-restore-drill'
image=dict(line.split('=',1) for line in (ROOT/'infra/gateway/images.env').read_text().splitlines() if '=' in line)['REDIS_IMAGE']
def run(*args):return subprocess.check_output(['docker',*args],text=True).strip()
run('exec',SOURCE,'redis-cli','SET','ccadro:drill:revoked:synthetic','1','EX','600')
run('exec',SOURCE,'redis-cli','--rdb','/tmp/restore-drill.rdb')
with tempfile.TemporaryDirectory(prefix='gateway-restore-') as temp:
 dump=pathlib.Path(temp)/'dump.rdb';run('cp',SOURCE+':/tmp/restore-drill.rdb',str(dump))
 digest=hashlib.sha256(dump.read_bytes()).hexdigest()
 run('create','--name',TARGET,'--network','none',image,'redis-server','--save','','--appendonly','no')
 try:
  run('cp',str(dump),TARGET+':/data/dump.rdb')
  start=time.monotonic();run('start',TARGET)
  while time.monotonic()-start<20:
   try:
    value=run('exec',TARGET,'redis-cli','GET','ccadro:drill:revoked:synthetic')
    if value=='1':break
   except subprocess.CalledProcessError:pass
   time.sleep(.2)
  else:raise RuntimeError('Restore drill did not recover fixture')
  result={'passed':True,'restoreSeconds':round(time.monotonic()-start,3),'sha256':digest,'scope':'isolated synthetic Redis RDB; no production HA, MySQL or MongoDB restore claim'}
  (ROOT/'docs/gateway/evidence/redis-restore.json').write_text(json.dumps(result,indent=2)+'\n');print(json.dumps(result))
 finally:run('rm','-f',TARGET)
