import copy
import datetime as dt
import gzip
import http.server
import importlib.util
import ssl
import threading
import io
import json
import os
from pathlib import Path
import secrets
import stat
import tempfile
import unittest
from unittest.mock import patch
from config import IMAGE_TAGS, SECRET_KEYS, compose, environment
from preflight import validate_model
from backup import decrypt_verified, encrypt, recovery_container
from release import validate_scan


class DeploymentBoundaryTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.temp = tempfile.TemporaryDirectory()
        cls.path = Path(cls.temp.name)
        cls.secret = cls.path/'private.env'
        cls.images = cls.path/'images.env'
        values = {'PUBLIC_HOST':'verdant.example.invalid', 'ACME_EMAIL':'ops@example.invalid',
                  'TLS_DIRECTORY':str(cls.path/'tls'), 'ACME_DIRECTORY':str(cls.path/'acme'), 'MYSQL_DATABASE':'verdant', 'RELEASE_TAG':'a'*40, 'KAFKA_CLUSTER_ID':'a'*22}
        values.update({k:secrets.token_hex(64 if k=='JWT_SIGNER_KEY' else 32) for k in SECRET_KEYS})
        cls.secret.write_text(''.join(f'{k}={v}\n' for k,v in values.items()))
        cls.secret.chmod(0o600)
        cls.images.write_text(''.join(f'{k}={v}@sha256:{"a"*64}\n' for k,v in IMAGE_TAGS.items()))
        cls.env = environment(cls.secret,cls.images)
        cls.model = json.loads(compose(cls.env,'--profile','ops','config','--format','json',capture_output=True,text=True).stdout)

    @classmethod
    def tearDownClass(cls):
        cls.temp.cleanup()

    def test_complete_model_exposes_only_ingress(self):
        validate_model(self.model,'https://verdant.example.invalid')
        self.assertEqual(len(self.model['services']),20)
        self.assertNotIn('JWT_SIGNER_KEY',self.model['services']['api-gateway']['environment'])
        self.assertIn('serverRsaPublicKeyFile=/run/mysql-auth/server-public-key.pem',self.model['services']['migrate']['environment']['FLYWAY_URL'])
        self.assertIn('allowPublicKeyRetrieval=false',self.model['services']['identity-service']['environment']['SPRING_DATASOURCE_URL'])

    def test_rejects_private_database_port(self):
        model=copy.deepcopy(self.model)
        model['services']['mysql']['ports']=[{'published':'3306','target':3306}]
        with self.assertRaisesRegex(ValueError,'publishes'):
            validate_model(model,'https://verdant.example.invalid')

    def test_rejects_a_tmpfs_option_misparsed_as_a_separate_mount(self):
        model=copy.deepcopy(self.model)
        model['services']['asset-service']['tmpfs']=['/tmp:size=64m','mode=1777']
        with self.assertRaisesRegex(ValueError,'tmpfs'):
            validate_model(model,'https://verdant.example.invalid')

    def test_rejects_untrusted_proxy_or_disabled_safety_controls(self):
        for key,value in [('GATEWAY_SECURITY_TRUSTED_PROXY_ADDRESSES','0.0.0.0/0'),
                          ('GATEWAY_SECURITY_ALLOW_QUERY_BEARER','true'),('GATEWAY_RATE_LIMIT_ENABLED','false')]:
            with self.subTest(key=key):
                model=copy.deepcopy(self.model)
                model['services']['api-gateway']['environment'][key]=value
                with self.assertRaises(ValueError):validate_model(model,'https://verdant.example.invalid')

    def test_rejects_cookie_origin_and_signing_key_drift(self):
        for name,key,value in [('identity-service','CCADRO_SECURITY_SECURE_COOKIES','false'),
                               ('chat-service','CCADRO_CHAT_SOCKET_ORIGINS','*'),
                               ('asset-service','JWT_SIGNER_KEY','signer-must-not-be-shared')]:
            with self.subTest(key=key):
                model=copy.deepcopy(self.model)
                model['services'][name]['environment'][key]=value
                with self.assertRaises(ValueError):validate_model(model,'https://verdant.example.invalid')

    def test_rejects_world_readable_secrets(self):
        try:
            self.secret.chmod(0o644)
            with self.assertRaisesRegex(ValueError,'readable only'):
                environment(self.secret,self.images)
        finally:self.secret.chmod(0o600)

    def test_restore_cannot_target_production_or_unlabelled_container(self):
        for labels in [{},{'io.verdant.restore-target':'isolated','com.docker.compose.project':'verdant'}]:
            with patch('backup.subprocess.check_output',return_value=json.dumps([{'Config':{'Labels':labels},'State':{'Running':True}}])):
                with self.assertRaises(ValueError):recovery_container('production','verdant')


class ReleaseScanGateTests(unittest.TestCase):
    def fixture(self):
        manifest={'release':'a'*40,'images':{'verified-image':'sha256:abc'}}
        report={'release':manifest['release'],'passed':True,'vulnerabilityDatabase':{'UpdatedAt':dt.datetime.now(dt.timezone.utc).isoformat()},
                'images':[{'image':'verified-image','imageId':'sha256:abc','severity':{}}]}
        return report,manifest

    def test_accepts_a_fresh_complete_scan_of_exact_image_ids(self):
        validate_scan(*self.fixture())

    def test_rejects_changed_image_even_when_scan_says_passed(self):
        report,manifest=self.fixture();report['images'][0]['imageId']='sha256:changed'
        with self.assertRaises(ValueError):validate_scan(report,manifest)

    def test_rejects_high_findings_or_old_database(self):
        report,manifest=self.fixture();report['images'][0]['severity']={'HIGH':1}
        with self.assertRaises(ValueError):validate_scan(report,manifest)
        report,manifest=self.fixture();report['vulnerabilityDatabase']['UpdatedAt']=(dt.datetime.now(dt.timezone.utc)-dt.timedelta(days=3)).isoformat()
        with self.assertRaises(ValueError):validate_scan(report,manifest)


class StrictTlsFixtureTests(unittest.TestCase):
    def test_real_client_verifies_generated_ca_key_usage_san_and_http_socket_factory(self):
        spec=importlib.util.spec_from_file_location('domain_ci_probe',Path(__file__).with_name('accept-ci.py'))
        probe=importlib.util.module_from_spec(spec);spec.loader.exec_module(probe)
        class Handler(http.server.BaseHTTPRequestHandler):
            def do_GET(self):
                self.send_response(200);self.end_headers();self.wfile.write(b'verified fixture')
            def log_message(self,*args):pass
        with tempfile.TemporaryDirectory() as temp:
            directory,_,ca=probe.ci_tls_fixture(Path(temp),'verdant-ci.example.invalid')
            server=http.server.ThreadingHTTPServer(('127.0.0.1',0),Handler)
            tls=ssl.SSLContext(ssl.PROTOCOL_TLS_SERVER);tls.load_cert_chain(directory/'fullchain.pem',directory/'privkey.pem')
            server.socket=tls.wrap_socket(server.socket,server_side=True)
            thread=threading.Thread(target=server.serve_forever,daemon=True);thread.start()
            client_tls=ssl.create_default_context(cafile=str(ca));client_tls.verify_flags|=ssl.VERIFY_X509_STRICT
            client=probe.https_connection('verdant-ci.example.invalid',client_tls,server.server_port)
            try:
                client.request('GET','/');response=client.getresponse()
                self.assertEqual(response.status,200);self.assertEqual(response.read(),b'verified fixture')
            finally:client.close();server.shutdown();server.server_close();thread.join()


class BackupAuthenticationTests(unittest.TestCase):
    def setUp(self):
        self.key=os.urandom(32)
        self.sql=b'CREATE TABLE example(id INT);\nINSERT INTO example VALUES(7);\n'*10000
        target=io.BytesIO()
        encrypt(io.BytesIO(self.sql),target,self.key,{'database':'verdant','createdAt':'fixture'})
        self.archive=target.getvalue()

    def test_stream_round_trip_and_metadata(self):
        target=io.BytesIO()
        meta=decrypt_verified(io.BytesIO(self.archive),target,self.key)
        self.assertEqual(meta['database'],'verdant')
        self.assertEqual(gzip.decompress(target.getvalue()),self.sql)

    def test_wrong_key_modified_ciphertext_and_truncation_are_rejected_before_import(self):
        modified=bytearray(self.archive);modified[-20]^=1
        for raw,key in [(self.archive,os.urandom(32)),(bytes(modified),self.key),(self.archive[:-8],self.key)]:
            with self.subTest(size=len(raw)):
                with self.assertRaises(Exception):decrypt_verified(io.BytesIO(raw),io.BytesIO(),key)

    def test_header_is_authenticated(self):
        modified=self.archive.replace(b'verdant',b'attackr',1)
        with self.assertRaises(Exception):decrypt_verified(io.BytesIO(modified),io.BytesIO(),self.key)


if __name__=='__main__':unittest.main()
