import contextlib
import io
import json
import os
from pathlib import Path
import tempfile
import unittest

from manage import HERE, Stack


class ElasticConfigurationTest(unittest.TestCase):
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


if __name__ == '__main__':
    unittest.main()
