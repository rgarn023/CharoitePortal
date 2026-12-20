import subprocess, tempfile, unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]

class InstalledDrift(unittest.TestCase):
    def test_score_chain(self):
        src = (ROOT/'CharoiteWine29V28FocusedInfProbe.java').read_text()
        parser = src[src.index('    static int parse86'):src.index('    private static File game86')]
        test = '''import java.nio.*;
class Scores {
''' + parser + '''
    static void check(boolean valid,int n,int prior,int hits,int... row) {
        ByteBuffer b=ByteBuffer.allocate(row.length*4).order(ByteOrder.LITTLE_ENDIAN);
        for (int v:row) b.putInt(v);
        try {
            if (parse86(b.array(),n,prior,hits)!=prior+hits || !valid) throw new AssertionError();
        } catch (java.io.IOException bad) { if (valid) throw new AssertionError(); }
    }
    public static void main(String[] args) {
        check(true,1,0,17,86,0,17,17);
        check(true,2,17,22,86,17,22,39);
        check(false,2,17,22,86,0,22,22);
        check(false,2,17,22,86,17,22,38);
        check(false,2,17,22,86,17,22);
        check(false,2,17,22,86,17,21,38);
        check(false,2,0,22,86,0,22,22);
        check(false,1,0,0,86,0,0,0);
        check(false,1,0,1,85,0,1,1);
    }
}'''
        with tempfile.TemporaryDirectory() as folder:
            path = Path(folder)/'Scores.java'
            path.write_text(test)
            subprocess.run(['java',str(path)],check=True)

    def test_installed_game(self):
        fixtures = ROOT/'charoite-wine/fixtures'
        setup = (fixtures/'setup-v86.c').read_text()
        game = (fixtures/'x64-ddraw-drift-v86.c').read_text()
        self.assertEqual(setup.count(',TRUE)'),2)
        self.assertIn('CREATE_NEW',game)
        self.assertLess(game.index('previous=save[3]'),game.index('DWORD result=WinMain'))
        self.assertLess(game.index('if (result!=253)'),game.index('WriteFile('))
        self.assertIn('save[3]=previous+hits',game)
