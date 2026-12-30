#!/usr/bin/env python3
"""Linux/Docker smoke test of the production HTTP boundary with a local CA and controlled upstream."""
import argparse
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
import json
from pathlib import Path
import socket
import ssl
import subprocess
from tempfile import TemporaryDirectory
import threading
import time
from urllib.error import HTTPError, URLError
from urllib.request import urlopen
import uuid


class Upstream(BaseHTTPRequestHandler):
    def do_GET(self):
        self.send_response(200)
        self.send_header('Content-Type', 'application/json')
        self.end_headers()
        self.wfile.write(b'{"fixture":"controlled-upstream"}')

    def log_message(self, *_args):
        pass


def check_boundary():
    repository = Path(__file__).resolve().parents[1]
    image = 'caddy:2-alpine'
    upstream = ThreadingHTTPServer(('127.0.0.1', 0), Upstream)
    threading.Thread(target=upstream.serve_forever, daemon=True).start()
    with socket.socket() as reservation:
        reservation.bind(('127.0.0.1', 0))
        tls_port = reservation.getsockname()[1]
    name = 'verdant-tls-check-' + uuid.uuid4().hex[:12]
    checks = []
    try:
        # The daemon must see the bind-mounted file; keep the temporary directory beside the checkout.
        with TemporaryDirectory(prefix='.verdant-tls-', dir=repository.parent) as folder:
            scratch = Path(folder)
            template = (repository / 'infra/production/Caddyfile').read_text()
            if '{$VERDANT_DOMAIN} {' not in template:
                raise RuntimeError('Update the smoke adapter for the changed domain template')
            configuration = template.replace('{$ACME_EMAIL}', 'qa@example.invalid')
            configuration = configuration.replace('admin off', 'admin off\n\tauto_https disable_redirects')
            configuration = configuration.replace('{$VERDANT_DOMAIN} {',
                f'https://localhost:{tls_port} {{\n\ttls internal\n\tbind 127.0.0.1')
            target = f'127.0.0.1:{upstream.server_port}'
            configuration = configuration.replace('api-gateway:8888', target).replace('frontend:80', target)
            caddyfile = scratch / 'Caddyfile'
            caddyfile.write_text(configuration)
            subprocess.run(['docker', 'run', '-d', '--rm', '--name', name, '--network', 'host',
                            '-v', f'{caddyfile}:/etc/caddy/Caddyfile:ro', image],
                           check=True, stdout=subprocess.DEVNULL)
            certificate = scratch / 'root.crt'
            for _ in range(100):
                result = subprocess.run(['docker', 'cp', name + ':/data/caddy/pki/authorities/local/root.crt',
                                         str(certificate)], capture_output=True)
                if result.returncode == 0:
                    break
                time.sleep(0.2)
            context = ssl.create_default_context(cafile=str(certificate))
            for path, expected in [('/', 200), ('/api/check', 200), ('/actuator/health', 404),
                                   ('/internal/test', 404), ('/services/identity/v3/api-docs', 404), ('/readyz', 404)]:
                for attempt in range(20):
                    try:
                        response = urlopen(f'https://localhost:{tls_port}{path}', context=context, timeout=5)
                        break
                    except HTTPError as error:
                        response = error
                        break
                    except URLError:
                        if attempt == 19:
                            raise
                        time.sleep(0.2)
                with response:
                    actual = response.status
                    assert actual == expected, (path, expected, actual)
                    assert response.headers.get('Strict-Transport-Security') == 'max-age=31536000'
                    checks.append({'path': path, 'expected': expected, 'actual': actual,
                                   'tlsChainVerified': True})
        return {'scope': 'Local CA TLS and controlled upstream; no public DNS or ACME certificate requested.',
                'checksPassed': len(checks), 'checks': checks}
    finally:
        subprocess.run(['docker', 'rm', '-f', name], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
        upstream.shutdown()


if __name__ == '__main__':
    parser = argparse.ArgumentParser()
    parser.add_argument('--report', type=Path)
    options = parser.parse_args()
    report = check_boundary()
    if options.report:
        options.report.parent.mkdir(parents=True, exist_ok=True)
        options.report.write_text(json.dumps(report, indent=2) + '\n')
    print(f"Caddy TLS boundary: {report['checksPassed']} checks passed; certificate chain verified.")
