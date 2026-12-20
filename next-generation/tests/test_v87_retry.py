import subprocess, tempfile, unittest
from pathlib import Path
root=Path(__file__).resolve().parents[1]
ui=(root/'WineActivity.java').read_text()

class Retry87(unittest.TestCase):
    def test_primary_trace(self):
        method=ui[ui.index('    static boolean describePrimary87'):ui.index('    private static boolean primary87')]
        src='''import java.nio.*;
import java.io.*;
class Trace {
''' +method+ '''
    public static void main(String[] args) throws Exception {
        ByteBuffer b=ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN);
        b.putInt(1).putInt(2).putInt(0x88760001).putInt(10).putInt(0).putInt(180).putInt(40,1);
        StringBuilder t=new StringBuilder();
        if (!describePrimary87(b.array(),t) || !t.toString().contains("0x88760001") ||
            !t.toString().contains("0x00000000") || !t.toString().contains("180 ms")) throw new AssertionError();
        b.putInt(40,0);
        if (describePrimary87(b.array(),t)) throw new AssertionError();
        b.putInt(40,1).putInt(16,-1);
        if (describePrimary87(b.array(),t)) throw new AssertionError();
        b.putInt(4,5);
        for(byte[] bad:new byte[][]{b.array(),new byte[43],new byte[44]}) {
            try { describePrimary87(bad,t); throw new AssertionError(); }
            catch(IOException expected) {}
        }
    }
}'''
        with tempfile.TemporaryDirectory() as folder:
            path=Path(folder)/'Trace.java'
            path.write_text(src)
            subprocess.run(['java',str(path)],check=True)

    def test_retry_limits(self):
        fixtures=root/'charoite-wine/fixtures'
        game=(fixtures/'x64-ddraw-drift-v87r.c').read_text()
        setup=(fixtures/'setup-v87r.c').read_text()
        self.assertIn('attempt<4',game)
        self.assertLess(game.index('surface.ready'),game.index('HRESULT hr=IDirectDraw7_CreateSurface'))
        self.assertLess(game.index('if (!primary) goto done;'),game.index('int opened=open_audio'))
        self.assertIn('L"upgrade.sav",GENERIC_WRITE,0,NULL,CREATE_NEW',game)
        self.assertEqual(setup.count(',TRUE)'),2)
        self.assertIn('if (observed==152)',ui)
        self.assertIn('if (n==4) return new AtomicFile',ui)
        self.assertIn('WineActivity.openRetry87(this)',(root/'prepare_next.py').read_text())
