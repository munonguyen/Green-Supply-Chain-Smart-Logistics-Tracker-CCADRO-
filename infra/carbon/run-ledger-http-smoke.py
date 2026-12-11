#!/usr/bin/env python3
"""Start one owned packaged Carbon JVM, run the synthetic smoke flow, always stop it."""
import os
from pathlib import Path
import re
import shutil
import socket
import subprocess
import tempfile
import uuid

root = Path(__file__).resolve().parents[2]
schema = os.environ['CARBON_SMOKE_DB']
assert re.fullmatch(r'carbon_ledger_test_[A-Za-z0-9_]+', schema)
port = int(os.environ.get('CARBON_SMOKE_PORT', '18085'))
assert 1024 < port < 65536
with socket.socket() as probe:
    probe.bind(('127.0.0.1', port))
context = '/carbon-smoke-' + uuid.uuid4().hex
java = str(Path(os.environ['JAVA_HOME']) / 'bin/java') if os.environ.get('JAVA_HOME') else 'java'
env = {**os.environ, 'DB_HOST':'127.0.0.1','DB_NAME':schema,
       'DB_PORT':os.environ.get('CARBON_SMOKE_DB_PORT','3306'),
       'DB_USER':os.environ.get('CARBON_SMOKE_DB_USER','root'),
       'DB_PASSWORD':os.environ['CARBON_SMOKE_DB_PASSWORD'],
       'CARBON_SMOKE_URL':f'http://127.0.0.1:{port}{context}'}
log_path = Path(os.environ.get('CARBON_SMOKE_APP_LOG','/tmp/carbon-ledger-http-app.log'))
with tempfile.TemporaryDirectory(prefix='carbon-ledger-owned-jvm-') as directory, log_path.open('w') as log:
    jar = Path(directory) / 'carbon.jar'
    shutil.copy2(root / 'backend/carbon-service/target/carbon-service-0.1.0-SNAPSHOT.jar', jar)
    process = subprocess.Popen([java,'-Xms128m','-Xmx320m','-jar',str(jar),f'--server.port={port}',
        '--server.address=127.0.0.1',f'--server.servlet.context-path={context}',
        '--management.otlp.metrics.export.enabled=false','--management.tracing.enabled=false'],env=env,stdout=log,stderr=log)
    try:
        subprocess.run([os.environ.get('PYTHON','python3'),str(root/'infra/carbon/ledger-http-smoke.py')],env=env,check=True)
        assert process.poll() is None, 'Owned Carbon process terminated unexpectedly'
    finally:
        process.terminate()
        try: process.wait(timeout=10)
        except subprocess.TimeoutExpired: process.kill();process.wait(timeout=5)
