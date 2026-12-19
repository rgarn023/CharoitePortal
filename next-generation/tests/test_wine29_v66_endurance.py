"""Run the actual game loop without Wine. Verify restart, key release and telemetry."""
from pathlib import Path
import shutil
import subprocess
import sys
import tempfile
import unittest

ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT))
import stage_wine29_v66_apk as stage

HOST = (ROOT / "WineActivity.java").read_text()
SOURCE = (ROOT / "charoite-wine/fixtures/x64-ddraw-drift-v66.c").read_text()


class Endurance(unittest.TestCase):
    @unittest.skipUnless(shutil.which("cc"), "host compiler required")
    def test_stuck_fire_freeze_and_rearm(self):
        code = """
#include <assert.h>
#include <string.h>
typedef int BOOL;
typedef unsigned DWORD;
typedef unsigned char BYTE;
enum { WIDTH=640, HEIGHT=410 };
""" + SOURCE[SOURCE.index("enum { LEFT_BIT"):SOURCE.index("static unsigned keyboard")] + """
static void verify(unsigned frame) {
    draw_scene(frame);
    for (int offset=0;offset<=1;offset++) {
        unsigned long long data=0;
        unsigned seconds=0;
        for(int i=0;i<64;i++)
            if(colors[pixels[6+offset][10*i+4+offset]]==0x55f5ec) data|=1ull<<i;
        for(int i=0;i<7;i++)
            if(colors[pixels[34+offset][10*i+562+offset]]==0x55f5ec) seconds|=1<<i;
        assert((data&63)==46 && (data>>62)==phase && ((data>>6)&4095)==frame);
        assert(((data>>18)&31)==held && ((data>>42)&255)==hits && ((data>>50)&1023)==shots);
        assert(seconds==(play_steps>=3600 ? 90 : play_steps/40));
        assert(colors[pixels[py/2*2+offset][px/2*2+offset]]==0xffffff);
        assert((int)((data>>60)&1)==ready && (int)((data>>61)&1)==finished);
    }
}
int main(void) {
    assert(!active && !fault);
    unsigned frame=0;
    for (int i=0;i<120;i++) advance();
    assert(!play_steps && phase==RUNNING);
    for (int i=0;i<1000;i++) {
        held=FIRE_BIT | (i<10 ? RIGHT_BIT : i<20 ? LEFT_BIT : 0);
        advance();
        if(i%2) verify(++frame);
    }
    assert(phase==PAUSED && old_hits && !ready && (held&FIRE_BIT));
    unsigned frozen=tick;
    int x=px,y=py;
    for(int i=0;i<180;i++) { advance(); verify(++frame); }
    assert(phase==PAUSED && shots==old_shots && tick==frozen && x==px && y==py);
    held=0;
    for(int i=0;i<39;i++) advance();
    assert(phase==PAUSED);
    held=LEFT_BIT; advance(); held=0;
    for(int i=0;i<39;i++) advance();
    assert(phase==PAUSED);
    advance();
    assert(phase==RESUMED && tick==frozen && play_steps==1000);
    for(int i=0;i<100;i++) advance();
    assert(hits==old_hits && shots==old_shots);
    for(int i=0;i<2500;i++) {
        held=FIRE_BIT | (i<10 ? LEFT_BIT : i<20 ? RIGHT_BIT : 0);
        assert(!ready);
        advance();
        if(i%2) verify(++frame);
    }
    assert(ready && hits>old_hits && travel>old_travel);
    held=0; finished=1; verify(++frame);
}
"""
        with tempfile.TemporaryDirectory() as tmp:
            exe=Path(tmp)/"endurance"
            subprocess.run(["cc","-std=c11","-Wall","-Werror","-x","c","-","-o",str(exe)],
                           input=code,text=True,check=True,timeout=20)
            subprocess.run([str(exe)],check=True,timeout=15)

    def test_isolated_telemetry(self):
        probe=(ROOT/"CharoiteWine29V28FocusedInfProbe.java").read_text()
        for token in (stage.FIXTURE_SHA,"endurance ? V66_FIXTURE","if (endurance) scratchName = V66_SCRATCH"):
            self.assertIn(token,probe)
        for token in ("android.os.Debug.getPss()", "needFreshTouch=true", "neutralAt>=500",
                      "earlyRate.sample(now)", "lateRate.sample(now)", "late<early*.8",
                      'row.optInt("seconds")==90', 'row.optBoolean("freshMove")',
                      'row.optInt("pauseRelease")&16','elapsed>=90000','(!endurance || recovered)',
                      'wine29-directdraw-v66-report.json'):
            self.assertIn(token,HOST)
        active=(ROOT/"prepare_next.py").read_text().split("// END RETIRED WINE CONTROLS",1)[1]
        self.assertNotIn("openEnduranceTest(this)",active)
        self.assertIn("showDirectDrawV66(portal)",HOST)
        self.assertNotIn("openDriftTest(this)",active)
        with tempfile.TemporaryDirectory() as tmp:
            path=Path(tmp)/"bad.zip"
            path.write_bytes(bytes(31821))
            with self.assertRaisesRegex(ValueError,"artifact"):
                stage.prepare(path,Path(tmp))
