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
        gate = HOST[HOST.index("    private static final class ReturnCycle"):HOST.index("    private ReturnCycle cycle")]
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
        check(c.stop(120,2) && !c.stop(121,3));
        check(!c.unbind(121,true));
        c.hidden=true;
        check(!c.bind(121,true) && !c.unbind(121,false));
        check(c.unbind(122,true) && !c.unbind(123,true));
        check(!c.bind(125,true));
        check(!c.resume(119) && c.resume(5120) && !c.resume(5130));
        check(!c.ready(5121,3,true,true));
        check(!c.bind(5119,true) && !c.bind(5121,false));
        check(c.bind(5122,true) && !c.bind(5123,true));
        check(!c.ready(5200,2,true,true));
        check(!c.ready(5201,3,false,true));
        check(!c.ready(5202,4,true,false));
        check(c.fresh<0);
        check(!c.ready(5203,5,true,true));
        check(!c.ready(5702,6,true,true));
        check(!c.ready(5703,5,true,true));
        check(c.ready(5703,7,true,true));
        check(c.freshSerial==5);
        check(!c.canRepeat(24,1,3,48,true,true,true));
        c.running=c.signalSent=true;
        check(!c.canRepeat(23,1,3,48,true,true,true));
        check(!c.canRepeat(24,0,3,48,true,true,true));
        check(!c.canRepeat(24,1,3,48,true,false,true));
        check(c.canRepeat(24,1,3,48,true,true,true));
        ReturnCycle second=new ReturnCycle();
        check(!second.ready(5800,9,true,true) && second.fresh<0 && !second.signalSent);
        check(ReturnCycle.replacementVerified(true,1,1,c.stopped,c.lostAt,c.resumed,c.boundAt,c.fresh));
        check(!ReturnCycle.replacementVerified(false,1,1,120,122,5120,5122,5203));
        check(!ReturnCycle.replacementVerified(true,2,1,120,122,5120,5122,5203));
        check(!ReturnCycle.replacementVerified(true,1,1,120,122,5120,5122,5121));
        check(!ReturnCycle.replacementVerified(true,1,1,120,122,5120,5119,5203));
        for(String route:new String[]{"onPause","touch cancel"}) {
            check(ReturnCycle.verified(18,18,90,100,101,120,5120,2,5,route));
            check(!ReturnCycle.verified(2,2,90,100,101,120,5120,2,5,route));
            check(!ReturnCycle.verified(18,16,90,100,101,120,5120,2,5,route));
            check(!ReturnCycle.verified(18,18,90,102,101,120,5120,2,5,route));
            check(!ReturnCycle.verified(18,18,90,100,101,120,900,2,5,route));
            check(!ReturnCycle.verified(18,18,90,100,101,120,5120,5,5,route));
        }
        check(!ReturnCycle.verified(18,18,90,100,101,120,5120,2,5,"none"));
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
        fixture=(ROOT/"charoite-wine/fixtures/x64-ddraw-drift-v76.c").read_text()
        for name in ("v76-pause","v76-hidden","v76-return","v76-ready"):
            self.assertIn(name,fixture)
            self.assertIn(name+'-2',fixture)
            self.assertIn('markCycle("'+name+'")',HOST)
        self.assertIn("returned_seen && neutral_steps>=40",fixture)
        self.assertIn("data=53ull",fixture)
        self.assertIn("directDrawV76 ? 53",HOST)
        self.assertIn("result==250 ? 254",fixture)
        self.assertIn("expected=254;",HOST)
        self.assertIn("&& lifecycleOK",HOST)

    def test_live_is_separate(self):
        probe=(ROOT/'CharoiteWine29V28FocusedInfProbe.java').read_text()
        for source in (HOST,probe):
            self.assertIn('"charoite-next-wine29-directdraw-v76"',source)
        self.assertIn('V71_FIRST="charoite-next-wine29-directdraw-v71"',HOST)
        self.assertIn('wine29-directdraw-v71-retry-report.json',HOST)
        self.assertIn('wine29-directdraw-v71-report.json',HOST)
        self.assertIn('first ? V71_FIRST : V71_SCRATCH',HOST)
        self.assertIn('original ? v71FirstCheckpoint(portal) : v71Checkpoint(portal)',HOST)
        self.assertIn('wine29-directdraw-v75-report.json',HOST)
        self.assertIn('wine29-directdraw-v72-report.json',HOST)
        self.assertIn('!releaseDriftKeys() || !markCycle("v76-pause")',HOST)
        self.assertIn('wine29-directdraw-v72-retry-report.json',HOST)
        self.assertIn('original ? v72Original(portal) : v72Checkpoint(portal)',HOST)
        self.assertIn('first ? V72_FIRST : V72_SCRATCH',HOST)
        self.assertIn('wine29-directdraw-v73-report.json',HOST)
        self.assertIn('moveTaskToBack(true)',HOST)
        self.assertIn('releaseForBackground("touch cancel")',HOST)
        self.assertIn('releaseForBackground("onPause")',HOST)
        self.assertIn('(echo & driftMask & 16)!=0',HOST)
        self.assertIn('lifecycleOK &= ReturnCycle.verified',HOST)
        self.assertIn('directdraw-v76-native.log',probe)
        self.assertIn('readV73(portal)',HOST)
        self.assertIn('lifecycleOK &= replaced',HOST)

    def test_combined_report(self):
        self.assertIn('readV74(portal)',HOST)
        self.assertIn('wine29-directdraw-v74-report.json',HOST)
        self.assertIn('lifecycleOK &= ReturnCycle.replacementVerified',HOST)
        self.assertIn('texture!=replacementTexture',HOST)
        self.assertIn('desktop.removeView(keysView)',HOST)
        self.assertIn('desktop.addView(keysView,',HOST)

    def test_second_cycle(self):
        self.assertIn('wine29-directdraw-v76-report.json',HOST)
        self.assertIn('readV75(portal)',HOST)
        self.assertIn('pending==cycle && !pending.running',HOST)
        self.assertIn('if (firstRecovery!=null) name+="-2"',HOST)
        self.assertIn('lifecycleOK &= verified',HOST)
        fixture=(ROOT/'charoite-wine/fixtures/x64-ddraw-drift-v76.c').read_text()
        self.assertIn('pauses!=2 || restarts!=2',fixture)
        self.assertIn('ready=restarts==2',fixture)
        self.assertIn('hidden_seen=returned_seen=FALSE',fixture)
