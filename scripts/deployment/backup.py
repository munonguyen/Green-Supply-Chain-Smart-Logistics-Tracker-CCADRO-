#!/usr/bin/env python3
"""Encrypted MySQL backup with required offsite verification; isolated restore only.
Install scripts/domain-audit-requirements.txt. Keep the 32-byte key outside backup storage.
"""
import argparse
import datetime as dt
import gzip
import hashlib
import json
import os
from pathlib import Path
import re
import stat
import struct
import subprocess
import tempfile
from cryptography.hazmat.primitives.ciphers import Cipher, algorithms, modes
from config import COMPOSE, environment

MAGIC = b'VERDANT-GCM-1\n'
CHUNK = 1024 * 1024


def key_bytes(path):
    if stat.S_IMODE(path.stat().st_mode) & 0o077:
        raise ValueError('Backup key must be private (chmod 600)')
    key = path.read_bytes()
    if len(key) != 32:
        raise ValueError('Backup key must contain exactly 32 random bytes')
    return key


def encrypt(source, target, key, metadata):
    meta = json.dumps(metadata, sort_keys=True).encode()
    nonce = os.urandom(12)
    header = MAGIC + struct.pack('>I', len(meta)) + meta + nonce
    target.write(header)
    cipher = Cipher(algorithms.AES(key), modes.GCM(nonce)).encryptor()
    cipher.authenticate_additional_data(header)

    class Writer:
        def write(self, data):
            target.write(cipher.update(data))
            return len(data)

        def flush(self):
            target.flush()

    with gzip.GzipFile(fileobj=Writer(), mode='wb', mtime=0) as zipped:
        while block := source.read(CHUNK):
            zipped.write(block)
    target.write(cipher.finalize())
    target.write(cipher.tag)


def decrypt_verified(archive, target, key):
    if archive.read(len(MAGIC)) != MAGIC:
        raise ValueError('Unsupported backup format')
    raw_length = archive.read(4)
    if len(raw_length) != 4:
        raise ValueError('Truncated backup')
    length = struct.unpack('>I', raw_length)[0]
    if not 0 < length < 65536:
        raise ValueError('Invalid backup metadata length')
    meta = archive.read(length)
    nonce = archive.read(12)
    header = MAGIC + raw_length + meta + nonce
    start = archive.tell()
    archive.seek(0, 2)
    end = archive.tell() - 16
    if end < start:
        raise ValueError('Truncated backup')
    archive.seek(end)
    tag = archive.read(16)
    cipher = Cipher(algorithms.AES(key), modes.GCM(nonce, tag)).decryptor()
    cipher.authenticate_additional_data(header)
    archive.seek(start)
    remaining = end - start
    # The destination is a private temporary file, never SQL execution/stdout.
    while remaining:
        block = archive.read(min(CHUNK, remaining))
        if not block:
            raise ValueError('Truncated backup')
        remaining -= len(block)
        target.write(cipher.update(block))
    target.write(cipher.finalize())  # authentication must succeed before any import
    target.seek(0)
    metadata = json.loads(meta)
    if not re.fullmatch(r'[a-z][a-z0-9_]{0,47}', metadata.get('database', '')):
        raise ValueError('Invalid database identity')
    return metadata


def verify_archive(path, key):
    with path.open('rb') as archive, tempfile.TemporaryFile() as compressed:
        metadata = decrypt_verified(archive, compressed, key)
        with gzip.GzipFile(fileobj=compressed, mode='rb') as sql:
            while sql.read(CHUNK):
                pass  # also validates gzip CRC, without executing the SQL
    return metadata


def digest_stream(stream):
    h = hashlib.sha256()
    while block := stream.read(CHUNK):
        h.update(block)
    return h.hexdigest()


def compose_prefix():
    return ['docker', 'compose', '--env-file', '/dev/null', '-f', str(COMPOSE), '-p', 'verdant']


def create(a, key):
    env = environment(a.config, a.images)
    if not a.remote and not a.local_only_drill:
        raise ValueError('An offsite rclone remote is required; local-only is a drill, not a production backup')
    if a.remote and not re.fullmatch(r'[A-Za-z0-9_-]+:[A-Za-z0-9_./-]+', a.remote):
        raise ValueError('Use a configured private rclone remote and a fixed backup prefix')
    a.output.mkdir(mode=0o700, parents=True, exist_ok=True)
    if stat.S_IMODE(a.output.stat().st_mode) & 0o077:
        raise ValueError('Backup directory must be private (chmod 700)')
    if a.key.resolve().is_relative_to(a.output.resolve()):
        raise ValueError('Keep the encryption key outside the backup directory')
    prefix = compose_prefix() + ['exec', '-T', 'mysql', 'sh', '-c']
    # Refuse nontransactional base tables: single-transaction would not protect them.
    query = 'SELECT COUNT(*) FROM information_schema.tables WHERE table_schema=DATABASE() AND table_type="BASE TABLE" AND engine<>"InnoDB"'
    command = 'MYSQL_PWD="$BACKUP_DB_PASSWORD" exec mysql -uverdant_backup -Nse "$1" "$MYSQL_DATABASE"'
    result = subprocess.run(prefix+[command, 'backup-check', query], env=env, capture_output=True, text=True, check=True)
    if result.stdout.strip() != '0':
        raise ValueError('A base table is not InnoDB; coordinate a suitable backup method')
    now = dt.datetime.now(dt.timezone.utc)
    metadata = {'database': env['MYSQL_DATABASE'], 'release': env['RELEASE_TAG'], 'createdAt': now.isoformat(),
                'scope': 'single-transaction InnoDB dump; migrations/DDL must be paused'}
    name = 'verdant-' + now.strftime('%Y%m%dT%H%M%SZ') + '-' + os.urandom(4).hex() + '.sql.gz.vgcm'
    final = a.output/name
    partial = a.output/(name+'.partial')
    dump = 'MYSQL_PWD="$BACKUP_DB_PASSWORD" exec mysqldump -uverdant_backup --single-transaction --quick --skip-lock-tables --no-tablespaces --set-gtid-purged=OFF --hex-blob --routines --triggers --events "$MYSQL_DATABASE"'
    try:
        with tempfile.TemporaryFile() as errors:
            child = subprocess.Popen(prefix+[dump], env=env, stdout=subprocess.PIPE, stderr=errors)
            try:
                fd = os.open(partial, os.O_WRONLY | os.O_CREAT | os.O_EXCL, 0o600)
                with os.fdopen(fd, 'wb') as out:
                    encrypt(child.stdout, out, key, metadata)
                    out.flush()
                    os.fsync(out.fileno())
                if child.wait() != 0:
                    raise ValueError('Database dump failed; no completed backup was published')
            finally:
                child.stdout.close()
                if child.poll() is None:
                    child.terminate()
                    child.wait(timeout=15)
        verify_archive(partial, key)
        partial.rename(final)
        if a.remote:
            destination = a.remote.rstrip('/')+'/'+name
            subprocess.run(['rclone', 'copyto', str(final), destination], check=True, capture_output=True)
            with final.open('rb') as source:
                expected = digest_stream(source)
            child = subprocess.Popen(['rclone', 'cat', destination], stdout=subprocess.PIPE, stderr=subprocess.DEVNULL)
            try:
                actual = digest_stream(child.stdout)
            finally:
                child.stdout.close()
            if child.wait() != 0 or actual != expected:
                raise ValueError('Offsite readback did not match the encrypted archive')
            cutoff = now.timestamp() - a.keep_local_days * 86400
            for previous in a.output.iterdir():
                if (previous.is_file() and not previous.is_symlink() and
                    re.fullmatch(r'verdant-[0-9]{8}T[0-9]{6}Z-[0-9a-f]{8}\.sql\.gz\.vgcm', previous.name) and
                    previous.stat().st_mtime < cutoff):
                    previous.unlink()
        print('PASS: encrypted backup authenticated' + (' and offsite bytes verified.' if a.remote else '; LOCAL DRILL ONLY.'))
    finally:
        partial.unlink(missing_ok=True)


def recovery_container(container, database):
    info = json.loads(subprocess.check_output(['docker', 'inspect', container], text=True))[0]
    labels = info.get('Config', {}).get('Labels') or {}
    if labels.get('io.verdant.restore-target') != 'isolated' or labels.get('com.docker.compose.project') == 'verdant':
        raise ValueError('Restore target must be a separately provisioned, explicitly labelled recovery container')
    if not info.get('State', {}).get('Running'):
        raise ValueError('Recovery container is not running')
    return ['docker', 'exec', '-i', container, 'sh', '-c',
            'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" exec mysql -uroot "$@"', 'recovery-mysql']


def restore(a, key):
    with a.archive.open('rb') as archive, tempfile.TemporaryFile() as compressed:
        metadata = decrypt_verified(archive, compressed, key)
        database = metadata['database']
        command = recovery_container(a.target_container, database)
        # No IF NOT EXISTS: an existing database must never be overwritten, even if empty.
        subprocess.run(command+['-e', f'CREATE DATABASE `{database}` CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_bin'], check=True, capture_output=True)
        compressed.seek(0)
        with gzip.GzipFile(fileobj=compressed, mode='rb') as sql, tempfile.TemporaryFile() as errors:
            child = subprocess.Popen(command+[database], stdin=subprocess.PIPE, stdout=subprocess.DEVNULL, stderr=errors)
            try:
                while block := sql.read(CHUNK):
                    child.stdin.write(block)
                child.stdin.close()
                if child.wait() != 0:
                    raise ValueError('Restore failed; isolated database left for investigation, never reused automatically')
            finally:
                if child.poll() is None:
                    child.terminate()
                    child.wait(timeout=15)
        print('PASS: authenticated dump imported into a new isolated database. Validate business data before any cutover.')


def main():
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument('--key', type=Path, required=True)
    commands = p.add_subparsers(dest='action', required=True)
    c = commands.add_parser('create')
    c.add_argument('--config', type=Path, required=True)
    c.add_argument('--images', type=Path, required=True)
    c.add_argument('--output', type=Path, required=True)
    c.add_argument('--remote')
    c.add_argument('--local-only-drill', action='store_true')
    c.add_argument('--keep-local-days', type=int, default=7)
    v = commands.add_parser('verify')
    v.add_argument('--archive', type=Path, required=True)
    r = commands.add_parser('restore')
    r.add_argument('--archive', type=Path, required=True)
    r.add_argument('--target-container', required=True)
    a = p.parse_args()
    if a.action == 'create' and a.keep_local_days < 2:
        raise ValueError('Keep at least two days of local backups; configure remote retention separately')
    key = key_bytes(a.key)
    if a.action == 'create':
        create(a, key)
    elif a.action == 'restore':
        restore(a, key)
    else:
        verify_archive(a.archive, key)
        print('PASS: archive authentication and gzip integrity; SQL was not executed.')


if __name__ == '__main__':
    try:
        main()
    except Exception:
        # Do not print provider stderr, SQL, key material or decrypted content.
        raise SystemExit('Backup operation failed. No source database was modified; inspect privately and retry.')
