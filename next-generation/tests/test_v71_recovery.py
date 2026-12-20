"""Run the activity's lifecycle gate in isolation without a device."""
from pathlib import Path
import shutil
import subprocess
import tempfile
import unittest

ROOT = Path(__file__).resolve().parents[1]
HOST = (ROOT / "WineActivity.java").read_text()


class BackgroundRecovery(unittest.TestCase):
    @unittest.skipUnless(shutil.which("java"),"Requires Java source launcher")
    def test_gate(self):
        gate = HOST[HOST.index("    private static final class ReturnCycle"):HOST.index("    private final ReturnCycle cycle")]
        source = "class Check {\n" + gate + """
    static void check(boolean ok) { if(!ok) throw new AssertionError(); }
    public static void main(String[] args) {
        ReturnCycle c=new ReturnCycle();
        check(!c.request(80));
        c.observe(2,11,4,true,16);
        check(!c.armed);
        c.observe(2,12,0,true,16);
        check(!c.armed);
        c.observe(2,12,4,true,16);
        check(c.armed && c.request(90) && !c.request(91));
        check(!c.resume(100));
        check(!c.ready(101,1,true,true));
        check(!c.lost(119,2,true));
        c.hidden=true;
        check(!c.lost(119,2,false));
        check(!c.restored(119,true));
        check(c.lost(120,2,true));
        check(!c.lost(121,3,true));
        check(!c.restored(122,false));
        check(!c.stop(121,3));
        check(!c.ready(130,4,true,true));
        check(!c.resume(119));
        check(c.restored(5120,true));
        check(!c.restored(5121,true));
        check(!c.resume(5130));
        check(!c.ready(5200,2,true,true));
        check(!c.ready(5201,3,false,true));
        check(!c.ready(5202,4,true,false));
        check(c.fresh<0);
        check(!c.ready(5203,5,true,true));
        check(!c.ready(5702,6,true,true));
        check(!c.ready(5703,5,true,true));
        check(c.ready(5703,7,true,true));
        check(c.lastSerial==2 && c.freshSerial==5 && c.texturesLost==1 && c.texturesRestored==1);
        c.signalSent=true;
        check(!c.ready(5900,8,true,true));
    }
}
"""
        with tempfile.TemporaryDirectory() as tmp:
            path=Path(tmp)/"Check.java"
            path.write_text(source)
            subprocess.run(["java",str(path)],check=True,timeout=30)

    def test_signal_contract(self):
        fixture=(ROOT/"charoite-wine/fixtures/x64-ddraw-drift-v72.c").read_text()
        for name in ("v72-pause","v72-hidden","v72-return","v72-ready"):
            self.assertIn(name,fixture)
            self.assertIn('markCycle("'+name+'")',HOST)
        self.assertIn("returned_seen && neutral_steps>=40",fixture)
        self.assertIn("data=52ull",fixture)
        self.assertIn("directDrawV73 ? 52",HOST)
        self.assertIn("result==250 ? 254",fixture)
        self.assertIn("expected=254;",HOST)
        self.assertIn("&& lifecycleOK",HOST)

    def test_live_is_separate(self):
        probe=(ROOT/'CharoiteWine29V28FocusedInfProbe.java').read_text()
        for source in (HOST,probe):
            self.assertIn('"charoite-next-wine29-directdraw-v73"',source)
        self.assertIn('V71_FIRST="charoite-next-wine29-directdraw-v71"',HOST)
        self.assertIn('wine29-directdraw-v71-retry-report.json',HOST)
        self.assertIn('wine29-directdraw-v71-report.json',HOST)
        self.assertIn('first ? V71_FIRST : V71_SCRATCH',HOST)
        self.assertIn('original ? v71FirstCheckpoint(portal) : v71Checkpoint(portal)',HOST)
        self.assertIn('texture!=oldGameTexture',HOST)
        self.assertIn('wine29-directdraw-v72-report.json',HOST)
        self.assertIn('!releaseDriftKeys() || !markCycle("v72-pause")',HOST)
        self.assertIn('wine29-directdraw-v72-retry-report.json',HOST)
        self.assertIn('original ? v72Original(portal) : v72Checkpoint(portal)',HOST)
        self.assertIn('first ? V72_FIRST : V72_SCRATCH',HOST)
        self.assertIn('wine29-directdraw-v73-report.json',HOST)
        self.assertIn('desktop.removeView(target)',HOST)
        self.assertIn('desktop.addView(target,',HOST)
        self.assertIn('texture!=newGameTexture',HOST)
        self.assertIn('(echo & driftMask & 16)!=0',HOST)
        self.assertIn('lifecycleOK &= replaced',HOST)
        self.assertNotIn('GO HOME NOW',HOST)
