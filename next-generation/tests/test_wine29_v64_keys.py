"""Cross-check real Windows key transitions and indexed frames against Android predicates."""
from pathlib import Path
import shutil
import subprocess
import sys
import tempfile
import unittest

ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT))
import stage_wine29_v64_apk as stage

HOST = (ROOT / "WineActivity.java").read_text()
SOURCE = (ROOT / "charoite-wine/fixtures/x64-ddraw-keys-v64.c").read_text()


class Keys(unittest.TestCase):
    @unittest.skipUnless(shutil.which("cc"), "host compiler required")
    def test_transitions_and_actual_images(self):
        scene = HOST.split("private static boolean switchScene(Bitmap image, int step) {",1)[1].split("\n    }",1)[0]
        code = """
#include <assert.h>
#include <stdbool.h>
typedef unsigned char BYTE;
typedef unsigned DWORD, UINT, WPARAM;
typedef int BOOL;
enum { WM_KILLFOCUS, WM_CANCELMODE, WM_KEYDOWN, WM_KEYUP };
""" + SOURCE[SOURCE.index("enum { WIDTH"):SOURCE.index("typedef HRESULT")] + SOURCE[
            SOURCE.index("enum { IDLE"):SOURCE.index("static LRESULT")] + """
static int offset;
static DWORD pixel(int image,int x,int y) {return color_at(image,x*2+offset,y*2+offset);}
static int frameColor(DWORD c,int r,int g,int b) {return c==(DWORD)((r<<16)|(g<<8)|b);}
static int v51Sample(int image,int x,int y,int c) {
    return pixel(image,x,y)==(c==1?LEFT_RGB:c==2?RIGHT_RGB:BASE_RGB);
}
static int matches(int image,int step) {
""" + scene.replace("image.getPixel(", "pixel(image,") + """
}
int main(void) {
    for (offset=0;offset<=1;offset++)
        for (int frame=0;frame<7;frame++)
            for (int step=0;step<7;step++) assert(matches(frame,step)==(frame==step));
    key_event(WM_KEYDOWN,'Z',0,0,1,0);
    assert(requested==IDLE);
    active=1;
    key_event(WM_KEYDOWN,'Z',0,0,1,0);
    key_event(WM_KEYDOWN,'Z',1,0,1,0);
    assert(requested==ARMED && !fault);
    key_event(WM_KEYDOWN,'D',0,1,1,0);
    assert(requested==MOVING_RIGHT && !fault);
    key_event(WM_KEYUP,'D',0,0,1,0);
    assert(requested==AFTER_RIGHT && !fault);
    key_event(WM_KEYDOWN,'A',0,0,1,1);
    assert(requested==MOVING_LEFT && !fault);
    key_event(WM_KEYUP,'A',0,0,1,0);
    assert(requested==AFTER_LEFT && !fault);
    key_event(WM_KEYUP,'Z',0,0,0,0);
    assert(requested==STOP && !fault);
    key_event(WM_KEYDOWN,'Z',0,0,1,0);
    assert(fault==221);
    fault=0; requested=AFTER_RIGHT;
    key_event(WM_KEYDOWN,'A',0,0,0,1);
    assert(fault==219);
    fault=0;
    key_event(WM_KEYUP,'Z',0,0,0,0);
    assert(fault==218);
    fault=0; requested=AFTER_LEFT;
    key_event(WM_KEYUP,'Z',0,0,0,1);
    assert(fault==219);
    fault=0;
    key_event(WM_KILLFOCUS,0,0,0,0,0);
    assert(fault==217);
}
"""
        with tempfile.TemporaryDirectory() as tmp:
            exe = Path(tmp) / "keys"
            subprocess.run(["cc","-Wall","-Werror","-std=c11","-x","c","-","-o",str(exe)],
                           input=code, text=True,check=True,timeout=20)
            subprocess.run([str(exe)],check=True,timeout=10)

    def test_interlocks(self):
        for token in ("id != actionId", "id == actionId", "id == directionId",
                      "event.findPointerIndex(actionId)", "keysFrames > keysSent",
                      "sent == 6 && right > 0 && left > 0 && overlap >= right + left && !cancelled && frames == 7",
                      "normal220 && marker", "wine29-directdraw-v64-report.json"):
            self.assertIn(token,HOST)
        for token in ("SendInput", "PostMessage"):
            self.assertNotIn(token,SOURCE)
        probe = (ROOT / "CharoiteWine29V28FocusedInfProbe.java").read_text()
        for token in (stage.FIXTURE_SHA, "switching ? V64_FIXTURE", "if (switching) scratchName = V64_SCRATCH"):
            self.assertIn(token,probe)
        active = (ROOT / "prepare_next.py").read_text().split("// END RETIRED WINE CONTROLS",1)[1]
        self.assertNotIn("openSwitchTest(this)",active)
        self.assertIn("showDirectDrawV64(portal)",HOST)
        self.assertNotIn("openKeysTest(this)",active)
        self.assertNotIn("openDragTest(this)",active)

    def test_pinned_input(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            archive = root / "archive.zip"
            archive.write_bytes(bytes(29343))
            with self.assertRaisesRegex(ValueError, "artifact"):
                stage.prepare(archive, root)
            (root / "wine29-v64-directdraw").mkdir()
            with self.assertRaisesRegex(ValueError, "existing"):
                stage.prepare(archive, root)
