import hashlib
from pathlib import Path
import tempfile
import unittest
from tools import publish_v501 as p

class Publish501Test(unittest.TestCase):
    def test_manifest_identity(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            (root / 'RYZOD-v5.01.apk').write_bytes(b'direct')
            (root / 'RYZOD-v5.01-FireTV.apk').write_bytes(b'fire')
            m = p.build_manifest(root)
            self.assertEqual(m['versionCode'], 125)
            self.assertEqual(m['versionName'], '5.01')
            self.assertTrue(m['downloadUrl'].endswith('/v5.01/RYZOD-v5.01.apk'))
            self.assertTrue(m['downloadUrlTv'].endswith('/v5.01/RYZOD-v5.01-FireTV.apk'))
            self.assertEqual(m['sha256'], hashlib.sha256(b'direct').hexdigest())
            self.assertEqual(m['sha256Tv'], hashlib.sha256(b'fire').hexdigest())
    def test_monotonic_and_equal_version_guard(self):
        candidate = {'versionCode': 125, 'versionName': '5.01', 'sha256': 'a'}
        p.check_current({'versionCode': 124}, candidate, 'latest.json')
        p.check_current(candidate.copy(), candidate, 'latest.json')
        with self.assertRaises(ValueError):
            p.check_current({'versionCode': 126}, candidate, 'latest.json')
        with self.assertRaises(ValueError):
            p.check_current({'versionCode': 125, 'versionName': '5.01', 'sha256': 'b'}, candidate, 'latest.json')
