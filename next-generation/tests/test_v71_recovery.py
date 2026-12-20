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
        check(!c.resume(100));
        check(!c.ready(101,1,true,true));
        check(c.stop(120,2));
        check(!c.stop(121,3));
        check(!c.ready(130,4,true,true));
        check(!c.resume(119));
        check(c.resume(5120));
        check(!c.resume(5130));
        check(!c.ready(5200,2,true,true));
        check(!c.ready(5201,3,false,true));
        check(!c.ready(5202,4,true,false));
        check(c.fresh<0);
        check(!c.ready(5203,5,true,true));
        check(!c.ready(5702,6,true,true));
        check(!c.ready(5703,5,true,true));
        check(c.ready(5703,7,true,true));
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
        fixture=(ROOT/"charoite-wine/fixtures/x64-ddraw-drift-v71.c").read_text()
        for name in ("v71-hidden","v71-return","v71-ready"):
            self.assertIn(name,fixture)
            self.assertIn('markCycle("'+name+'")',HOST)
        self.assertIn("returned_seen && neutral_steps>=40",fixture)
        self.assertIn("data=51ull",fixture)
        self.assertIn("directDrawV71 ? 51",HOST)
        self.assertIn("result==250 ? 254",fixture)
        self.assertIn("expected=254;",HOST)
        self.assertIn("&& lifecycleOK",HOST)
