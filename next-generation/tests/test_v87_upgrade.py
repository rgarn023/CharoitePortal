import subprocess, tempfile, unittest
from pathlib import Path

ROOT=Path(__file__).resolve().parents[1]
PROBE=(ROOT/'CharoiteWine29V28FocusedInfProbe.java').read_text()

class UpgradeDrift(unittest.TestCase):
    def test_score_upgrade(self):
        one=PROBE[PROBE.index('    static int parse86'):PROBE.index('    private static File game86')]
        two=PROBE[PROBE.index('    static int parse87'):PROBE.index('    private enum Provider')]
        test='''import java.nio.*;
class Upgrade {
''' + one + two + '''
    static byte[] save(int... values) {
        ByteBuffer b=ByteBuffer.allocate(values.length*4).order(ByteOrder.LITTLE_ENDIAN);
        for (int v:values) b.putInt(v);
        return b.array();
    }
    public static void main(String[] args) throws Exception {
        int first=parse86(save(86,0,57,57),1,0,57);
        int prior=parse86(save(86,57,57,114),2,first,57);
        if(parse87(save(87,114,19,133),prior,19)!=133) throw new AssertionError();
        if(parse87(save(87,510,255,765),510,255)!=765) throw new AssertionError();
        for (byte[] bad:new byte[][]{save(87,114,19),save(86,114,19,133),save(87,57,19,76),
                save(87,0,19,19),save(87,114,18,132),save(87,114,19,134),save(87,114,19,133,1)}) {
            try { parse87(bad,prior,19); throw new AssertionError(); }
            catch (java.io.IOException expected) {}
        }
    }
}'''
        with tempfile.TemporaryDirectory() as folder:
            path=Path(folder)/'Upgrade.java'
            path.write_text(test)
            subprocess.run(['java',str(path)],check=True)

    def test_non_overwriting_install(self):
        fixtures=ROOT/'charoite-wine/fixtures'
        setup=(fixtures/'setup-v87.c').read_text()
        game=(fixtures/'x64-ddraw-drift-v87.c').read_text()
        self.assertEqual(setup.count('CopyFileW('),2)
        self.assertEqual(setup.count(',TRUE)'),2)
        self.assertLess(setup.index('Drift87.exe'),setup.index('active.dat'))
        self.assertIn('CreateFileW(L"upgrade.sav",GENERIC_WRITE,0,NULL,CREATE_NEW',game)
        self.assertLess(game.index('read_exact(L"second.sav"'),game.index('DWORD result=WinMain'))
        self.assertIn('save[0]=87;',game)
        self.assertIn('prior!=prior87(c)',PROBE)
        self.assertIn('counter(338,previous+hits,4)',game)

    def test_button_and_volume(self):
        ui=(ROOT/'WineActivity.java').read_text()
        self.assertIn('isStreamMute(',ui)
        self.assertNotIn('setStreamVolume(',ui)
        self.assertIn('WineActivity.openUpgrade87(this)',(ROOT/'prepare_next.py').read_text())
        self.assertIn('session86==3',ui)
