"""Exercise production Orbit path, disk evidence and relaunch checks."""
from pathlib import Path
import unittest, tempfile, subprocess

ROOT=Path(__file__).resolve().parents[1]
JAVA=(ROOT/'CharoiteWine29V28FocusedInfProbe.java').read_text()
C=(ROOT/'charoite-wine/fixtures/x64-orbit-v79.c').read_text()

class OrbitTest(unittest.TestCase):
    def test_files(self):
        source="""import java.io.*;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.Locale;
class Check {
    static void check(boolean b) { if (!b) throw new AssertionError(); }
    static String hex(byte[] b) {return java.util.HexFormat.of().formatHex(b);}
""" + JAVA[JAVA.index('    private static String digest78'):JAVA.index('    private static String fingerprint78')] + JAVA[JAVA.index('    private static final String ORBIT_SHA'):JAVA.index('    private static String readAfterRestart')] + r'''
    public static void main(String[] args) throws Exception {
        File p=new File(args[0]);
        String token="0123456789abcdef0123456789abcdef";
        Path dir=Files.createDirectories(p.toPath().resolve("drive_c/CharoiteOrbit"));
        check(!orbitInstalled(p) && !orbitSettings(p,token) && !orbitProfile(p,token));
        Files.writeString(dir.resolve("Orbit.exe"),"invalid");
        check(!orbitInstalled(p));
        Files.write(dir.resolve("profile.dat"),token.getBytes("UTF-16LE"));
        check(orbitProfile(p,token) && !orbitProfile(p,token.replace('a','b')));
        Path reg=p.toPath().resolve("user.reg");
        String profile="\"Profile\"=\""+token+"\"\n";
        Files.writeString(reg,profile+"\"Accent\"=dword:00734ad8\n");
        check(!orbitSettings(p,token));
        Files.writeString(reg,profile+"\"Accent\"=dword:00239cbe\n");
        check(orbitSettings(p,token));
        check(!orbitSettings(p,token.replace('a','b')));
    }
}
'''
        with tempfile.TemporaryDirectory() as d:
            f=Path(d)/'Check.java'
            f.write_text(source)
            subprocess.run(['java',str(f),d],check=True,timeout=60)

    def test_no_repair(self):
        reader=JAVA[JAVA.index('    private static String readAfterRestart'):JAVA.index('    private static final String V77_ROOT')]
        for expected in ['!restarted79(c)','!orbitInstalled(prefix)','new File(prefix,ORBIT_PATH)','ORBIT_SHA','orbitSettings(prefix,token)']:
            self.assertIn(expected,reader)
        self.assertNotIn('installer',reader)
        self.assertIn('CopyFileW(module,installed,TRUE)',C)
        self.assertIn('if (!inPlace(length)) return 84;',C)
        self.assertIn('setup!=79',JAVA)
        self.assertIn('if (orbit) scratchName=V79_ROOT',JAVA)
        after=C[C.index("if (*arg!=L'R'"):]
        for forbidden in ['CopyFileW','RegSetValue','CREATE_NEW','GENERIC_WRITE']:
            self.assertNotIn(forbidden,after)
        self.assertIn('RegQueryValueExW(h,L"Accent"',after)
        self.assertIn('return 85;',after)

    def test_private_retry(self):
        self.assertIn('"charoite-next-wine29-orbit-v79r"',JAVA)
        self.assertIn('"wine29-v79-orbit-retry"',JAVA)
        self.assertIn('getSharedPreferences("wine29-v79-orbit",Context.MODE_PRIVATE).getString("report"',JAVA)
        self.assertIn('stageV28SetupModule(payload,child(prefix,"drive_c/orbit-package.bin"),ORBIT_SHA)',JAVA)
        self.assertIn('CreateFileW(installed,GENERIC_WRITE,0,NULL,CREATE_NEW',C)
        self.assertNotIn('CREATE_ALWAYS',C)
        self.assertIn('if (!orbitInstalled(prefix)) return',JAVA)

    def test_event_filter(self):
        code=JAVA[JAVA.index('    private static String orbitEvents'):JAVA.index('    private static String checkV77')]
        source="import java.io.*; import java.nio.file.*; class Events {\n"+code+r'''
        public static void main(String[] args) throws Exception {
            File log=new File(args[0],"log");
            Files.writeString(log.toPath(),"private /path\nORBIT79 C 0000000002\r\nORBIT79 P 0000008192\nORBIT79 C text\n");
            String result=orbitEvents(log);
            if (!result.equals("CopyFileW error: 2\nPackage bytes written: 8192\n")) throw new AssertionError(result);
        }}
'''
        with tempfile.TemporaryDirectory() as d:
            f=Path(d)/'Events.java'
            f.write_text(source)
            subprocess.run(['java',str(f),d],check=True,timeout=60)
