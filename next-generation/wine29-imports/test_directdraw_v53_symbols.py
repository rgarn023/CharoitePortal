import hashlib
import tempfile
import unittest
from pathlib import Path
from unittest.mock import patch
from zipfile import ZipFile
import directdraw_v53_symbols as v53

class V53FixtureAudit(unittest.TestCase):
    def test_exact_archive_and_manifest(self):
        with tempfile.TemporaryDirectory() as tmp:
            archive = Path(tmp) / "fixture.zip"
            raw = b"fixture"
            with ZipFile(archive, "w") as z:
                z.writestr(v53.FIXTURE, raw)
                z.writestr("fixture.sha256", hashlib.sha256(raw).hexdigest() + "  " + v53.FIXTURE + "\n")
                z.writestr("fixture-pe.txt", "AMD64")
            with patch.object(v53, "FIXTURE_ZIP", hashlib.sha256(archive.read_bytes()).hexdigest()):
                self.assertEqual(v53.read_fixture(archive), raw)
            with self.assertRaises(ValueError):
                v53.read_fixture(archive)

    def test_bad_inner_manifest(self):
        with tempfile.TemporaryDirectory() as tmp:
            archive = Path(tmp) / "fixture.zip"
            with ZipFile(archive, "w") as z:
                z.writestr(v53.FIXTURE, b"fixture")
                z.writestr("fixture.sha256", "wrong")
                z.writestr("fixture-pe.txt", "AMD64")
            with patch.object(v53, "FIXTURE_ZIP", hashlib.sha256(archive.read_bytes()).hexdigest()):
                with self.assertRaises(ValueError):
                    v53.read_fixture(archive)
