"""Host model for genuine indexed-to-XRGB conversion; no Wine execution."""
from pathlib import Path
import subprocess
import tempfile
import unittest

ROOT = Path(__file__).resolve().parents[2]
SOURCE = (ROOT / "next-generation/charoite-wine/fixtures/x64-ddraw-conversion-v53.c").read_text()
WORKFLOW = (ROOT / ".github/workflows/wine29-directdraw-v53-fixture.yml").read_text()

class V53ConversionContract(unittest.TestCase):
    def test_reference_oracle_all_pixels(self):
        palette = "static BYTE index_at" + SOURCE.split("static BYTE index_at",1)[1].split("static HRESULT",1)[0]
        rgb = "static DWORD rgb_at" + SOURCE.split("static DWORD rgb_at",1)[1].split("static BOOL rgb_pixels",1)[0]
        code = """#include <stdint.h>
#include <assert.h>
typedef uint8_t BYTE;
typedef uint32_t DWORD;
typedef struct {BYTE peRed,peGreen,peBlue,peFlags;} PALETTEENTRY;
#define GUARD_RGB 0x00123456u
""" + palette + rgb + """
int main(void) {
    unsigned count[256]={0}, changed=0, guard=0;
    for(unsigned y=0;y<72;y++) for(unsigned x=0;x<80;x++) {
        DWORD a=rgb_at(x,y,0),b=rgb_at(x,y,1);
        if(x<8||x>=72||y<4||y>=68) {
            assert(a==GUARD_RGB && b==GUARD_RGB); guard++; continue;
        }
        unsigned i=((x-8)+64*(y-4))%256;
        DWORD expected=(i<<16)|(((3*i+17)%256)<<8)|(255-i);
        assert(a==expected);
        assert(b==((i>=32&&i<96)?(expected^0xffffffu):expected));
        if(a!=b) changed++;
        count[i]++;
    }
    assert(guard==1664 && changed==1024);
    for(unsigned i=0;i<256;i++) assert(count[i]==16);
    return 0;
}
"""
        with tempfile.TemporaryDirectory() as d:
            p=Path(d)
            (p/"model.c").write_text(code)
            subprocess.run(["cc","-std=c11","-Wall","-Wextra","-Werror",str(p/"model.c"),"-o",str(p/"model")],check=True)
            subprocess.run([str(p/"model")],check=True,timeout=5)

    def test_conversion_is_not_software_fallback(self):
        self.assertEqual(SOURCE.count("IDirectDrawSurface7_Blt(dst,&to,src,&from,DDBLT_WAIT,NULL)"),2)
        for gate in ["DDPF_PALETTEINDEXED8","d.ddpfPixelFormat.dwRGBBitCount = 32",
                     "if (initialize) row[x] = GUARD_RGB",
                     "row[x] & 0x00ffffffu", "rgb_at(x,y,phase)",
                     "RECT from = {0,0,64,64}, to = {8,4,72,68}",
                     "IDirectDrawPalette_SetEntries(palette,0,32,64,entries+32)",
                     "!rgb_pixels(dst,FALSE,0)","!rgb_pixels(dst,FALSE,1)", "result = 150"]:
            self.assertIn(gate,SOURCE)
        for forbidden in ["SetDisplayMode(", "DDSCL_EXCLUSIVE", "DDSCAPS_PRIMARYSURFACE",
                          "BitBlt(", "GetPixel(", "SetPixel(", "FillRect("]:
            self.assertNotIn(forbidden,SOURCE)
        self.assertIn("WINE29_V53_AMD64_COMPILE_ONLY=PASS",WORKFLOW)
        self.assertNotIn("wine ",WORKFLOW.lower())

if __name__ == "__main__":
    unittest.main()
