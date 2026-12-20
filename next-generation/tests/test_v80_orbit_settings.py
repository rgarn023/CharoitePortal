"""V80 must require two distinct restarts and never initialize on reopen."""
import subprocess
import tempfile
import unittest
from pathlib import Path

ROOT=Path(__file__).resolve().parents[1]
JAVA=(ROOT/'CharoiteWine29V28FocusedInfProbe.java').read_text()
C=(ROOT/'charoite-wine/fixtures/x64-orbit-v80.c').read_text()

class SettingsTest(unittest.TestCase):
    def test_checkpoints(self):
        logic=JAVA[JAVA.index('    private enum Step80'):JAVA.index('    private static Step80 step80')]
        source='class Check {\n'+logic+'''
    static void check(boolean ok) { if (!ok) throw new AssertionError(); }
    public static void main(String[] args) {
        check(next80("",false,false)==Step80.INSTALL);
        check(next80("",true,true)==Step80.REPORT);
        for (String phase:new String[]{"reading","writing","done","other"})
            check(next80(phase,true,true)==Step80.REPORT);
        check(next80("initial",true,false)==Step80.WAIT);
        check(next80("initial",true,true)==Step80.EDIT);
        check(next80("updated",true,false)==Step80.WAIT);
        check(next80("updated",true,true)==Step80.VERIFY);
        String original="0123456789abcdef0123456789abcdef";
        String changed=updated80(original);
        check(changed.equals("1123456789abcdef0123456789abcdef"));
        for (String bad:new String[]{"",changed,original+"a"}) {
            try { updated80(bad); throw new AssertionError(); }
            catch (IllegalArgumentException expected) {}
        }
    }
}
'''
        with tempfile.TemporaryDirectory() as d:
            f=Path(d)/'Check.java'
            f.write_text(source)
            subprocess.run(['java',str(f)],check=True,timeout=60)

    def test_edit_only(self):
        edit=C[C.index('    if (edit) {'):C.index('    line[32]=')]
        self.assertIn("BOOL edit=(*arg==L'U')",C)
        self.assertLess(C.index('data[i]!=value[i]'),C.index('    if (edit) {'))
        self.assertIn("if (value[0]!=L'0') return 91;",edit)
        self.assertIn('OPEN_EXISTING',edit)
        self.assertNotIn('CREATE_',edit)
        self.assertNotIn('RegCreate',edit)
        self.assertIn('RegFlushKey',edit)
        self.assertIn('return edit ? 80 : 78;',C)
        self.assertIn('if (settings) scratchName=V80_ROOT;',JAVA)
        self.assertIn('!restarted80(c)',JAVA)
        self.assertIn('if (reader!=80 || !echo || !alive)',JAVA)
        self.assertIn('!exited || !fileChanged || !regChanged || !installed80(prefix)',JAVA)
        self.assertIn('if (step==Step80.VERIFY) token=updated;',JAVA)
        self.assertIn('pass && installed80(prefix)',JAVA)
