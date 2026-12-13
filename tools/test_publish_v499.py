import hashlib
from pathlib import Path
import tempfile
import unittest
from tools import publish_v499 as p

class Publish499Test(unittest.TestCase):
    def test_manifest_identity(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            (root / 'RYZOD-v4.99.apk').write_bytes(b'direct')
            (root / 'RYZOD-v4.99-FireTV.apk').write_bytes(b'fire')
            m = p.build_manifest(root)
            self.assertEqual(m['versionCode'], 123)
            self.assertEqual(m['versionName'], '4.99')
            self.assertTrue(m['downloadUrl'].endswith('/v4.99/RYZOD-v4.99.apk'))
            self.assertTrue(m['downloadUrlTv'].endswith('/v4.99/RYZOD-v4.99-FireTV.apk'))
            self.assertEqual(m['sha256'], hashlib.sha256(b'direct').hexdigest())
            self.assertEqual(m['sha256Tv'], hashlib.sha256(b'fire').hexdigest())
    def test_monotonic_and_equal_version_guard(self):
        candidate = {'versionCode': 123, 'versionName': '4.99', 'sha256': 'a'}
        p.check_current({'versionCode': 122}, candidate, 'latest.json')
        p.check_current(candidate.copy(), candidate, 'latest.json')
        with self.assertRaises(ValueError):
            p.check_current({'versionCode': 124}, candidate, 'latest.json')
        with self.assertRaises(ValueError):
            p.check_current({'versionCode': 123, 'versionName': '4.99', 'sha256': 'b'}, candidate, 'latest.json')
