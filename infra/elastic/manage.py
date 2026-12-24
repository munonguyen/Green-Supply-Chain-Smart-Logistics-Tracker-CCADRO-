#!/usr/bin/env python3
"""Local-only Elastic administration. Never prints credentials or raw log events."""
import argparse
import base64
import json
import os
from pathlib import Path
import secrets
import shutil
import subprocess
import time
import urllib.error
import urllib.request

HERE = Path(__file__).resolve().parent
ROOT = HERE.parent.parent
STREAM = 'logs-verdant.app-default'


def private_write(path, value):
    flags = os.O_WRONLY | os.O_CREAT | os.O_TRUNC | os.O_NOFOLLOW
    with os.fdopen(os.open(path, flags, 0o600), 'w') as file:
        os.chmod(path, 0o600)
        file.write(value)


class Stack:
    def __init__(self, state):
        self.state = Path(state).resolve()
        self.url = 'http://127.0.0.1:19200'

    def init(self):
        if os.getuid() == 0:
            raise RuntimeError('Run as a regular user with Docker access, not root')
        self.state.mkdir(parents=True, exist_ok=True, mode=0o700)
        os.chmod(self.state, 0o700)
        for name in ('elasticsearch', 'kibana', 'filebeat', 'logs'):
            (self.state / name).mkdir(exist_ok=True)
        for name in ('elastic_password', 'kibana_user_password', 'kibana_encryption_key'):
            if not (self.state / name).exists():
                private_write(self.state / name, secrets.token_hex(24))
        for name in ('filebeat_api_key', 'kibana_token'):
            if not (self.state / name).exists():
                private_write(self.state / name, '')
        for name in ('elastic_password', 'kibana_user_password', 'kibana_encryption_key',
                     'filebeat_api_key', 'kibana_token'):
            file = self.state / name
            if file.is_symlink():
                raise RuntimeError('Credential files must not be symlinks')
            os.chmod(file, 0o600)
        values = {'ELASTIC_STATE': str(self.state), 'ELASTIC_LOG_DIRECTORY': str(self.state / 'logs'),
                  'LOCAL_UID': str(os.getuid()), 'LOCAL_GID': str(os.getgid())}
        if any('\n' in v or '\r' in v for v in values.values()):
            raise ValueError('Invalid state path')
        private_write(self.state / 'compose.env', ''.join(f'{k}={v}\n' for k, v in values.items()))
        print('Initialized private runtime; credentials are files inside the state directory')

    def compose(self, *args, capture=False):
        return subprocess.run(['docker', 'compose', '--env-file', str(self.state / 'compose.env'),
                               '-f', str(HERE / 'compose.yaml'), *args], check=True,
                              capture_output=capture, text=True)

    def preflight(self):
        driver = subprocess.check_output(['docker', 'info', '--format', '{{.Driver}}'], text=True).strip()
        if driver == 'vfs':
            raise RuntimeError('Docker vfs duplicates Elastic images/containers. Use a Docker host with an overlay storage driver and sufficient disk.')
        path = self.state
        while not path.exists():
            path = path.parent
        images = ['docker.elastic.co/' + product + ':8.19.25' for product in
                  ['elasticsearch/elasticsearch', 'beats/filebeat', 'kibana/kibana']]
        cached = subprocess.run(['docker', 'image', 'inspect', *images],
            stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL).returncode == 0
        minimum = 2 if cached else 8
        if shutil.disk_usage(path).free < minimum * 1024**3:
            raise RuntimeError(f'Allow at least {minimum} GiB free before starting this Docker log stack')

    def kibana_api(self, method, path, body=None, allow_missing=False):
        password = (self.state / 'kibana_user_password').read_text().strip()
        auth = base64.b64encode(('verdant_log_reader:' + password).encode()).decode()
        request = urllib.request.Request('http://127.0.0.1:15601' + path, method=method,
            headers={'Authorization': 'Basic ' + auth, 'Content-Type': 'application/json', 'kbn-xsrf': 'verdant-bootstrap'},
            data=json.dumps(body).encode() if body is not None else None)
        try:
            with urllib.request.urlopen(request, timeout=20) as response:
                return json.load(response)
        except urllib.error.HTTPError as error:
            if allow_missing and error.code == 404:
                return None
            raise RuntimeError(f'Kibana {method} {path} returned HTTP {error.code}') from None

    def wait_kibana(self):
        deadline = time.monotonic() + 240
        while time.monotonic() < deadline:
            try:
                if self.kibana_api('GET', '/api/status')['status']['overall']['level'] == 'available':
                    return
            except (RuntimeError, OSError, KeyError):
                pass
            time.sleep(2)
        raise RuntimeError('Kibana readiness timed out')

    def create_data_view(self):
        existing = self.kibana_api('GET', '/api/data_views/data_view/verdant-logs', allow_missing=True)
        if existing is not None:
            view = existing['data_view']
            if view['title'] != 'logs-verdant.app-*' or view.get('timeFieldName') != '@timestamp':
                raise RuntimeError('The existing verdant-logs data view differs; refusing to overwrite it')
            return existing
        return self.kibana_api('POST', '/api/data_views/data_view', {'data_view': {
            'id': 'verdant-logs', 'title': 'logs-verdant.app-*', 'timeFieldName': '@timestamp'}})

    def api(self, method, path, body=None, key=None, allow_missing=False):
        if key:
            auth = 'ApiKey ' + base64.b64encode(key.encode()).decode()
        else:
            auth = 'Basic ' + base64.b64encode(
                ('elastic:' + (self.state / 'elastic_password').read_text().strip()).encode()).decode()
        request = urllib.request.Request(self.url + path,
            data=json.dumps(body).encode() if body is not None else None, method=method,
            headers={'Authorization': auth, 'Content-Type': 'application/json'})
        try:
            with urllib.request.urlopen(request, timeout=20) as response:
                data = response.read()
                return json.loads(data) if data else {}
        except urllib.error.HTTPError as error:
            if allow_missing and error.code == 404:
                return None
            # Error bodies can contain submitted documents: do not write them to console.
            raise RuntimeError(f'Elasticsearch {method} {path.split("?")[0]} returned HTTP {error.code}') from None

    def wait(self):
        deadline = time.monotonic() + 240
        while time.monotonic() < deadline:
            try:
                self.api('GET', '/_cluster/health')
                return
            except (RuntimeError, OSError):
                time.sleep(2)
        raise RuntimeError('Elasticsearch readiness timed out')

    def bootstrap(self):
        self.wait()
        for path, name in [('/_ilm/policy/verdant-logs-7d', 'lifecycle.json'),
                           ('/_ingest/pipeline/verdant-logs-v1', 'pipeline.json'),
                           ('/_index_template/verdant-logs-v1', 'template.json')]:
            self.api('PUT', path, json.loads((HERE / name).read_text()))
        if self.api('GET', '/_data_stream/' + STREAM, allow_missing=True) is None:
            self.api('PUT', '/_data_stream/' + STREAM)
        if not (self.state / 'filebeat_api_key').read_text().strip():
            key = self.api('POST', '/_security/api_key', {
                'name': 'verdant-filebeat',
                'role_descriptors': {'writer': {'cluster': ['monitor'],
                    'indices': [{'names': [STREAM], 'privileges': ['create_doc', 'auto_configure']}]}}})
            private_write(self.state / 'filebeat_api_key', key['id'] + ':' + key['api_key'])
        if not (self.state / 'kibana_token').read_text().strip():
            name = 'verdant-' + secrets.token_hex(6)
            token = self.api('POST', '/_security/service/elastic/kibana/credential/token/' + name)
            private_write(self.state / 'kibana_token', token['token']['value'])
        self.api('PUT', '/_security/role/verdant_log_reader', {
            'cluster': [], 'indices': [{'names': ['logs-verdant.app-*'],
                'privileges': ['read', 'view_index_metadata']}]})
        self.api('PUT', '/_security/user/verdant_log_reader', {
            'password': (self.state / 'kibana_user_password').read_text().strip(),
            'roles': ['verdant_log_reader', 'kibana_admin']})
        print('Provisioned stream, pipeline, retention, restricted writer and separate Kibana account')


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('action', choices=['init', 'preflight', 'start', 'bootstrap', 'stop', 'status'])
    parser.add_argument('--state', default=str(ROOT / '.local/elastic'))
    parser.add_argument('--without-kibana', action='store_true', help='Integration-test mode when only ingestion is needed')
    args = parser.parse_args()
    stack = Stack(args.state)
    if args.action == 'init':
        stack.init()
    elif args.action == 'preflight':
        stack.preflight()
        print('PASS: Docker storage and initial disk preflight; target-host acceptance is still required')
    elif args.action == 'start':
        stack.init()
        stack.preflight()
        stack.compose('up', '-d', 'elasticsearch')
        stack.bootstrap()
        stack.compose('up', '-d', 'filebeat', *([] if args.without_kibana else ['kibana']))
        if not args.without_kibana:
            stack.wait_kibana()
            stack.create_data_view()
            print('Kibana is ready; the Verdant log data view has been provisioned')
    elif args.action == 'bootstrap':
        stack.bootstrap()
    elif args.action == 'stop':
        stack.compose('down')  # Never remove the bind-mounted state or log history.
    else:
        stack.compose('ps')


if __name__ == '__main__':
    try:
        main()
    except (RuntimeError, OSError, subprocess.CalledProcessError) as error:
        raise SystemExit(str(error)) from None
