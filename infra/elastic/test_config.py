import contextlib
import io
import json
import os
from pathlib import Path
import tempfile
import unittest

from manage import HERE, Stack


class ElasticConfigurationTest(unittest.TestCase):
    def test_vfs_rejected_before_image_inspection_or_startup(self):
        from unittest.mock import patch
        with tempfile.TemporaryDirectory() as directory:
            stack = Stack(Path(directory) / 'not-initialized')
            with patch('manage.subprocess.check_output', return_value='vfs\n'), \
                 patch('manage.subprocess.run') as run:
                with self.assertRaisesRegex(RuntimeError, 'vfs'):
                    stack.preflight()
                run.assert_not_called()
            self.assertFalse(stack.state.exists())

    def test_private_initialization_is_idempotent_without_printing_secrets(self):
        with tempfile.TemporaryDirectory() as directory:
            stack = Stack(Path(directory) / 'runtime')
            output = io.StringIO()
            with contextlib.redirect_stdout(output):
                stack.init()
                password = (stack.state / 'elastic_password').read_text()
                stack.init()
            self.assertEqual(password, (stack.state / 'elastic_password').read_text())
            self.assertNotIn(password, output.getvalue())
            self.assertEqual(0o600, (stack.state / 'elastic_password').stat().st_mode & 0o777)
            self.assertEqual(0o700, stack.state.stat().st_mode & 0o777)

    def test_data_stream_has_bounded_lifecycle_and_strict_field_mapping(self):
        template = json.loads((HERE / 'template.json').read_text())
        self.assertEqual('strict', template['template']['mappings']['dynamic'])
        fields = template['template']['mappings']['properties']
        self.assertNotIn('app', fields)
        self.assertNotIn('password', fields)
        self.assertEqual('long', fields['event']['properties']['duration']['type'])
        self.assertFalse(fields['error']['properties']['stack_trace']['index'])
        policy = json.loads((HERE / 'lifecycle.json').read_text())['policy']['phases']
        self.assertEqual('7d', policy['delete']['min_age'])
        self.assertEqual('1d', policy['hot']['actions']['rollover']['max_age'])

    def test_shipper_has_no_host_socket_or_admin_credential_and_only_loopback_ports(self):
        import subprocess
        with tempfile.TemporaryDirectory() as directory:
            stack = Stack(Path(directory) / 'runtime')
            with contextlib.redirect_stdout(io.StringIO()):
                stack.init()
            model = json.loads(stack.compose('config', '--format', 'json', capture=True).stdout)
        beat = model['services']['filebeat']
        self.assertNotIn('docker.sock', json.dumps(beat))
        self.assertNotIn('elastic_password', json.dumps(beat))
        self.assertTrue(any(v['target'] == '/var/log/verdant' and v['read_only'] for v in beat['volumes']))
        for name in ['elasticsearch', 'kibana']:
            self.assertTrue(all(p['host_ip'] == '127.0.0.1' for p in model['services'][name]['ports']))
        self.assertTrue(model['networks']['logs']['internal'])
        self.assertNotIn('console', beat['networks'])
        self.assertIn('console', model['services']['elasticsearch']['networks'])

    def test_domain_override_preserves_release_security_and_database_mounts(self):
        import sys
        import subprocess
        sys.path.insert(0, str(HERE.parent.parent / 'scripts/deployment'))
        from test_deployment import DeploymentBoundaryTests
        from preflight import validate_model
        DeploymentBoundaryTests.setUpClass()
        try:
            env = dict(DeploymentBoundaryTests.env)
            env['ELASTIC_LOG_DIRECTORY'] = str(DeploymentBoundaryTests.path / 'logs')
            merged = subprocess.run(['docker', 'compose', '-f', str(HERE.parent / 'domain/compose.yaml'),
                '-f', str(HERE / 'domain-logs.override.yaml'), '--profile', 'ops', 'config', '--format', 'json'],
                env=env, check=True, capture_output=True, text=True)
            model = json.loads(merged.stdout)
            validate_model(model, 'https://verdant.example.invalid')
            for name in ['identity-service', 'payment-service', 'api-gateway']:
                service = model['services'][name]
                self.assertEqual('true', service['environment']['MANAGEMENT_TRACING_ENABLED'])
                self.assertTrue(any(v['target'] == '/var/log/verdant' for v in service['volumes']))
            self.assertTrue(any(v['target'] == '/run/mysql-auth' for v in model['services']['payment-service']['volumes']))
        finally:
            DeploymentBoundaryTests.tearDownClass()


if __name__ == '__main__':
    unittest.main()
