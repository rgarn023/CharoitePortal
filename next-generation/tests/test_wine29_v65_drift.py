"""Exercise the original Crystal Drift simulation without Wine or Android."""
from pathlib import Path
import shutil
import subprocess
import sys
import tempfile
import unittest

ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT))
import stage_wine29_v65_apk as stage

HOST = (ROOT / "WineActivity.java").read_text()
SOURCE = (ROOT / "charoite-wine/fixtures/x64-ddraw-drift-v65.c").read_text()


class CrystalDrift(unittest.TestCase):
    @unittest.skipUnless(shutil.which("cc"), "host compiler required")
    def test_motion_hits_and_texture_bits(self):
        logic = SOURCE[SOURCE.index("enum { LEFT_BIT"):SOURCE.index("static unsigned keyboard")]
        code = """
#include <assert.h>
#include <string.h>
typedef unsigned char BYTE;
typedef unsigned DWORD;
typedef int BOOL;
enum { WIDTH=640, HEIGHT=410 };
""" + logic + """
static void verify(unsigned serial) {
    draw_scene(serial);
    for (int offset=0;offset<2;offset++) {
        unsigned long long d=0;
        for (int i=0;i<64;i++) {
            DWORD c=colors[pixels[6+offset][i*10+4+offset]];
            assert(c==0x55f5ec || c==0x7353c7);
            if (c==0x55f5ec) d |= 1ull<<i;
        }
        assert((d&63)==45 && (d>>62)==2 && ((d>>6)&4095)==serial);
        assert(((d>>18)&31)==held && (int)((d>>23)&1023)==px && (int)((d>>33)&511)==py);
        assert(((d>>42)&255)==hits && ((d>>50)&1023)==shots);
        assert((int)((d>>60)&1)==ready && (int)((d>>61)&1)==finished);
        assert(colors[pixels[py/2*2+offset][px/2*2+offset]]==0xffffff);
        if (ready) assert(colors[pixels[404+offset][616+offset]]==0x23cc96);
    }
}
int main(void) {
    assert(!active && !fault);
    for (int i=0;i<200;i++) advance();
    assert(!hits && !shots && !ready);
    for (int y=-1;y<=1;y++) for (int x=-1;x<=1;x++) {
        px=320; py=300;
        held=(x<0?1:x>0?2:0)|(y<0?4:y>0?8:0);
        advance();
        assert(px==320+x*(x&&y?4:6) && py==300+y*(x&&y?4:6));
    }
    assert(!travel);
    px=320; py=338;
    held=16;
    for (int i=0;i<200;i++) advance();
    assert(hits && !ready && !travel);
    for (int i=1;i<=600;i++) {
        held=i<200 ? 21 : i<400 ? 26 : 0;
        advance();
        assert(px>=26 && px<=613 && py>=174 && py<=376);
        if (i==199) assert(px==26 && py==174);
        if (i==399) assert(px==613 && py==376);
        finished=i==600;
        verify(i);
    }
    assert(ready && shots>=3 && hits<=shots && travel>=48);
}
"""
        with tempfile.TemporaryDirectory() as tmp:
            exe = Path(tmp) / "drift"
            subprocess.run(["cc","-std=c11","-Wall","-Werror","-x","c","-","-o",str(exe)],
                           input=code,text=True,check=True,timeout=20)
            subprocess.run([str(exe)],check=True,timeout=10)

    def test_isolation_and_report(self):
        probe = (ROOT / "CharoiteWine29V28FocusedInfProbe.java").read_text()
        for token in (stage.FIXTURE_SHA, "drift ? V65_FIXTURE", "if (drift) scratchName = V65_SCRATCH"):
            self.assertIn(token,probe)
        for token in ("driftReady && driftDone", "normalExit && marker", "sent>=4 && !cancelled",
                      'row.optBoolean("released")', "response>=0 && shots>=3 && hits>0",
                      "cancelDrift(", "event.findPointerIndex(directionId)", "driftData(image)",
                      "serial<=driftSerial", "wine29-directdraw-v65-report.json"):
            self.assertIn(token,HOST)
        active = (ROOT / "prepare_next.py").read_text().split("// END RETIRED WINE CONTROLS",1)[1]
        self.assertNotIn("openDriftTest(this)",active)
        self.assertIn("showDirectDrawV65(portal)",HOST)
        self.assertNotIn("openSwitchTest(this)",active)
        self.assertIn("expected=endurance ? 240 : 230",HOST)
        self.assertNotIn("SendInput",SOURCE)
        self.assertNotIn("PostMessage",SOURCE)
        with tempfile.TemporaryDirectory() as tmp:
            path = Path(tmp)/"invalid.zip"
            path.write_bytes(bytes(31337))
            with self.assertRaisesRegex(ValueError,"artifact"):
                stage.prepare(path,Path(tmp))
