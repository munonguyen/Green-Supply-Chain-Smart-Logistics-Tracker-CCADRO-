#!/usr/bin/env python3
"""Exercise the built SPA and Nginx boundary. Default upstream is an isolated mock 401 server.
Use --gateway-url only for a loopback test Gateway. This is not public HTTPS acceptance.
"""
import argparse
import http.client
import http.server
import json
from pathlib import Path
import re
import signal
import socket
import subprocess
import tempfile
import threading
import time
import uuid
from urllib.parse import urlparse

ROOT = Path(__file__).resolve().parents[1]


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--nginx-bin', type=Path)
    parser.add_argument('--docker-image', default='nginx:stable-alpine')
    parser.add_argument('--gateway-url')
    parser.add_argument('--port', type=int, default=21181)
    parser.add_argument('--output', type=Path, required=True)
    args = parser.parse_args()
    if not 20000 <= args.port <= 29000:
        raise SystemExit('Use a private test port within 20000..29000')
    if not (ROOT / 'frontend/dist/index.html').is_file():
        raise SystemExit('Build the frontend first')
    if args.gateway_url:
        uri = urlparse(args.gateway_url)
        if uri.scheme != 'http' or uri.hostname != '127.0.0.1' or uri.username or uri.query or uri.fragment or uri.path:
            raise SystemExit('Test Gateway must be a plain loopback HTTP origin')
    with socket.socket() as probe:
        probe.bind(('127.0.0.1', args.port))
    checks, child, backend, attempted = [], None, None, False
    name = 'verdant-static-check-' + uuid.uuid4().hex[:8]
    result = {'passed': False, 'checks': checks, 'scope': 'Built SPA/Nginx over private HTTP; '
              + ('real loopback Gateway' if args.gateway_url else 'mock 401 upstream')
              + '; not actual domain, HTTPS, WAF or final production image acceptance.'}

    def check(label, ok):
        checks.append({'check': label, 'passed': bool(ok)})
        print(('PASS ' if ok else 'FAIL ') + label, flush=True)
        if not ok:
            raise AssertionError(label)

    def get(path):
        connection = http.client.HTTPConnection('127.0.0.1', args.port, timeout=10)
        try:
            connection.request('GET', path)
            response = connection.getresponse()
            return response.status, response.headers, response.read()
        finally:
            connection.close()

    class MockGateway(http.server.BaseHTTPRequestHandler):
        def do_GET(self):
            self.send_response(401)
            self.send_header('Content-Type', 'application/json')
            self.send_header('X-Frame-Options', 'DENY')
            self.end_headers()
            self.wfile.write(b'{"code":401}')

        def log_message(self, *_):
            pass

    try:
        with tempfile.TemporaryDirectory(prefix='verdant-static-check-') as directory:
            temp = Path(directory)
            temp.chmod(0o755)
            if not args.gateway_url:
                backend = http.server.ThreadingHTTPServer(('127.0.0.1', 0), MockGateway)
                threading.Thread(target=backend.serve_forever, daemon=True).start()
            gateway = args.gateway_url or f'http://127.0.0.1:{backend.server_port}'
            native = args.nginx_bin is not None
            runtime = str(temp) if native else '/tmp/verdant-static-check'
            server = (ROOT / 'frontend/nginx.conf.template').read_text().replace('listen 80;', f'listen 127.0.0.1:{args.port};').replace('${API_GATEWAY_URL}', gateway)
            if native:
                server = server.replace('/usr/share/nginx/html', str(ROOT / 'frontend/dist'))
            config = temp / 'nginx.conf'
            config.write_text(f'pid {runtime}/nginx.pid; error_log stderr warn; events {{}} http {{ '
                              f'client_body_temp_path {runtime}/client; proxy_temp_path {runtime}/proxy; '
                              f'fastcgi_temp_path {runtime}/fastcgi; uwsgi_temp_path {runtime}/uwsgi; scgi_temp_path {runtime}/scgi; '
                              'access_log off; types { text/html html; application/javascript js; text/css css; }\n' + server + '\n}')
            config.chmod(0o644)
            with (temp / 'nginx.log').open('w') as log:
                if native:
                    child = subprocess.Popen([str(args.nginx_bin), '-g', 'daemon off;', '-c', str(config)], stdout=log, stderr=log, start_new_session=True)
                else:
                    attempted = True
                    subprocess.run(['docker', 'run', '--rm', '-d', '--name', name, '--network=host', '--read-only',
                                    '--tmpfs', '/tmp/verdant-static-check:rw,size=16m,mode=1777',
                                    '-v', str(config) + ':/audit/nginx.conf:ro',
                                    '-v', str(ROOT / 'frontend/dist') + ':/usr/share/nginx/html:ro',
                                    '--entrypoint', '/usr/sbin/nginx', args.docker_image, '-g', 'daemon off;', '-c', '/audit/nginx.conf'], check=True, capture_output=True)
                try:
                    for _ in range(40):
                        try:
                            status, headers, body = get('/')
                            if status == 200:
                                break
                        except OSError:
                            pass
                        time.sleep(.25)
                    else:
                        raise RuntimeError('Nginx test process did not become ready')
                    check('Built HTML has no Vite dev client', status == 200 and b'<html' in body and b'@vite/client' not in body)
                    check('HTML is revalidated after deployment', 'no-cache' in headers.get('Cache-Control', ''))
                    check('HTML carries security headers', headers.get('X-Frame-Options') == 'DENY' and headers.get('X-Content-Type-Options') == 'nosniff' and headers.get('Referrer-Policy') == 'no-referrer')
                    status, _, deep = get('/review')
                    check('SPA deep link serves the built entry', status == 200 and deep == body)
                    asset = re.search(rb'<script[^>]+src="([^"]+)"', body)
                    check('Built entry references a versioned asset', bool(asset))
                    status, headers, _ = get(asset[1].decode())
                    check('JavaScript has the correct content type', status == 200 and 'javascript' in headers.get('Content-Type', ''))
                    check('Versioned assets allow long caching', 'max-age=31536000' in headers.get('Cache-Control', ''))
                    check('Missing asset is a real 404', get('/assets/does-not-exist.js')[0] == 404)
                    for path in ['/actuator/health', '/eureka/apps', '/services/identity/v3/api-docs', '/v3/api-docs', '/swagger-ui.html', '/swagger-ui/index.html']:
                        check('Technical route blocked: ' + path, get(path)[0] == 404)
                    status, headers, _ = get('/api/v1/users/me')
                    check('API proxy preserves upstream rejection', status == 401)
                    check('API security headers are not duplicated', headers.get_all('X-Frame-Options') == ['DENY'])
                    result['passed'] = True
                finally:
                    if child and child.poll() is None:
                        child.terminate()
                        try:
                            child.wait(timeout=10)
                        except subprocess.TimeoutExpired:
                            child.send_signal(signal.SIGKILL)
                            child.wait()
                    if attempted:
                        subprocess.run(['docker', 'rm', '-f', name], capture_output=True, timeout=30)
    finally:
        if backend:
            backend.shutdown()
            backend.server_close()
        result.update(count=len(checks), testProcessesStopped=True)
        args.output.parent.mkdir(parents=True, exist_ok=True)
        args.output.write_text(json.dumps(result, indent=2) + '\n')


if __name__ == '__main__':
    main()
