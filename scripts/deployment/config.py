"""Strict deployment configuration. Do not echo rendered Compose: it contains credentials."""
import os
import pathlib
import re
import stat
import subprocess

ROOT = pathlib.Path(__file__).resolve().parents[2]
COMPOSE = ROOT / 'infra/domain/compose.yaml'
IMAGE_TAGS = {
    'JAVA_IMAGE': 'eclipse-temurin:17-jre-alpine',
    'NODE_IMAGE': 'node:22-alpine',
    'NGINX_IMAGE': 'nginx:stable-alpine',
    'MYSQL_IMAGE': 'mysql:8.4',
    'REDIS_IMAGE': 'redis:7.4-alpine',
    'KAFKA_IMAGE': 'apache/kafka:4.1.2',
    'FLYWAY_IMAGE': 'flyway/flyway:11.20.2-alpine',
    'PYTHON_IMAGE': 'python:3.12-slim-bookworm',
}
SECRET_KEYS = ('MYSQL_ROOT_PASSWORD', 'APP_DB_PASSWORD', 'MIGRATION_DB_PASSWORD',
               'BACKUP_DB_PASSWORD', 'REDIS_PASSWORD', 'JWT_SIGNER_KEY', 'CCADRO_INTERNAL_TOKEN')


def read_env(path, private=False):
    path = pathlib.Path(path).resolve()
    if private and stat.S_IMODE(path.stat().st_mode) & 0o077:
        raise ValueError('Secret config must be readable only by its owner (chmod 600)')
    values = {}
    for line in path.read_text().splitlines():
        line = line.strip()
        if not line or line.startswith('#'):
            continue
        key, sep, value = line.partition('=')
        if not sep or not re.fullmatch(r'[A-Z][A-Z0-9_]*', key) or key in values:
            raise ValueError('Invalid or duplicate configuration key')
        if not re.fullmatch(r'[a-zA-Z0-9_./:@+\-]+', value):
            raise ValueError('Only plain configuration values are supported; do not use shell expansion')
        values[key] = value
    return values


def environment(secret_file, images_file):
    values = read_env(secret_file, private=True)
    images = read_env(images_file)
    if set(images) != set(IMAGE_TAGS):
        raise ValueError('Image lock must contain exactly the documented image keys')
    for image in images.values():
        if not re.fullmatch(r'[a-z0-9_./:\-]+@sha256:[0-9a-f]{64}', image):
            raise ValueError('Every base image must be locked to a sha256 digest')
    values.update(images)
    for key in SECRET_KEYS:
        if not re.fullmatch(r'[0-9a-f]{128}' if key == 'JWT_SIGNER_KEY' else r'[0-9a-f]{64}', values.get(key, '')):
            raise ValueError('Missing/invalid generated secret: ' + key)
    if len({values[k] for k in SECRET_KEYS}) != len(SECRET_KEYS):
        raise ValueError('Secrets must be independent')
    if not re.fullmatch(r'[0-9a-f]{40}', values.get('RELEASE_TAG', '')):
        raise ValueError('RELEASE_TAG must be a full Git commit SHA')
    if not re.fullmatch(r'[a-z][a-z0-9_]{0,47}', values.get('MYSQL_DATABASE', '')):
        raise ValueError('Invalid MySQL database name')
    validate_host(values.get('PUBLIC_HOST', ''))
    if not re.fullmatch(r'[^@\s]+@[^@\s]+\.[^@\s]+', values.get('ACME_EMAIL', '')):
        raise ValueError('Valid ACME contact email is required')
    if not re.fullmatch(r'[A-Za-z0-9_-]{22}', values.get('KAFKA_CLUSTER_ID', '')):
        raise ValueError('Invalid KRaft cluster identifier')
    ambient = {k: v for k, v in os.environ.items() if not k.startswith('COMPOSE_')}
    for key in ['TLS_DIRECTORY', 'ACME_DIRECTORY']:
        if not pathlib.Path(values.get(key, '')).is_absolute():
            raise ValueError('An absolute private host directory is required: ' + key)
    return {**ambient, **values}


def validate_host(host):
    if not re.fullmatch(r'(?=.{1,253}$)[a-z0-9](?:[a-z0-9.-]*[a-z0-9])?', host) or '.' not in host:
        raise ValueError('Use one lowercase DNS hostname, without scheme, port or path')
    if any(not re.fullmatch(r'[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?', label) for label in host.split('.')):
        raise ValueError('Invalid DNS hostname')


def compose(env, *args, check=True, **kwargs):
    # Explicit empty env file prevents unrelated repository .env files being loaded.
    return subprocess.run(['docker', 'compose', '--env-file', '/dev/null', '-f', str(COMPOSE),
                           '-p', 'verdant', *args], env=env, check=check, **kwargs)
