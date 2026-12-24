#!/usr/bin/env python3
"""Start the local log stack on Docker Desktop without changing Docker context."""
import json
import os
import platform
import re
import shutil
import subprocess
import sys

from manage import ROOT, Stack


def check_desktop():
    if sys.platform != 'darwin':
        raise RuntimeError('This launcher is for macOS. On Linux use infra/elastic/manage.py.')
    if sys.version_info < (3, 10):
        raise RuntimeError('Install Python 3.10+ and ensure python3 selects it.')
    if not shutil.which('docker'):
        raise RuntimeError('Install and open Docker Desktop, then run this launcher again.')
    if os.environ.get('DOCKER_HOST') or os.environ.get('DOCKER_DEFAULT_PLATFORM'):
        raise RuntimeError('Unset DOCKER_HOST and DOCKER_DEFAULT_PLATFORM to use local native Docker Desktop.')
    endpoint = subprocess.check_output(
        ['docker', 'context', 'inspect', '--format', '{{.Endpoints.docker.Host}}'], text=True).strip()
    if not endpoint.startswith('unix://'):
        raise RuntimeError('Select a local Docker Desktop context; the launcher refuses a remote daemon.')
    try:
        info = json.loads(subprocess.check_output(['docker', 'info', '--format', '{{json .}}'],
                         text=True, stderr=subprocess.DEVNULL))
    except subprocess.CalledProcessError:
        raise RuntimeError('Open Docker Desktop and wait for the engine to start, then retry.') from None
    if info.get('OSType') != 'linux' or 'docker desktop' not in info.get('OperatingSystem', '').lower():
        raise RuntimeError('The selected engine must be local Docker Desktop with Linux containers.')
    aliases = {'arm64': 'arm64', 'aarch64': 'arm64', 'amd64': 'amd64', 'x86_64': 'amd64'}
    host_arch = aliases.get(platform.machine())
    if host_arch is None or aliases.get(info.get('Architecture')) != host_arch:
        raise RuntimeError('Docker Desktop must use the native Intel or Apple Silicon architecture.')
    if info.get('MemTotal', 0) < 4 * 1024**3:
        raise RuntimeError('Allocate at least 4 GiB RAM to Docker Desktop for logs alone; apps need more.')
    version = subprocess.check_output(['docker', 'compose', 'version', '--short'], text=True).strip()
    match = re.fullmatch(r'v?(\d+)\.(\d+)\.(\d+)(?:-desktop\.\d+)?', version)
    if match is None or tuple(map(int, match.groups())) < (2, 33, 1):
        raise RuntimeError('Update Docker Desktop: stable Docker Compose 2.33.1+ is required.')
    return host_arch


def main():
    arch = check_desktop()
    stack = Stack(ROOT / '.local/elastic')
    stack.preflight()
    print(f'PASS local Docker Desktop ({arch}), Compose, memory and initial disk checks', flush=True)
    subprocess.run([sys.executable, str(ROOT / 'infra/elastic/manage.py'), 'start'], check=True)
    print('Kibana: http://localhost:15601')
    print('User: verdant_log_reader')
    print('Password file: ' + str(stack.state / 'kibana_user_password'))
    print('This starts log infrastructure only. Enable ECS logging on application services separately.')
    subprocess.run(['open', 'http://localhost:15601'], check=True)


if __name__ == '__main__':
    try:
        main()
    except (RuntimeError, OSError, ValueError, subprocess.CalledProcessError) as error:
        raise SystemExit(str(error)) from None
