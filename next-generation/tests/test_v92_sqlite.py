import sqlite3
import subprocess
import tempfile
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
PROBE = (ROOT/'CharoiteWine29V28FocusedInfProbe.java').read_text()

class SQLite92(unittest.TestCase):
    def test_sql_across_connections(self):
        methods = PROBE[PROBE.index('    static String write92'):PROBE.index('    private static boolean verify92')]
        src = 'class SqlProbe {\n'+methods+'''
    public static void main(String[] args) {
        try { write92("bad'"); throw new AssertionError(); }
        catch(IllegalArgumentException expected) {}
        System.out.println(write92(args[0]));
        System.out.println(reopen92());
    }
}'''
        with tempfile.TemporaryDirectory() as folder:
            java = Path(folder)/'SqlProbe.java'
            java.write_text(src)
            token='abcdef1234567890'*2
            create,read=subprocess.check_output(['java','-XX:-UsePerfData',str(java),token],text=True).splitlines()
            self.assertNotIn(token,read)
            self.assertNotIn('42',read)
            path = Path(folder)/'test92.db'
            first=sqlite3.connect(path)
            first.executescript(create)
            first.close()
            second=sqlite3.connect(path)
            second.executescript(read)
            second.close()
            check=sqlite3.connect(path.as_uri()+'?mode=ro',uri=True)
            self.assertEqual(check.execute('SELECT * FROM receipt').fetchall(),[(token,2,42,sqlite3.sqlite_version)])
            self.assertEqual(check.execute('PRAGMA quick_check').fetchall(),[('ok',)])
            check.close()

    def test_isolation(self):
        body=PROBE[PROBE.index('    private static final String V92_ROOT'):PROBE.index('    private static final String V82_ROOT')]
        self.assertIn('if (sqlite92) scratchName=V92_ROOT;',PROBE)
        self.assertIn('if (sqlite92) return check92(',PROBE)
        for key in ('OPEN_READONLY','SHA92.equals(digest78(exe))','C:/test92.db','runBoundedPe','verify92(db,token,n==1)','3.55.0','exit!=0','!live.isAlive()'):
            self.assertIn(key,body)
        for key in ('disk86(', 'ROOT89', 'getExternalStorage', 'getIntent(', 'deleteDatabase('):
            self.assertNotIn(key,body)
        self.assertIn('offerV92(this,sqlite92)',(ROOT/'prepare_next.py').read_text())
