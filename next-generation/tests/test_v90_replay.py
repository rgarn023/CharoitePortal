import tempfile, subprocess, unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
UI = (ROOT/'WineActivity.java').read_text()

class Replay90(unittest.TestCase):
    def test_pair(self):
        method = UI[UI.index('    static boolean pair90'):UI.index('    public static void play89')]
        src = 'class Replay {\n'+method+'''
    public static void main(String[] args) {
        int[] v={1347,1347,80,80,81,82,5,6,489,54,543};
        if(!valid("a","a",v) || valid("a","b",v) || valid("","",v)) throw new AssertionError();
        int[] bad={1346,1348,81,79,82,81,6,7,490,0,542};
        for(int i=0;i<v.length;i++){
            int old=v[i]; v[i]=bad[i];
            if(valid("a","a",v))throw new AssertionError(i);
            v[i]=old;
        }
    }
    static boolean valid(String a,String b,int[] v){
        return pair90(a,b,v[0],v[1],v[2],v[3],v[4],v[5],v[6],v[7],v[8],v[9],v[10]);
    }
}'''
        with tempfile.TemporaryDirectory() as tmp:
            path=Path(tmp)/'Replay.java'
            path.write_text(src)
            subprocess.run(['java',str(path)],check=True)

    def test_checkpoint(self):
        report=UI[UI.index('public static void report89'):UI.index('public static void openResume88')]
        self.assertLess(report.index('verify86('), report.index('dialog.setPositiveButton("Play Again"'))
        for key in ('session90','first90'):
            self.assertIn('put("'+key+'",previous.opt("'+key+'"))',UI)
        self.assertIn('row.put("first90",first)',UI)
        self.assertNotIn('row.put("first90",verified)',UI)
