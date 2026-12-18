"""All services keep HTTP binding/response code in controllers and business decisions in services."""
import os
from pathlib import Path
import subprocess
import unittest

ROOT = Path(__file__).resolve().parents[2]
JAVA = str(Path(os.environ['JAVA_HOME']) / 'bin/java') if os.environ.get('JAVA_HOME') else 'java'
CHECKER = ROOT / 'scripts/architecture/ControllerBoundaryCheck.java'


class ControllerBoundariesTest(unittest.TestCase):
    def check(self, *arguments):
        result = subprocess.run([JAVA, str(CHECKER), *map(str, arguments)], cwd=ROOT,
                                capture_output=True, text=True, timeout=45)
        self.assertEqual(0, result.returncode, result.stdout + result.stderr)

    def test_every_service_controller_keeps_business_rules_outside_http_layer(self):
        self.check(ROOT / 'backend')

    def test_checker_rejects_rules_but_accepts_binding_comments_and_strings(self):
        self.check('--self-test')
