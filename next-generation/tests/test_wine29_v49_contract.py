"""Source contracts for isolated v49, independent of v48 history."""
import json
import pathlib
import sys
import tempfile
import unittest
from unittest.mock import patch
from zipfile import ZipFile

ROOT = pathlib.Path(__file__).resolve().parents[2]
sys.path.insert(0, str(ROOT / "next-generation"))
import stage_wine29_v49_apk as stage
PROBE = (ROOT / "next-generation/CharoiteWine29V28FocusedInfProbe.java").read_text()
HOST = (ROOT / "next-generation/WineActivity.java").read_text()
PREPARE = (ROOT / "next-generation/prepare_next.py").read_text()
WORKFLOW = (ROOT / ".github/workflows/charoite-next.yml").read_text()


class V49Contract(unittest.TestCase):
    def test_fresh_scratch_and_only_new_fixture(self):
        self.assertIn('if (directDraw) scratchName = V49_SCRATCH;', PROBE)
        self.assertIn('if (!newScratch.mkdir())', PROBE)
        self.assertIn('charoite-next-wine29-directdraw-v49', PROBE)
        self.assertIn('directDraw ? "x64-ddraw-offscreen.exe" : "x64-window.exe"', PROBE)
        self.assertIn('env.put("WINE_D3D_CONFIG", "renderer=no3d")', PROBE)
        self.assertIn('env.put("WINEDLLOVERRIDES", "ddraw,wined3d,opengl32=b")', PROBE)
        self.assertIn('index == 4 ? 512 * 1024', PROBE)
        for _, digest in stage.FILES.values():
            self.assertIn(digest, PROBE)

    def test_explicit_consent_report_and_preservation(self):
        segment = HOST.split("public static void launchDirectDrawV49",1)[1].split("private static String directDrawLog",1)[0]
        self.assertIn('setPositiveButton("Run once"', segment)
        self.assertLess(segment.index('setPositiveButton("Run once"'), segment.index('startActivity'))
        self.assertIn('if (directDrawConsumed(portal))', segment)
        self.assertIn('if (directDrawV49) return;', HOST)
        self.assertIn('wine29-directdraw-v49-report.json', HOST)
        self.assertIn('exit.getPid() != row.getInt("pid")', HOST)
        self.assertIn('exit.getTimestamp() < row.getLong("timestamp")', HOST)
        self.assertIn('exit.getStatus() == 88', HOST)
        self.assertIn('if ("fixture".equals(phase) && normal88 && marker)', HOST)
        self.assertIn('Run / copy DirectDraw v49 test', PREPARE)
        self.assertIn('Verify packaged v49 DirectDraw asset bytes', WORKFLOW)

    def test_stage_pinned_archive_and_no_overwrite(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = pathlib.Path(tmp)
            assets = root / "assets"; assets.mkdir()
            (assets / "wine29-java-host").mkdir()
            (assets / "wine29-java-host/SHA256SUMS").write_text("host fixture")
            data = {n: n.encode() for n in stage.FILES}
            files = {n: (len(raw), stage.sha(raw)) for n,raw in data.items()}
            manifest = {**stage.EXPECTED, "files": {n: {"bytes": size, "sha256": digest} for n,(size,digest) in files.items()}}
            archive = root / "input.zip"
            with ZipFile(archive,"w") as z:
                for name, raw in data.items(): z.writestr(name,raw)
                z.writestr("manifest.json",json.dumps(manifest))
            with patch.multiple(stage, ARCHIVE_SHA=stage.sha(archive.read_bytes()), FILES=files):
                stage.prepare(archive,assets)
                for name, raw in data.items():
                    self.assertEqual((assets / "wine29-v49-directdraw" / name).read_bytes(),raw)
                with self.assertRaises(ValueError): stage.prepare(archive,assets)


if __name__ == "__main__":
    unittest.main()
