"""Host-only palette/index reference model and safety contracts, no Wine."""
from pathlib import Path
import subprocess
import tempfile
import unittest

ROOT = Path(__file__).resolve().parents[2]
SOURCE = (ROOT / "next-generation/charoite-wine/fixtures/x64-ddraw-palette-v52.c").read_text()
WORKFLOW = (ROOT / ".github/workflows/wine29-directdraw-v52-fixture.yml").read_text()

class V52PaletteContract(unittest.TestCase):
    def test_reference_palette_and_indices(self):
        functions = SOURCE.split("static BYTE index_at",1)[1].split("static HRESULT",1)[0]
        model = """#include <stdint.h>
#include <assert.h>
typedef uint8_t BYTE;
typedef struct {BYTE peRed,peGreen,peBlue,peFlags;} PALETTEENTRY;
static BYTE index_at""" + functions + """
int main(void) {
    unsigned count[256] = {0};
    unsigned changed = 0;
    for (unsigned y=0;y<64;y++) for(unsigned x=0;x<64;x++)
        count[index_at(x,y)]++;
    for(unsigned i=0;i<256;i++) {
        assert(count[i]==16);
        PALETTEENTRY a=entry_at(i,0), b=entry_at(i,1);
        assert(a.peRed==i && a.peGreen==(BYTE)(3*i+17) && a.peBlue==255-i);
        unsigned diff=(a.peRed!=b.peRed)+(a.peGreen!=b.peGreen)+(a.peBlue!=b.peBlue);
        assert(a.peFlags==0 && b.peFlags==0);
        if(i>=32 && i<96) { assert(diff==3); changed++; }
        else assert(diff==0);
    }
    assert(changed==64);
    return 0;
}
"""
        with tempfile.TemporaryDirectory() as temp:
            p = Path(temp)
            (p/"model.c").write_text(model)
            subprocess.run(["cc","-std=c11","-Wall","-Wextra","-Werror",
                            str(p/"model.c"),"-o",str(p/"model")],check=True)
            subprocess.run([str(p/"model")],check=True,timeout=5)

    def test_copy_oracle_geometry(self):
        expected = [[0xe3]*64 for _ in range(64)]
        src = [[(x+64*y)%256 for x in range(64)] for y in range(64)]
        for y in range(12,52):
            for x in range(8,56):
                expected[y][x] = src[y-8][x-4]
        self.assertEqual(expected[12][8],4)
        self.assertEqual(expected[51][55],243)
        self.assertEqual(expected[11][8],0xe3)
        self.assertEqual(expected[52][55],0xe3)
        self.assertEqual(expected[40][7],0xe3)
        self.assertEqual(expected[40][56],0xe3)
        self.assertIn("RECT from = {4,4,52,44}, to = {8,12,56,52}",SOURCE)
        self.assertIn("expected = index_at(x-4,y-8)",SOURCE)

    def test_actual_directdraw_gates_and_compile_only(self):
        for gate in ["DDSCAPS_OFFSCREENPLAIN | DDSCAPS_SYSTEMMEMORY",
                     "DDPF_RGB | DDPF_PALETTEINDEXED8",
                     "DDPCAPS_8BIT | DDPCAPS_ALLOW256",
                     "IDirectDrawSurface7_SetPalette(src, palette)",
                     "IDirectDrawSurface7_SetPalette(dst, palette)",
                     "IDirectDrawSurface7_Blt(dst,&to,src,&from,DDBLT_WAIT,NULL)",
                     "IDirectDrawPalette_SetEntries(palette,0,32,64,entries+32)",
                     "!attached_matches(src,1)", "!attached_matches(dst,1)",
                     "!indices(src,2) || !indices(dst,3)", "result = 130"]:
            self.assertIn(gate,SOURCE)
        for forbidden in ["SetDisplayMode(", "DDSCL_EXCLUSIVE", "DDSCAPS_PRIMARYSURFACE",
                          "BitBlt(", "GetPixel(", "SetPixel(", "FillRect("]:
            self.assertNotIn(forbidden,SOURCE)
        self.assertIn("WINE29_V52_AMD64_COMPILE_ONLY=PASS",WORKFLOW)
        self.assertIn("IMAGE_FILE_MACHINE_AMD64",WORKFLOW)
        self.assertNotIn("wine ",WORKFLOW.lower())

if __name__ == "__main__":
    unittest.main()
