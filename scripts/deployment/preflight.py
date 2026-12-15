#!/usr/bin/env python3
"""Reject unsafe configuration before starting the single-host pilot."""
import argparse
import json
import pathlib
import shutil
import subprocess
from config import ROOT, environment, compose

BUSINESS = {'identity','asset','shipment','routing','tracking','carbon','incident','notification','payment','hub-shipper','chat'}


def validate_model(model, origin):
    services = model['services']
    if not {n+'-service' for n in BUSINESS} <= set(services):
        raise ValueError('A business service is missing')
    for name, service in services.items():
        ports = service.get('ports', [])
        if name != 'ingress' and ports:
            raise ValueError('Private service publishes a host port: ' + name)
        if service.get('privileged') or service.get('network_mode') == 'host':
            raise ValueError('Privileged or host networking is forbidden')
        if name != 'ingress' and 'public' in service.get('networks', {}):
            raise ValueError('Only ingress may join the public network')
        if any(not mount.startswith('/') for mount in service.get('tmpfs', [])):
            raise ValueError('Invalid tmpfs mount: ' + name)
    if sorted(str(p['published']) for p in services['ingress']['ports']) != ['443', '80']:
        raise ValueError('Ingress must publish exactly HTTP and HTTPS')
    for network in ['edge', 'services']:
        if not model['networks'][network].get('internal'):
            raise ValueError('Internal networks must not have external egress')
    for name in [n+'-service' for n in BUSINESS]+['api-gateway']:
        env = services[name]['environment']
        if env.get('SPRING_PROFILES_ACTIVE') != 'production' or env.get('CCADRO_CORS_ALLOWED_ORIGINS') != origin:
            raise ValueError('Production profile/origin mismatch: ' + name)
        if 'MYSQL_ROOT_PASSWORD' in env or 'MIGRATION_DB_PASSWORD' in env:
            raise ValueError('Application received privileged DB credentials')
        if name != 'identity-service' and 'JWT_SIGNER_KEY' in env:
            raise ValueError('JWT signer must remain in Identity')
        if name != 'api-gateway' and env.get('DB_USER') != 'verdant_app':
            raise ValueError('Runtime must use the restricted DB account')
    gw = services['api-gateway']['environment']
    if gw.get('GATEWAY_SECURITY_ALLOW_QUERY_BEARER') != 'false' or gw.get('GATEWAY_RATE_LIMIT_ENABLED') != 'true':
        raise ValueError('Query JWT or disabled quota is forbidden')
    proxy = services['ingress']['networks']['edge']['ipv4_address']
    if gw.get('GATEWAY_SECURITY_TRUSTED_PROXY_ADDRESSES') != proxy:
        raise ValueError('Gateway must trust only the actual ingress address')
    identity = services['identity-service']['environment']
    if identity.get('CCADRO_SECURITY_SECURE_COOKIES') != 'true':
        raise ValueError('Refresh cookies must be Secure')
    if services['chat-service']['environment'].get('CCADRO_CHAT_SOCKET_ORIGINS') != origin:
        raise ValueError('Socket origin mismatch')
    for n in BUSINESS:
        env = services[n+'-service']['environment']
        if env.get('CCADRO_EMAIL_MODE') != 'sandbox' or env.get('CCADRO_PAYMENT_ALLOW_INSTANT_CONFIRM') != 'false' or env.get('CCADRO_PAYMENT_ALLOW_LEGACY_WEBHOOK') != 'false':
            raise ValueError('External integrations have not been accepted for this pilot')


def main():
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument('--config', type=pathlib.Path, required=True)
    p.add_argument('--images', type=pathlib.Path, required=True)
    p.add_argument('--config-only', action='store_true', help='Validate model only; does not qualify a host for public use')
    a = p.parse_args()
    env = environment(a.config, a.images)
    model = json.loads(compose(env, '--profile', 'ops', 'config', '--format', 'json', capture_output=True, text=True).stdout)
    validate_model(model, 'https://' + env['PUBLIC_HOST'])
    if not a.config_only:
        if env['PUBLIC_HOST'].endswith(('.invalid', '.example', '.test')):
            raise ValueError('Placeholder domain cannot be deployed publicly')
        tls = pathlib.Path(env['TLS_DIRECTORY'])
        for file in [tls/'fullchain.pem', tls/'privkey.pem']:
            if not file.is_file():raise ValueError('Provision TLS fullchain.pem and privkey.pem before public startup')
        if (tls/'privkey.pem').stat().st_mode & 0o077:
            raise ValueError('TLS private key must be readable only by its owner')
        certificate_key = subprocess.check_output(['openssl','x509','-in',str(tls/'fullchain.pem'),'-pubkey','-noout'])
        private_public = subprocess.check_output(['openssl','pkey','-in',str(tls/'privkey.pem'),'-pubout'],stderr=subprocess.DEVNULL)
        if certificate_key != private_public:raise ValueError('TLS certificate and private key do not match')
        subprocess.run(['openssl','x509','-in',str(tls/'fullchain.pem'),'-noout','-checkhost',env['PUBLIC_HOST'],'-checkend','604800'],check=True,capture_output=True)
        subprocess.run(['openssl','verify','-untrusted',str(tls/'fullchain.pem'),str(tls/'fullchain.pem')],check=True,capture_output=True)
        info = json.loads(subprocess.check_output(['docker', 'info', '--format', '{{json .}}'], text=True))
        if info['Driver'] == 'vfs':
            raise ValueError('vfs is not suitable for this stack; use a properly provisioned overlay filesystem')
        if info['MemTotal'] < 12 * 1024**3:
            raise ValueError('Provision at least 12 GiB Docker memory; 16 GiB host recommended')
        if shutil.disk_usage(info['DockerRootDir']).free < 20 * 1024**3:
            raise ValueError('Docker data filesystem needs at least 20 GiB free')
        for name in BUSINESS | {'eureka','api-gateway','db-migrator'}:
            module = 'eureka-server' if name == 'eureka' else name if name == 'api-gateway' else name if name=='db-migrator' else name+'-service'
            if not (ROOT/'backend'/module/'target'/(module+'-0.1.0-SNAPSHOT.jar')).is_file():
                raise ValueError('Missing built release artifact: ' + module)
    print('PASS: deployment configuration' + (' only; target-host acceptance remains required.' if a.config_only else ' and host resource preflight. DNS/TLS/firewall/restore still require acceptance.'))


if __name__ == '__main__':
    try:
        main()
    except (ValueError, OSError, subprocess.CalledProcessError, KeyError) as exc:
        # Subprocess stderr/model can contain secrets; do not echo those payloads.
        raise SystemExit(str(exc) if isinstance(exc, ValueError) else 'Preflight failed; inspect configuration privately')
