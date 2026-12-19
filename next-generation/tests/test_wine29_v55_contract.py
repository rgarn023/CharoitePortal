"""Palette presentation must pass both device and Windows checks."""
from pathlib import Path
import re
import sys
import tempfile
import unittest

ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT))
import stage_wine29_v55_apk as stage

HOST = (ROOT / "WineActivity.java").read_text()
PROBE = (ROOT / "CharoiteWine29V28FocusedInfProbe.java").read_text()
C = (ROOT / "charoite-wine/fixtures/x64-ddraw-presentation-v55.c").read_text()


class Presentation(unittest.TestCase):
    def test_order_and_identity(self):
        sampler = HOST.split("private void sampleV55Frame",1)[1].split("// V51 evidence",1)[0]
        for gate in ("v55Hwnd != hwnd", "v55View != view", "hwnd == desktopHwnd",
                     'row.getInt("pid") != android.os.Process.myPid()', 'row.getInt("frames") != v55Frames',
                     "v55Frames == 0 ? 1 : 2", "v55Frames == 0 ? 2 : 1"):
            self.assertIn(gate, sampler)
        points = re.findall(r'v51Sample\(sample, (\d+), (\d+), (\w+)\)', sampler)
        self.assertEqual(len(points), 8)
        for x,y,role in points:
            for dx in (0,1):
                for dy in (0,1):
                    u,v = (int(x)+dx)*10, (int(y)+dy)*410/64
                    expected = "0" if u < 60 or u >= 580 or v < 50 or v >= 360 or 300 <= u < 340 else "left" if u < 320 else "right"
                    self.assertEqual(role,expected)
        report = HOST.split("public static void showDirectDrawV55",1)[1].split("public static void launchCheck",1)[0]
        for gate in ("exit.getStatus() == 160", 'exit.getPid() != row.getInt("pid")',
                     'exit.getTimestamp() < row.getLong("timestamp")', '"fixture".equals(phase) && normal160 && marker',
                     'windowsVerified && frames == 2 && row.getInt("hwnd") != 0'):
            self.assertIn(gate,report)

    def test_primary_and_palette(self):
        self.assertIn("DDSCAPS_PRIMARYSURFACE", C)
        self.assertEqual(C.count("indices(src, TRUE)"), 1)
        for gate in ("IDirectDrawPalette_SetEntries", "check_rgb(canvas,0)", "indices(src,FALSE)",
                     "Blt(canvas, &from, src", "Blt(primary, &to, canvas", "client_ok && screen_ok"):
            self.assertIn(gate,C)
        self.assertIn(stage.FIXTURE_SHA,PROBE)
        self.assertIn("if (presentation) scratchName = V55_SCRATCH",PROBE)
        self.assertIn("presentation ? V55_FIXTURE",PROBE)
        self.assertIn("wine29-directdraw-v55-report.json",HOST)
        self.assertIn("!org.winehq.wine.WineActivity.v55Consumed(this)", (ROOT / "prepare_next.py").read_text())

    def test_reject_modified_or_existing(self):
        with tempfile.TemporaryDirectory() as tmp:
            assets = Path(tmp)
            archive = assets / "bad.zip"
            archive.write_bytes(bytes(28372))
            with self.assertRaisesRegex(ValueError,"artifact"):
                stage.prepare(archive,assets)
            (assets / "wine29-v55-directdraw").mkdir()
            with self.assertRaisesRegex(ValueError,"existing"):
                stage.prepare(archive,assets)
