"""Exercise the motion fixture and Android sampling coordinates without Wine."""
from pathlib import Path
import shutil
import subprocess
import sys
import tempfile
import unittest

ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT))
import stage_wine29_v56_apk as stage

HOST = (ROOT / "WineActivity.java").read_text()
PROBE = (ROOT / "CharoiteWine29V28FocusedInfProbe.java").read_text()
SOURCE = (ROOT / "charoite-wine/fixtures/x64-ddraw-motion-v56.c").read_text()


class Motion(unittest.TestCase):
    @unittest.skipUnless(shutil.which("cc"), "host C compiler required")
    def test_actual_color_and_sampler_logic(self):
        # Translate the integer-only Java loop into C with a simulated bitmap.
        loop = HOST.split("private static int motionPosition(Bitmap image) {", 1)[1].split("\n    }", 1)[0]
        loop = loop.replace("image.getPixel(x, y)", "pixel(image, x, y)")
        code = """
#include <assert.h>
typedef unsigned char BYTE;
typedef unsigned DWORD;
typedef int LONG;
typedef struct { LONG x, y; } POINT;
""" + SOURCE[SOURCE.index("#define BASE_RGB"):SOURCE.index("typedef HRESULT")] + SOURCE[
            SOURCE.index("enum { FRAMES"):SOURCE.index("static LRESULT")] + """
static int stale, wrong, offset;
static DWORD pixel(int image, int x, int y) {
    DWORD c = color_at(image, x*2+offset, y*2+offset);
    if (stale && c == BASE_RGB) c = color_at((image+47)%48, x*2+offset, y*2+offset);
    if (wrong && c == LEFT_RGB) c = RIGHT_RGB;
    return c;
}
static int frameColor(DWORD c, int r, int g, int b) {
    return c == (DWORD)((r<<16)|(g<<8)|b);
}
static int v51Sample(int image, int x, int y, int expected) {
    return pixel(image,x,y) == (expected == 1 ? LEFT_RGB : expected == 2 ? RIGHT_RGB : BASE_RGB);
}
static int decode(int image) {
""" + loop + """
}
int main(void) {
    assert(FRAMES == 48);
    for (offset=0; offset<2; ++offset) for (int step=0; step<48; ++step) {
        stale=wrong=0;
        assert(decode(step)==step);
        wrong=1;
        assert(decode(step)==-1);
        wrong=0; stale=1;
        assert(decode(step)==-1);
    }
}
"""
        with tempfile.TemporaryDirectory() as tmp:
            exe = Path(tmp) / "motion"
            subprocess.run(["cc", "-std=c11", "-Wall", "-Werror", "-x", "c", "-", "-o", str(exe)],
                           input=code, text=True, check=True, timeout=20)
            subprocess.run([str(exe)], check=True, timeout=10)

    def test_proof_and_isolation(self):
        for token in ("v56Consumed(this)", "openIndexedMotion(this)"):
            archive, active = (ROOT / "prepare_next.py").read_text().split("// END RETIRED WINE CONTROLS",1)
            self.assertIn(token, archive)
            self.assertNotIn(token, active)
        for token in ("motionView != view", "motionHwnd != hwnd", "step == motionLast", "step < motionLast",
                      "Long.bitCount(updated)", "normal170 && marker", "frames == 48 && mask == (1L << 48) - 1",
                      "reversed == 0 && unmatched == 0", "wine29-directdraw-v56-report.json"):
            self.assertIn(token, HOST)
        for token in (stage.FIXTURE_SHA, "motion ? V56_FIXTURE", "if (motion) scratchName = V56_SCRATCH",
                      "motion ? V56_SCRATCH : presentation ? V55_SCRATCH"):
            self.assertIn(token, PROBE)

    def test_tamper_and_overwrite(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            archive = root / "archive.zip"
            archive.write_bytes(bytes(28671))
            with self.assertRaisesRegex(ValueError, "artifact"):
                stage.prepare(archive, root)
            (root / "wine29-v56-directdraw").mkdir()
            with self.assertRaisesRegex(ValueError, "existing"):
                stage.prepare(archive, root)
