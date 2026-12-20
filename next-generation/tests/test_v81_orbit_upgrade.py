"""Verify Orbit 1 save format, upgrade boundaries and Orbit 2 packaging."""
import re
import subprocess
import tempfile
import unittest
from pathlib import Path

ROOT=Path(__file__).resolve().parents[1]
JAVA=(ROOT/'CharoiteWine29V28FocusedInfProbe.java').read_text()
C=(ROOT/'charoite-wine/fixtures/x64-orbit-v81.c').read_text()

class UpgradeTest(unittest.TestCase):
    def test_progress(self):
        code=JAVA[JAVA.index('    private static boolean progress81'):JAVA.index('    private static String readAfterRestart')]
        source='import java.io.*; import java.nio.file.*; class Check {\n'+code+'''
    static void check(boolean ok) { if(!ok)throw new AssertionError(); }
    public static void main(String[] args) throws Exception {
        File root=new File(args[0]);
        Path save=Files.createDirectories(root.toPath().resolve("drive_c/CharoiteOrbit")).resolve("progress.sav");
        String id="0123456789abcdef0123456789abcdef";
        check(!progress81(root,id));
        byte[] bytes=new byte[]{79,82,66,49,7,0,42,0};
        byte[] full=java.util.Arrays.copyOf(bytes,40);
        System.arraycopy(id.getBytes("US-ASCII"),0,full,8,32);
        Files.write(save,full);
        check(progress81(root,id));
        check(!progress81(root,id.replace('a','b')));
        for (int i=0;i<full.length;i++) {
            full[i]^=1;
            Files.write(save,full);
            check(!progress81(root,id));
            full[i]^=1;
        }
        for(int n:new int[]{39,41}) {
            Files.write(save,java.util.Arrays.copyOf(full,n));
            check(!progress81(root,id));
        }
        Path other=Files.write(root.toPath().resolve("other"),full);
        Files.delete(save);
        Files.createSymbolicLink(save,other);
        check(!progress81(root,id));
    }
}
'''
        with tempfile.TemporaryDirectory() as d:
            f=Path(d)/'Check.java'
            f.write_text(source)
            subprocess.run(['java',str(f),d],check=True,timeout=60)

    def test_in_place(self):
        self.assertIn('if (upgrade) scratchName=V81_ROOT;',JAVA)
        self.assertIn('!restarted81(c)',JAVA)
        code=JAVA[JAVA.index('    private static String finish81'):JAVA.index('    private enum Provider')]
        order=['reader!=expected','!progress81(prefix,token)','if (!upgrading)','!SECOND81.equals(digest78(exe))',
               'RESULT: PASS','!FIRST81.equals(digest78(exe))','!SECOND81.equals(digest78(next))',
               '!SECOND81.equals(digest78(updater))','updater,log,"A"','exit!=81','fresh.destroy()',
               'boolean replaced=!next.exists()', '!stopped || !replaced || !profile || !registry || !save',
               'return trace+UPDATED81']
        self.assertEqual([code.index(x) for x in order],sorted(code.index(x) for x in order))
        self.assertIn('MOVEFILE_REPLACE_EXISTING',C)
        self.assertIn('return ORBIT_RELEASE==1 ? 78 : 82;',C)
        read=C[C.index("if (*arg!=L'R'"):]
        for forbidden in ('GENERIC_WRITE','RegSetValue','CREATE_NEW','MoveFileExW'):
            self.assertNotIn(forbidden,read)
        self.assertIn('progress[i+8]!=data[i]',read)

    def test_packages(self):
        workflow=(ROOT.parent/'.github/workflows/charoite-next.yml').read_text()
        hashes=re.findall(r'(?:FIRST|SECOND)81="([a-f0-9]{64})"',JAVA)
        self.assertEqual(len(set(hashes)),2)
        for n,digest in enumerate(hashes,1):
            self.assertIn(f'{digest}  $dest/orbit-{n}.exe',workflow)
