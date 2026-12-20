"""Run the production copy-event parser and check the six-source decision table."""
from pathlib import Path
import subprocess
import tempfile
import unittest

ROOT=Path(__file__).resolve().parents[1]
JAVA=(ROOT/'CharoiteWine29V28FocusedInfProbe.java').read_text()
C=(ROOT/'charoite-wine/fixtures/x64-copy-v82.c').read_text()

class CopyTest(unittest.TestCase):
    def test_matrix(self):
        logic=JAVA[JAVA.index('    private static long[][] rows82'):JAVA.index('    private static String check82')]
        source='class Check {\n'+logic+r'''
    static void check(boolean ok) { if (!ok) throw new AssertionError(); }
    static String line(char src,int copy,int open) {
        return String.format(java.util.Locale.ROOT,"COPY82 L %c %010d %010d %010d %010d %010d %010d %010d %010d\r\n",
                src,1,165,copy,0,open,0,open==0 ? 7168 : 0,open==0 ? 1 : 0);
    }
    public static void main(String[] args) {
        String log="local path omitted\n"+line('M',2,2)+line('C',0,0)+line('P',0,0);
        long[][] rows=rows82(log,'L');
        check(rows[0][2]==2 && rows[0][4]==2 && !verified82(rows[0],7168,true));
        check(verified82(rows[1],7168,true));
        check(!verified82(rows[1],7168,false) && !verified82(rows[1],4096,true));
        check(rows82(log,'D')==null && rows82(log+line('C',0,0),'L')==null);
        check(rows82(log.replace("0000000165","9999999999"),'L')==null);
        check(rows82(log.replace("COPY82 L M","COPY82 L /private"),'L')==null);
        check(rows82(line('C',0,0)+line('P',0,0),'L')==null);
        for(int mask=0;mask<64;mask++){
            boolean[] ok=new boolean[6];
            for(int i=0;i<6;i++) ok[i]=(mask&(1<<i))!=0;
            String result=conclusion82(ok);
            check(result.startsWith("PASS")== (mask==63));
            if(!ok[2] || !ok[5] || !ok[1]) check(result.startsWith("INCONCLUSIVE"));
            if(mask==62) check(result.contains("module path"));
            if(mask==47) check(result.contains("when running"));
        }
    }
}
'''
        with tempfile.TemporaryDirectory() as d:
            f=Path(d)/'Check.java'
            f.write_text(source)
            subprocess.run(['java',str(f)],check=True,timeout=60)

    def test_isolation(self):
        self.assertIn('if (copy82) scratchName=V82_ROOT;',JAVA)
        self.assertIn('if (copy82) return check82(',JAVA)
        self.assertIn('CopyFileW(src[i],destinations[mode][i],TRUE)',C)
        self.assertLess(C.index('CopyFileW('),C.index('CreateFileW('))
        self.assertIn('OPEN_EXISTING',C)
        for forbidden in ('GENERIC_WRITE','CREATE_ALWAYS','DeleteFile','MoveFile','RegSetValue'):
            self.assertNotIn(forbidden,C)
        for mode in 'LD':
            for source in 'MCP':
                self.assertEqual(C.count(mode+source+'.exe'),1)
        self.assertIn('SHA82.equals(digest78(dst))',JAVA)
