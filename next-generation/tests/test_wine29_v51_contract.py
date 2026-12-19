"""V51 independent primary/Android evidence and pinned package contracts."""
import json
import pathlib
import sys
import tempfile
import unittest
from unittest.mock import patch
from zipfile import ZipFile

ROOT = pathlib.Path(__file__).resolve().parents[2]
sys.path.insert(0, str(ROOT / "next-generation"))
import stage_wine29_v51_apk as stage
import stage_wine29_v49_apk as v49

PROBE = (ROOT / "next-generation/CharoiteWine29V28FocusedInfProbe.java").read_text()
HOST = (ROOT / "next-generation/WineActivity.java").read_text()
FIXTURE = (ROOT / "next-generation/charoite-wine/fixtures/x64-ddraw-sprite-v51.c").read_text()
PREPARE = (ROOT / "next-generation/prepare_next.py").read_text()
WORKFLOW = (ROOT / ".github/workflows/charoite-next.yml").read_text()

class V51Contract(unittest.TestCase):
    def test_scratch_and_consent(self):
        self.assertIn("charoite-next-wine29-directdraw-v51", PROBE)
        self.assertIn("if (sprite) scratchName = V51_SCRATCH;", PROBE)
        self.assertIn("if (!newScratch.mkdir())", PROBE)
        section = PROBE.split("private static void stageDirectDrawV51",1)[1].split("private static void stageX64Emulator",1)[0]
        self.assertIn("V51_SCRATCH", section)
        self.assertIn("readDirectDrawV49(context, i)", section)
        self.assertNotIn("V49_SCRATCH", section)
        self.assertIn(stage.FIXTURE_SHA, PROBE)
        self.assertIn("wine29-directdraw-v51-report.json", HOST)
        consent = HOST.split("public static void launchDirectDrawV51",1)[1].split("private static String directDrawV51Log",1)[0]
        self.assertLess(consent.index('setPositiveButton("Run once"'), consent.index("startActivity"))
        self.assertIn('if (v51Consumed(portal))', consent)
        self.assertIn("Run / copy DirectDraw v51 test", PREPARE)

    def test_independent_android_texture_and_windows_exit(self):
        self.assertIn("if (directDrawV51) sampleV51Frame(view, hwnd);", HOST)
        sample = HOST.split("private void sampleV51Frame",1)[1].split("private void samplePostedFrame",1)[0]
        for gate in ["hwnd == desktopHwnd", "v51Hwnd != hwnd", "v51View != view",
                     "view.getWidth() != 640", "view.getHeight() != 410",
                     "view.getBitmap(64, 64)", 'row.getInt("frames") != v51Frames',
                     'writeV51(this, row)', 'v51Frames++']:
            self.assertIn(gate,sample)
        self.assertLess(sample.index("writeV51(this, row)"), sample.index("v51Frames++"))
        for sample_gate in ["v51Sample(sample,18,25,0)", "v51Sample(sample,44,43,0)",
                            "v51Sample(sample,14,22,v51Frames == 0 ? 1 : 0)",
                            "v51Sample(sample,40,40,v51Frames == 1 ? 1 : 0)"]:
            self.assertIn(sample_gate,sample)
        for color in ["124,64,192", "239,139,50", "26,175,160"]:
            self.assertIn(color,sample)
        report = HOST.split("public static void showDirectDrawV51",1)[1].split("public static void launchCheck",1)[0]
        for gate in ['exit.getStatus() == 111','exit.getPid() != row.getInt("pid")',
                     'exit.getTimestamp() < row.getLong("timestamp")',
                     '"fixture".equals(phase) && normal111 && marker',
                     'windowsVerified && frames == 2 && row.getInt("hwnd") != 0']:
            self.assertIn(gate,report)
        self.assertIn("DDSCAPS_PRIMARYSURFACE", FIXTURE)
        self.assertIn("IDirectDrawSurface7_Blt(primary",FIXTURE)
        self.assertIn("both = client_ok && screen_ok",FIXTURE)
        self.assertIn("for (unsigned frame = 0; frame < 2; ++frame)",FIXTURE)
        for forbidden in ["BitBlt(", "FillRect(", "SetPixel(", "StretchDIBits("]:
            self.assertNotIn(forbidden,FIXTURE)
        self.assertIn("Verify packaged v51 DirectDraw asset bytes",WORKFLOW)

    def test_packaging_tamper_and_no_overwrite(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = pathlib.Path(tmp)
            old = root / "wine29-v49-directdraw"
            old.mkdir()
            for n in v49.FILES:
                (old/n).write_bytes(n.encode())
            files = {n:(len(n.encode()),v49.sha(n.encode())) for n in v49.FILES}
            raw = b"v51 fixture"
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
                self.assertFalse((root/"wine29-v51-directdraw").exists())
                provider.write_bytes(b"ddraw.dll")
                stage.prepare(archive,root)
                self.assertEqual((root/"wine29-v51-directdraw"/stage.FIXTURE).read_bytes(),raw)
                with self.assertRaises(ValueError): stage.prepare(archive,root)
                for n in files:
                    self.assertEqual((old/n).read_bytes(),n.encode())

if __name__ == "__main__":
    unittest.main()
