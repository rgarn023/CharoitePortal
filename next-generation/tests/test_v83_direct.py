"""V83 uses the V81 binary without its package fallback."""
import subprocess
import tempfile
import unittest
from pathlib import Path

ROOT=Path(__file__).resolve().parents[1]
JAVA=(ROOT/'CharoiteWine29V28FocusedInfProbe.java').read_text()
C=(ROOT/'charoite-wine/fixtures/x64-orbit-v81.c').read_text()

class DirectTest(unittest.TestCase):
    def test_evidence(self):
        logic=JAVA[JAVA.index('    private static boolean directEvent83'):JAVA.index('    private static String check83')]
        digest=JAVA[JAVA.index('    private static String digest78'):JAVA.index('    private static String fingerprint78')]
        source=r'''import java.io.*;
import java.nio.file.*;
import java.security.MessageDigest;
class Check {
    static void check(boolean ok) { if(!ok) throw new AssertionError(); }
    static String FIRST81;
    static String hex(byte[] bytes) {return java.util.HexFormat.of().formatHex(bytes);}
''' +digest+logic+r'''
    public static void main(String[] args) throws Exception {
        Path root=Path.of(args[0]);
        Path log=root.resolve("install.log");
        String success="ORBIT79 M 0000000000\r\n";
        Files.writeString(log,"unrelated\n"+success);
        check(directEvent83(log.toFile()));
        for(String bad:new String[]{"",success+success,"ORBIT79 C 0000000002\n"+success,
              success+"ORBIT79 P 0000007680\n","ORBIT79 M 0000000001\n","ORBIT79 P 0000007680\n",
              "ORBIT79 M 0000000000 extra\n","x".repeat(65537)+"\n"+success}) {
            Files.writeString(log,bad);
            check(!directEvent83(log.toFile()));
        }
        Path drive=Files.createDirectory(root.resolve("drive_c"));
        File src=Files.writeString(drive.resolve("setup.exe"),"test").toFile();
        File dst=drive.resolve("Orbit.exe").toFile();
        FIRST81=digest78(src);
        check(!validInstall83(root.toFile(),src,dst));
        Files.createLink(dst.toPath(),src.toPath());
        check(!validInstall83(root.toFile(),src,dst));
        Files.delete(dst.toPath());
        Files.copy(src.toPath(),dst.toPath());
        check(validInstall83(root.toFile(),src,dst));
        Path fallback=Files.writeString(drive.resolve("orbit-package.bin"),"test");
        check(!validInstall83(root.toFile(),src,dst));
        Files.delete(fallback);
        Files.writeString(dst.toPath(),"changed");
        check(!validInstall83(root.toFile(),src,dst));
    }
}
'''
        with tempfile.TemporaryDirectory() as d:
            f=Path(d)/'Check.java'
            f.write_text(source)
            subprocess.run(['java',str(f),d],check=True,timeout=60)

    def test_direct_before_launch(self):
        code=JAVA[JAVA.index('    private static String check83'):JAVA.index('    private static final String V82_ROOT')]
        self.assertIn('if (direct83) scratchName=V83_ROOT;',JAVA)
        self.assertIn('if (direct83) return check83(',JAVA)
        self.assertEqual(code.count('stageV28SetupModule('),1)
        order=['child(drive,"setup.exe")','"wine29-v81/orbit-1.exe"','payload,installer,FIRST81',
               'installer,log,"I"','setup!=79 || !direct || !hashes','exe,child(scratch,"writer.log")',
               'writer!=77','live.destroy()','progress81(prefix,token)','return readPersistence(']
        self.assertEqual([code.index(x) for x in order],sorted(code.index(x) for x in order))
        self.assertLess(C.index('CopyFileW(module,installed,TRUE)'),C.index("event('M',0)"))
        self.assertIn('return trace+(pass && intact',JAVA)
