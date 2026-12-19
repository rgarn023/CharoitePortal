"""Pure host-side v51 coordinate-model and DirectDraw source contract tests.
Never compile or run the Windows fixture here; only extract two pure functions.
"""
from pathlib import Path
import subprocess
import tempfile
import unittest

ROOT = Path(__file__).resolve().parents[2]
SOURCE = (ROOT / "next-generation/charoite-wine/fixtures/x64-ddraw-sprite-v51.c").read_text()
WORKFLOW = (ROOT / ".github/workflows/wine29-directdraw-v51-fixture.yml").read_text()

class V51SpriteContract(unittest.TestCase):
    def test_sprite_composition_model(self):
        constants = SOURCE.split("enum { WIDTH",1)[1].split("typedef HRESULT",1)[0]
        funcs = SOURCE.split("static DWORD sprite_pixel",1)[1].split("static LRESULT",1)[0]
        code = "#include <stdint.h>\n#include <assert.h>\ntypedef uint32_t DWORD;\n"
        code += "enum { WIDTH" + constants + "static DWORD sprite_pixel" + funcs
        code += r"""
int main(void) {
    unsigned counts[3] = {0};
    for (unsigned y=0;y<HEIGHT;y++)
        for(unsigned x=0;x<WIDTH;x++) {
            DWORD a=color_at(0,x,y), b=color_at(1,x,y);
            assert(a==BASE_RGB || a==LEFT_RGB || a==RIGHT_RGB);
            assert(b==BASE_RGB || b==LEFT_RGB || b==RIGHT_RGB);
            if(a==LEFT_RGB) counts[0]++;
            if(a==RIGHT_RGB) counts[1]++;
            if(b!=BASE_RGB) counts[2]++;
            if(a!=BASE_RGB) assert(b==BASE_RGB);
        }
    assert(counts[0]==5120 && counts[1]==5120 && counts[2]==10240);
    assert(color_at(0,140,140)==LEFT_RGB);
    assert(color_at(0,220,140)==RIGHT_RGB);
    assert(color_at(0,180,160)==BASE_RGB);
    assert(color_at(0,104,104)==BASE_RGB);
    assert(color_at(1,400,260)==LEFT_RGB);
    assert(color_at(1,480,260)==RIGHT_RGB);
    assert(color_at(1,440,280)==BASE_RGB);
    assert(color_at(1,364,224)==BASE_RGB);
    assert(color_at(1,140,140)==BASE_RGB && color_at(0,400,260)==BASE_RGB);
    return 0;
}
"""
        with tempfile.TemporaryDirectory() as temp:
            p = Path(temp)
            (p/"model.c").write_text(code)
            subprocess.run(["cc","-std=c11","-Wall","-Wextra","-Werror",str(p/"model.c"),"-o",str(p/"model")],check=True)
            subprocess.run([str(p/"model")],check=True,timeout=5)

    def test_distinct_directdraw_operations_and_readbacks(self):
        for gate in ["IDirectDrawSurface7_Blt(scaled, &large, src, &small",
                     "surface_pixels(scaled, 2*SPRITE_W, 2*SPRITE_H, 1, 0)",
                     "DDBLT_COLORFILL | DDBLT_WAIT",
                     "surface_pixels(canvas, WIDTH, HEIGHT, 2, frame)",
                     "IDirectDrawSurface7_SetColorKey(scaled, DDCKEY_SRCBLT",
                     "DDBLT_KEYSRC | DDBLT_WAIT",
                     "surface_pixels(canvas, WIDTH, HEIGHT, 3, frame)",
                     "IDirectDrawSurface7_Blt(primary, &to, canvas",
                     "both = client_ok && screen_ok", "return 111"]:
            self.assertIn(gate,SOURCE)
        for forbidden in ["BitBlt(", "StretchBlt(", "SetPixel(", "FillRect(", "StretchDIBits("]:
            self.assertNotIn(forbidden,SOURCE)
        self.assertIn("WINE29_V51_AMD64_COMPILE_ONLY=PASS",WORKFLOW)
        self.assertNotIn("wine ", WORKFLOW.lower())

if __name__ == "__main__":
    unittest.main()
