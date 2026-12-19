"""DirectDraw v54 replacement, isolation and publication checks."""
from pathlib import Path
import sys
import tempfile
import unittest

ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(ROOT / "next-generation"))
import stage_wine29_v54_apk as stage


class V54Contract(unittest.TestCase):
    def test_reject_existing_and_invalid(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            archive = root / "audit.zip"
            archive.write_bytes(bytes(420672))
            dest = root / "wine29-v54-directdraw"
            patch = root / "wine.patch"
            with self.assertRaisesRegex(ValueError, "Wrong v54 archive"):
                stage.prepare(archive, root, patch)
            self.assertFalse(dest.exists())
            dest.mkdir()
            with self.assertRaisesRegex(ValueError, "existing"):
                stage.prepare(archive, root, patch)
            self.assertFalse(patch.exists())

    def test_only_ddraw_changes(self):
        probe = (ROOT / "next-generation/CharoiteWine29V28FocusedInfProbe.java").read_text()
        self.assertIn(stage.DLL_SHA, probe)
        self.assertIn("if (patched) scratchName = V54_SCRATCH", probe)
        section = probe.split("private static void stageDirectDrawV54", 1)[1].split("private static void stageX64Emulator", 1)[0]
        for token in ("V54_SCRATCH", "i == 0 ? readDirectDrawV54(context) : readDirectDrawV49(context, i)",
                      "readDirectDrawV53(context), child(host, V53_FIXTURE), V53_FIXTURE_SHA"):
            self.assertIn(token, section)
        self.assertNotIn("V53_SCRATCH", section)

    def test_report_and_release(self):
        host = (ROOT / "next-generation/WineActivity.java").read_text()
        section = host.split("private static final String V54_SCRATCH", 1)[1].split("private static final String V53_SCRATCH", 1)[0]
        for gate in ("wine29-directdraw-v54-report.json", "directDrawV54Consumed(portal)",
                     'setPositiveButton("Run once"', 'exit.getStatus() == 150',
                     'exit.getPid() != row.getInt("pid")', 'exit.getTimestamp() < row.getLong("timestamp")',
                     '"fixture".equals(phase) && normal150 && marker'):
            self.assertIn(gate, section)
        workflow = (ROOT / ".github/workflows/charoite-next.yml").read_text()
        for gate in ("17289261890/zip", "Verify packaged v54 DirectDraw asset bytes",
                     stage.PATCH_SHA, "legal-bundle/v54-indexed-rgb.patch"):
            self.assertIn(gate, workflow)
