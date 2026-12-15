#!/usr/bin/env python3
"""Restore an encrypted synthetic MySQL snapshot into a fresh schema; never target production.
Requires E2E_MYSQL_ROOT_PASSWORD and a private fixture state file. Source is read-only.
"""
import argparse
import hashlib
import json
import os
from pathlib import Path
import re
import secrets
import subprocess
import time
import uuid

import pymysql
from cryptography.exceptions import InvalidTag
from cryptography.hazmat.primitives.ciphers.aead import AESGCM


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--state', type=Path, required=True)
    parser.add_argument('--output', type=Path, required=True)
    parser.add_argument('--private-dir', type=Path, required=True)
    parser.add_argument('--container', default='ccadro-audit-mysql')
    args = parser.parse_args()
    source = json.loads(args.state.read_text())['database']
    if not re.fullmatch(r'gateway_release_e2e_[a-f0-9]{8}', source):
        raise SystemExit('Refusing non-synthetic source schema')
    password = os.environ.get('E2E_MYSQL_ROOT_PASSWORD')
    if not password:
        raise SystemExit('E2E_MYSQL_ROOT_PASSWORD must be supplied outside version control')
    target = 'domain_audit_restore_' + uuid.uuid4().hex[:8]
    args.private_dir.mkdir(mode=0o700, parents=True, exist_ok=True)
    args.private_dir.chmod(0o700)
    environment = {**os.environ, 'MYSQL_PWD': password}
    command = ['docker', 'exec', '-i', '-e', 'MYSQL_PWD', args.container]

    def execute(tool, payload=None):
        result = subprocess.run(command + tool, input=payload, env=environment, capture_output=True)
        if result.returncode:
            raise RuntimeError('MySQL drill command failed; no SQL or credential content published')
        return result.stdout

    def fingerprint(schema):
        with pymysql.connect(host='127.0.0.1', user='root', password=password, database=schema,
                             autocommit=True) as connection, connection.cursor() as cursor:
            cursor.execute("SHOW FULL TABLES WHERE Table_type='BASE TABLE'")
            tables = [row[0] for row in cursor.fetchall()]
            result = {}
            for table in tables:
                cursor.execute('SELECT * FROM `' + table.replace('`', '``') + '`')
                rows = sorted(json.dumps(row, default=str, ensure_ascii=False) for row in cursor.fetchall())
                result[table] = {'rows': len(rows), 'sha256': hashlib.sha256('\n'.join(rows).encode()).hexdigest()}
            objects = {}
            for label, table in [('triggers', 'TRIGGERS'), ('routines', 'ROUTINES'), ('views', 'VIEWS')]:
                column = {'triggers': 'TRIGGER_SCHEMA', 'routines': 'ROUTINE_SCHEMA', 'views': 'TABLE_SCHEMA'}[label]
                cursor.execute(f'SELECT COUNT(*) FROM information_schema.{table} WHERE {column}=%s', (schema,))
                objects[label] = cursor.fetchone()[0]
            return result, objects

    started = time.monotonic()
    created = False
    result = {'passed': False, 'scope': 'Synthetic MySQL fixture on one host; source remains online. '
              'Exact row fingerprints compared across the observed quiet snapshot interval. '
              'Not production PITR, offsite backup, HA or agreed RTO/RPO.'}
    try:
        before, objects = fingerprint(source)
        if len(before) < 10 or 'quality_review_actions' not in before:
            raise RuntimeError('Current migrated business fixture required')
        dump = execute(['mysqldump', '-uroot', '--single-transaction', '--no-tablespaces',
                        '--set-gtid-purged=OFF', '--column-statistics=0', '--routines', '--events', '--triggers', source])
        key = AESGCM.generate_key(bit_length=256)
        nonce = secrets.token_bytes(12)
        aad = b'verdant-domain-audit'
        encrypted = nonce + AESGCM(key).encrypt(nonce, dump, aad)
        for name, data in [('mysql.aes256gcm', encrypted), ('restore-test.key', key)]:
            path = args.private_dir / name
            path.write_bytes(data)
            path.chmod(0o600)
        archive = (args.private_dir / 'mysql.aes256gcm').read_bytes()
        decoded = AESGCM((args.private_dir / 'restore-test.key').read_bytes()).decrypt(archive[:12], archive[12:], aad)
        if decoded != dump:
            raise RuntimeError('Authenticated decryption mismatch')
        damaged = bytearray(archive)
        damaged[-1] ^= 1
        try:
            AESGCM(key).decrypt(bytes(damaged[:12]), bytes(damaged[12:]), aad)
        except InvalidTag:
            pass
        else:
            raise RuntimeError('Corruption was not rejected')
        execute(['mysql', '-uroot'], f'CREATE DATABASE `{target}` CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_bin;'.encode())
        created = True
        decoded = decoded.replace(('`' + source + '`').encode(), ('`' + target + '`').encode())
        execute(['mysql', '-uroot', target], decoded)
        after, restored_objects = fingerprint(target)
        if after != before or objects != restored_objects:
            raise RuntimeError('Source changed during snapshot or restored data/schema differs; no pass claimed')
        result.update(passed=True, encryption='AES-256-GCM; round trip and corrupted archive rejection verified',
                      tablesVerified=len(before), rowsVerified=sum(v['rows'] for v in before.values()),
                      databaseObjects=objects, encryptedArchiveSha256=hashlib.sha256(encrypted).hexdigest(),
                      elapsedSeconds=round(time.monotonic() - started, 3))
    finally:
        if created:
            execute(['mysql', '-uroot'], f'DROP DATABASE `{target}`;'.encode())
        result['freshTargetRemoved'] = created
        args.output.parent.mkdir(parents=True, exist_ok=True)
        args.output.write_text(json.dumps(result, indent=2) + '\n')
    print(json.dumps(result))


if __name__ == '__main__':
    main()
