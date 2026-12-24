import unittest
from unittest.mock import patch
import json

from mac import check_desktop


class MacDesktopPreflightTest(unittest.TestCase):
    def check(self, architecture='aarch64', memory=6 * 1024**3,
              endpoint='unix:///Users/test/.docker/run/docker.sock', version='2.33.1',
              operating_system='Docker Desktop', host_arch='arm64'):
        info = {'OSType': 'linux', 'OperatingSystem': operating_system,
                'Architecture': architecture, 'MemTotal': memory}
        with patch('mac.sys.platform', 'darwin'), patch('mac.shutil.which', return_value='/bin/docker'), \
             patch('mac.platform.machine', return_value=host_arch), patch.dict('mac.os.environ', {}, clear=True), \
             patch('mac.subprocess.check_output', side_effect=[endpoint, json.dumps(info), version]) as command:
            result = check_desktop()
        self.assertEqual(3, command.call_count)
        return result

    def test_apple_silicon_uses_native_architecture(self):
        self.assertEqual('arm64', self.check())

    def test_intel_and_desktop_version_suffix_are_supported(self):
        self.assertEqual('amd64', self.check(architecture='x86_64', host_arch='x86_64',
                                            version='2.39.4-desktop.1'))

    def test_remote_context_is_rejected_before_daemon_access(self):
        with self.assertRaisesRegex(RuntimeError, 'remote daemon'):
            self.check(endpoint='ssh://example.invalid')

    def test_old_compose_is_rejected_before_start(self):
        with self.assertRaisesRegex(RuntimeError, '2.33.1'):
            self.check(version='2.32.4')

    def test_low_vm_memory_is_rejected(self):
        with self.assertRaisesRegex(RuntimeError, '4 GiB'):
            self.check(memory=3 * 1024**3)

    def test_emulated_engine_is_rejected(self):
        with self.assertRaisesRegex(RuntimeError, 'native'):
            self.check(architecture='x86_64')

    def test_other_docker_engine_is_not_mistaken_for_desktop(self):
        with self.assertRaisesRegex(RuntimeError, 'local Docker Desktop'):
            self.check(operating_system='Ubuntu 24.04')


if __name__ == '__main__':
    unittest.main()
