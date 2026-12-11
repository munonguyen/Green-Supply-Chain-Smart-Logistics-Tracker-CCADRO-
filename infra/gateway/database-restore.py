#!/usr/bin/env python3
"""Encrypted backup and fresh-schema restore drill, guarded to this task's isolated fixture names."""
import argparse, hashlib, importlib.util, json, os, pathlib, re, secrets, subprocess, time, uuid
from cryptography.hazmat.primitives.ciphers.aead import AESGCM

spec = importlib.util.spec_from_file_location('stack', pathlib.Path(__file__).with_name('real-stack.py'))
stack = importlib.util.module_from_spec(spec)
spec.loader.exec_module(stack)
p = argparse.ArgumentParser()
p.add_argument('--state', type=pathlib.Path, required=True, help='Private archived state after stopping the isolated JVMs')
args = p.parse_args()
config = json.loads(args.state.read_text())
source = config['database']
if not re.fullmatch(r'gateway_release_e2e_[a-f0-9]{8}', source) or config['mongoDatabase'] != source:
    raise SystemExit('Only generated isolated fixture schemas are allowed')
for pid in config['pids'].values():
    try:
        if str(stack.ROOT / 'backend').encode() in pathlib.Path(f'/proc/{pid}/cmdline').read_bytes():
            raise SystemExit('Stop isolated service JVMs before taking the quiescent fixture backup')
    except FileNotFoundError:
        pass
target = 'gateway_release_restore_' + uuid.uuid4().hex[:8]
private = args.state.parent / ('backup-' + target)
private.mkdir(mode=0o700)
key = AESGCM.generate_key(bit_length=256)
keyfile = private / 'restore-test.key'
keyfile.write_bytes(key)
keyfile.chmod(0o600)
password = os.environ.get('E2E_MYSQL_ROOT_PASSWORD', 'ccadro_isolated_audit_only')
mysql = ['docker', 'exec', '-i', '-e', 'MYSQL_PWD=' + password, 'ccadro-audit-mysql']

def execute(command, payload=None):
    return subprocess.run(command, input=payload, check=True, capture_output=True).stdout

def encrypted(name, payload):
    nonce = secrets.token_bytes(12)
    file = private / (name + '.aes256gcm')
    file.write_bytes(nonce + AESGCM(key).encrypt(nonce, payload, name.encode()))
    file.chmod(0o600)
    value = file.read_bytes()
    restored = AESGCM(keyfile.read_bytes()).decrypt(value[:12], value[12:], name.encode())
    assert restored == payload
    return restored

def mysql_fingerprint(schema):
    local = dict(config, database=schema)
    tables = {}
    with stack.db(local) as conn, conn.cursor() as cursor:
        cursor.execute('SHOW FULL TABLES WHERE Table_type="BASE TABLE"')
        for (table, _) in cursor.fetchall():
            cursor.execute('SELECT * FROM `' + table.replace('`', '``') + '`')
            rows = sorted(json.dumps(row, default=str, ensure_ascii=False) for row in cursor.fetchall())
            tables[table] = {'rows': len(rows), 'sha256': hashlib.sha256('\n'.join(rows).encode()).hexdigest()}
    return tables

def mongo_fingerprint(schema):
    expression = 'JSON.stringify(db.getCollectionNames().sort().map(n=>[n,db.getCollection(n).find().sort({_id:1}).toArray()]))'
    value = execute(['docker', 'exec', 'verdant-release-mongo', 'mongosh', schema, '--quiet', '--eval', expression])
    parsed = json.loads(value)
    return {name: {'rows': len(rows), 'sha256': hashlib.sha256(json.dumps(rows, sort_keys=True).encode()).hexdigest()} for name, rows in parsed}

before_mysql = mysql_fingerprint(source)
before_mongo = mongo_fingerprint(source)
assert before_mysql.get('shipment', {}).get('rows', 0) > 0 and before_mongo, 'Business/chat fixtures required'
dump = execute(mysql + ['mysqldump', '-uroot', '--single-transaction', '--no-tablespaces', '--set-gtid-purged=OFF', '--column-statistics=0', source])
mongo = execute(['docker', 'exec', 'verdant-release-mongo', 'mongodump', '--db', source, '--archive', '--quiet'])
sql = encrypted('mysql', dump)
archive = encrypted('mongo', mongo)
started = time.monotonic()
execute(mysql + ['mysql', '-uroot'], ('CREATE DATABASE `' + target + '` CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_bin;').encode())
# mysqldump view definitions may qualify their source schema; restore must be self-contained.
sql = sql.replace(('`' + source + '`').encode(), ('`' + target + '`').encode())
execute(mysql + ['mysql', '-uroot', target], sql)
execute(['docker', 'exec', '-i', 'verdant-release-mongo', 'mongorestore', '--archive', '--nsFrom', source + '.*', '--nsTo', target + '.*', '--quiet'], archive)
assert mysql_fingerprint(target) == before_mysql, 'MySQL restored data differs'
assert mongo_fingerprint(target) == before_mongo, 'MongoDB restored data differs'
result = {'passed': True, 'encryption': 'AES-256-GCM; authenticated decryption verified before restore',
          'mysqlTablesVerified': len(before_mysql), 'mysqlRowsVerified': sum(v['rows'] for v in before_mysql.values()),
          'mongoCollectionsVerified': len(before_mongo), 'mongoDocumentsVerified': sum(v['rows'] for v in before_mongo.values()),
          'restoreAndVerificationSeconds': round(time.monotonic() - started, 3),
          'scope': 'Stopped synthetic fixture JVMs; independent fresh MySQL schema and MongoDB namespace on one host; exact row/document fingerprints. Local key retained privately for this drill; no production backup retention, offsite key custody, point-in-time or region recovery claim.'}
(stack.ROOT / 'docs/gateway/evidence/database-restore.json').write_text(json.dumps(result, indent=2) + '\n')
print(json.dumps(result))
