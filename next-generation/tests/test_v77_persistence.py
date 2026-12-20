"""Check v77 evidence requirements and isolated, read-only second launch."""
import pathlib
import subprocess
import tempfile
import unittest

ROOT = pathlib.Path(__file__).resolve().parents[1]
JAVA = (ROOT / 'CharoiteWine29V28FocusedInfProbe.java').read_text()
C = (ROOT / 'charoite-wine/fixtures/x64-persistence-v77.c').read_text()


class Persistence(unittest.TestCase):
    def test_disk_and_launch_gates(self):
        code = JAVA[JAVA.index('    private static boolean v77Matches'):JAVA.index('    private static String checkV77')]
        harness = r'''
import java.io.*;
import java.nio.file.*;
class Check {
    static File child(File p,String name){return new File(p,name);}
    static void check(boolean v){if(!v)throw new AssertionError();}
    public static void main(String[] a)throws Exception {
        File p=new File(a[0]);
        String value="0123456789abcdef0123456789abcdef";
        check(!v77DiskFile(p,value) && !v77Registry(p,value));
        Files.createDirectory(p.toPath().resolve("drive_c"));
        Files.write(p.toPath().resolve("drive_c/charoite-v77.txt"),value.getBytes("UTF-16LE"));
        Files.writeString(p.toPath().resolve("user.reg"),"\"Launch\"=\""+value+"\"\n");
        check(v77DiskFile(p,value) && v77Registry(p,value));
        check(!v77DiskFile(p,value.replace('a','b')) && !v77Registry(p,"bad"));
        for(int i=0;i<128;i++) {
            check(v77Matches((i&1)>0?77:66,(i&2)>0,(i&4)>0,(i&8)>0,(i&16)>0?78:74,
                  (i&32)>0,(i&64)>0)==(i==127));
        }
        check(v77Matches(68,true,true,true,78,true,true));
    }
'''
        with tempfile.TemporaryDirectory() as path:
            src=pathlib.Path(path)/'Check.java'
            src.write_text(harness+code+"}\n")
            subprocess.run(['java',str(src),path],check=True,timeout=45)

    def test_reader_cannot_repair(self):
        reader=C[C.index("if (*arg!=L'R'"):]
        self.assertIn('OPEN_EXISTING',reader)
        self.assertIn('KEY_QUERY_VALUE',reader)
        self.assertNotIn('RegSetValue',reader)
        self.assertNotIn('GENERIC_WRITE',reader)
        self.assertIn('data[i]!=value[i]',reader)
        self.assertIn('CREATE_NEW',C)

    def test_restart_order(self):
        core=JAVA[JAVA.index('    private static String checkV77'):JAVA.index('    private enum Provider')]
        order=['"W"+token','original.destroy()', 'original.waitFor(', 'if (!stopped || !disk)',
               'fresh=pb.start()', 'if (!listening)', 'exe,log,"R"', '.contains(token)']
        positions=[core.index(s) for s in order]
        self.assertEqual(positions,sorted(positions))
        self.assertNotIn('prepareFreshDriveC',core)
        self.assertIn('if (persistence) scratchName=V77_ROOT',JAVA)
        self.assertIn('if (!newScratch.mkdir())',JAVA)
