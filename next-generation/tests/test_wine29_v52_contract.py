"""V52 independent primary/Android evidence and pinned package contracts."""
import json
import pathlib
import sys
import tempfile
import unittest
from unittest.mock import patch
from zipfile import ZipFile

ROOT = pathlib.Path(__file__).resolve().parents[2]
sys.path.insert(0, str(ROOT / "next-generation"))
import stage_wine29_v52_apk as stage
import stage_wine29_v49_apk as v49

PROBE = (ROOT / "next-generation/CharoiteWine29V28FocusedInfProbe.java").read_text()
HOST = (ROOT / "next-generation/WineActivity.java").read_text()
FIXTURE = (ROOT / "next-generation/charoite-wine/fixtures/x64-ddraw-palette-v52.c").read_text()
PREPARE = (ROOT / "next-generation/prepare_next.py").read_text()
WORKFLOW = (ROOT / ".github/workflows/charoite-next.yml").read_text()

class V52Contract(unittest.TestCase):
    def test_scratch_and_consent(self):
        self.assertIn("charoite-next-wine29-directdraw-v52", PROBE)
        self.assertIn("if (palette) scratchName = V52_SCRATCH;", PROBE)
        self.assertIn("if (!newScratch.mkdir())", PROBE)
        section = PROBE.split("private static void stageDirectDrawV52",1)[1].split("private static void stageX64Emulator",1)[0]
        self.assertIn("V52_SCRATCH", section)
        self.assertIn("readDirectDrawV49(context, i)", section)
        self.assertNotIn("V49_SCRATCH", section)
        self.assertIn(stage.FIXTURE_SHA, PROBE)
        self.assertIn("wine29-directdraw-v52-report.json", HOST)
        consent = HOST.split("public static void launchDirectDrawV52",1)[1].split("private static String directDrawV52Log",1)[0]
        self.assertLess(consent.index('setPositiveButton("Run once"'), consent.index("startActivity"))
        self.assertIn('if (directDrawV52Consumed(portal))', consent)
        self.assertIn("Run / copy DirectDraw v52 test", PREPARE)

    def test_offscreen_report_and_isolated_exit(self):
        report = HOST.split("public static void showDirectDrawV52",1)[1].split("private static final String V50_SCRATCH",1)[0]
        for gate in ['exit.getStatus() == 130','exit.getPid() != row.getInt("pid")',
                     'exit.getTimestamp() < row.getLong("timestamp")',
                     '"fixture".equals(phase) && normal130 && marker',
                     'No GPU, RGB conversion, Android presentation or gameplay claim.']:
            self.assertIn(gate,report)
        self.assertNotIn('getBitmap',report)
        self.assertIn("if (directDrawV52) {",HOST)
        self.assertIn('directDrawV49 || directDrawV50 || directDrawV51 || !"com.charoitx"',HOST)
        self.assertIn('if (!directDrawV49 && !directDrawV52) samplePostedFrame',HOST)
        self.assertIn('if (palette && (!directDraw || primary || sprite))',PROBE)
        self.assertIn('directdraw-v52-native.log',PROBE)
        self.assertIn('Verify packaged v52 DirectDraw asset bytes',WORKFLOW)
        self.assertIn('DDSCAPS_SYSTEMMEMORY',FIXTURE)
        self.assertNotIn('DDSCAPS_PRIMARYSURFACE',FIXTURE)

    def test_packaging_tamper_and_no_overwrite(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = pathlib.Path(tmp)
            old = root / "wine29-v49-directdraw"
            old.mkdir()
            for n in v49.FILES:
                (old/n).write_bytes(n.encode())
            files = {n:(len(n.encode()),v49.sha(n.encode())) for n in v49.FILES}
            raw = b"v52 fixture"
            digest = v49.sha(raw)
            report = {**stage.EXPECTED, "fixture": {"name":stage.FIXTURE,"bytes":len(raw),"sha256":digest},
                      "delay_unresolved":[{}]*21,"dynamic_fixture_entry":{"reason":None}}
            archive = root/"input.zip"
            with ZipFile(archive,"w") as z:
                z.writestr(stage.FIXTURE,raw)
                z.writestr("symbols.json",json.dumps(report))
            with patch.object(v49,"FILES",files), patch.multiple(stage,ARCHIVE_SHA=v49.sha(archive.read_bytes()),FIXTURE_SHA=digest,FIXTURE_SIZE=len(raw)):
                provider = old/"ddraw.dll"
                provider.write_bytes(b"tampered")
                with self.assertRaises(ValueError): stage.prepare(archive,root)
                self.assertFalse((root/"wine29-v52-directdraw").exists())
                provider.write_bytes(b"ddraw.dll")
                stage.prepare(archive,root)
                self.assertEqual((root/"wine29-v52-directdraw"/stage.FIXTURE).read_bytes(),raw)
                with self.assertRaises(ValueError): stage.prepare(archive,root)
                for n in files:
                    self.assertEqual((old/n).read_bytes(),n.encode())

if __name__ == "__main__":
    unittest.main()
