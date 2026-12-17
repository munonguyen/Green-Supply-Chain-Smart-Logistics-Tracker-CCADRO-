"""Keep SQL in repositories and keep common validation/utilities independent of services."""
import os
from pathlib import Path
import subprocess
import unittest

ROOT = Path(__file__).resolve().parents[2]
JAVA = str(Path(os.environ['JAVA_HOME']) / 'bin/java') if os.environ.get('JAVA_HOME') else 'java'
CHECKER = ROOT / 'scripts/architecture/PersistenceBoundaryCheck.java'


class PersistenceBoundariesTest(unittest.TestCase):
    def check(self, *arguments):
        result = subprocess.run([JAVA, str(CHECKER), *map(str, arguments)], cwd=ROOT,
                                capture_output=True, text=True, timeout=45)
        self.assertEqual(0, result.returncode, result.stdout + result.stderr)

    def test_every_service_respects_repository_validation_and_utils_boundaries(self):
        self.check(ROOT / 'backend')

    def test_checker_detects_sql_and_reverse_dependencies_without_matching_comments(self):
        self.check('--self-test')
