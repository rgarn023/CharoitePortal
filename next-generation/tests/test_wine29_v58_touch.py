"""Run real v58 Win32 hit logic and matching Android pixel predicates on host."""
from pathlib import Path
import shutil
import subprocess
import sys
import tempfile
import unittest

ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT))
import stage_wine29_v58_apk as stage
HOST = (ROOT / "WineActivity.java").read_text()
PROBE = (ROOT / "CharoiteWine29V28FocusedInfProbe.java").read_text()
SOURCE = (ROOT / "charoite-wine/fixtures/x64-ddraw-touch-v58.c").read_text()


class Touch(unittest.TestCase):
    @unittest.skipUnless(shutil.which("cc"), "host compiler required")
    def test_click_pairs_and_actual_scenes(self):
        scene = HOST.split("private static boolean tapScene(Bitmap image, int step) {", 1)[1].split("\n    }", 1)[0]
        scene = scene.replace("image.getPixel(", "pixel(image,")
        hit = HOST.split("private static boolean insideTarget(int frames, int x, int y) {",1)[1].split("\n    }",1)[0]
        code = """
#include <assert.h>
#include <stdbool.h>
typedef unsigned char BYTE;
typedef unsigned DWORD;
typedef int BOOL;
typedef struct { int x,y; } POINT;
enum { TRUE=1,FALSE=0,WM_CAPTURECHANGED,WM_CANCELMODE,WM_KILLFOCUS,WM_LBUTTONDOWN,WM_LBUTTONUP };
#define LOWORD(v) ((v)&65535)
#define HIWORD(v) ((v)>>16)
""" + SOURCE[SOURCE.index("enum { WIDTH"):SOURCE.index("typedef HRESULT")] + SOURCE[
            SOURCE.index("enum { FRAMES"):SOURCE.index("static LRESULT")] + """
static int dispatch(int message, int x, int y) {
    unsigned lp = ((unsigned)y<<16) | (x&65535);
""" + SOURCE[SOURCE.index("    if (message == WM_CAPTURECHANGED"):SOURCE.index("    if (message == WM_ERASEBKGND")] + """
    return 1;
}
static int inside(int frames,int x,int y) {
""" + hit + """
}
static DWORD pixel(int image,int x,int y) {return color_at(image,x*2,y*2);}
static int frameColor(DWORD c,int r,int g,int b) {return c==(DWORD)((r<<16)|(g<<8)|b);}
static int v51Sample(int image,int x,int y,int c) {
    return pixel(image,x,y)==(c==1?LEFT_RGB:c==2?RIGHT_RGB:BASE_RGB);
}
static int matches(int image,int step) {
""" + scene + """
}
int main(void) {
    for (int i=0;i<3;i++) for(int j=0;j<3;j++) assert(matches(i,j)==(i==j));
    for (active=0;active<2;active++) {
        int x=active?130:510;
        clicked=pressed=FALSE;
        for(int u=-1;u<=640;u++) for(int v=-1;v<=410;v++)
            assert(inside(active+1,u,v)==target(active,u,v));
        dispatch(WM_LBUTTONUP,x,204);
        dispatch(WM_LBUTTONDOWN,640-x,204);
        dispatch(WM_LBUTTONUP,x,204);
        dispatch(WM_LBUTTONDOWN,x,204);
        dispatch(WM_LBUTTONUP,0,0);
        dispatch(WM_LBUTTONDOWN,x,204);
        dispatch(WM_CANCELMODE,0,0);
        dispatch(WM_LBUTTONUP,x,204);
        assert(!clicked);
        dispatch(WM_LBUTTONDOWN,x,204);
        dispatch(WM_CAPTURECHANGED,0,0);
        dispatch(WM_LBUTTONUP,x,204);
        assert(capture_lost && !pressed && !clicked);
        capture_lost=FALSE;
        dispatch(WM_LBUTTONDOWN,x,204);
        assert(!clicked);
        dispatch(WM_LBUTTONUP,x,204);
        assert(clicked && !pressed);
    }
    assert(!target(2,130,204) && !inside(3,130,204));
}
"""
        with tempfile.TemporaryDirectory() as tmp:
            exe = Path(tmp) / "touch"
            subprocess.run(["cc","-Wall","-Werror","-std=c11","-x","c","-","-o",str(exe)],
                           input=code, text=True,check=True,timeout=20)
            subprocess.run([str(exe)],check=True,timeout=10)

    def test_evidence_and_isolation(self):
        for token in ("tapFrames != tapReleases + 1", "tapFrames != tapReleases)",
                      "tapView != view || tapHwnd != hwnd", "tapFrames > 2", "ACTION_CANCEL, 0, 0",
                      "windowsVerified && releases == 2 && frames == 3", "normal190 && marker",
                      "wine29-directdraw-v58-report.json"):
            self.assertIn(token, HOST)
        for token in (stage.FIXTURE_SHA, "touch ? V58_FIXTURE", "if (touch) scratchName = V58_SCRATCH",
                      "touch ? V58_SCRATCH : motion ? V56_SCRATCH"):
            self.assertIn(token, PROBE)
        active = (ROOT / "prepare_next.py").read_text().split("// END RETIRED WINE CONTROLS",1)[1]
        self.assertNotIn("openTouchTest(this)",active)
        self.assertIn("showDirectDrawV58(portal)",HOST)
        self.assertNotIn("openIndexedMotion(this)",active)

    def test_capture_and_diagnostics(self):
        for token in ("SetFocus(window)", "ClipCursor(NULL)", "GetClipCursor(&bounds)", "SetCapture(window)",
                      "GetCapture() != window", "MsgWaitForMultipleObjectsEx", "capture_lost ||",
                      "if (window && GetCapture() == window) ReleaseCapture()"):
            self.assertIn(token, SOURCE)
        self.assertLess(SOURCE.index("SetCapture(window)"), SOURCE.index("result = observe("))
        self.assertIn("downMask == 3 && windowsVerified", HOST)
        for status in (171,172,173,174,175,176,181,182,183,184,185,186,187,188):
            self.assertIn(f"case {status}:",HOST)
        self.assertNotIn("PostMessage",SOURCE)
        self.assertNotIn("SendInput",SOURCE)

    def test_tamper_and_overwrite(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            archive = root / "archive.zip"
            archive.write_bytes(bytes(29560))
            with self.assertRaisesRegex(ValueError, "artifact"):
                stage.prepare(archive, root)
            (root / "wine29-v58-directdraw").mkdir()
            with self.assertRaisesRegex(ValueError, "existing"):
                stage.prepare(archive, root)
