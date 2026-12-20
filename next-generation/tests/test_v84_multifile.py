"""Exercise Orbit's installed resource checks with real temporary files."""
import hashlib
import subprocess
import tempfile
import unittest
from pathlib import Path

ROOT=Path(__file__).resolve().parents[1]
JAVA=(ROOT/'CharoiteWine29V28FocusedInfProbe.java').read_text()
C=(ROOT/'charoite-wine/fixtures/x64-orbit-v84.c').read_text()

class MultiFile(unittest.TestCase):
    def test_tree(self):
        logic=JAVA[JAVA.index('    private static final String SHA84'):JAVA.index('    private static void resourceInput84')]
        src=r'''import java.io.*;
import java.nio.file.*;
class Check {
    static void check(boolean v) { if(!v)throw new AssertionError(); }
    static String digest78(File f) throws Exception {
        return Files.readString(f.toPath()).equals("exe") ? SHA84 : "bad";
    }
''' +logic+r'''
    public static void main(String[] args) throws Exception {
        File drive=new File(args[0]);
        Path d=drive.toPath(), media=Files.createDirectory(d.resolve("Orbit Media"));
        Path root=Files.createDirectory(d.resolve("CharoiteOrbit"));
        Path levels=Files.createDirectories(root.resolve("Data/Levels"));
        Path user=Files.createDirectory(root.resolve("User")).resolve("Audio.ini");
        Files.writeString(d.resolve("setup.exe"),"exe");
        Files.writeString(root.resolve("Orbit.exe"),"exe");
        Path src=Files.write(media.resolve("first.dat"),LEVEL84);
        Path defaults=Files.write(media.resolve("Audio Defaults.ini"),DEFAULTS84);
        Path dst=levels.resolve("first.dat");
        Files.copy(defaults,root.resolve("Data/Audio Defaults.ini"));
        check(!tree84(drive,false));
        Files.createLink(dst,src);
        check(!tree84(drive,false));
        Files.delete(dst);
        Files.createSymbolicLink(dst,src);
        check(!tree84(drive,false));
        Files.delete(dst);
        Files.copy(src,dst);
        check(tree84(drive,false));
        check(tree84(drive,false) && !tree84(drive,true));
        Files.write(user,DEFAULTS84);
        check(!tree84(drive,true));
        Files.write(user,USER84);
        check(tree84(drive,true));
        Files.write(root.resolve("Data/Audio Defaults.ini"),USER84);
        check(!tree84(drive,true));
        Files.write(root.resolve("Data/Audio Defaults.ini"),DEFAULTS84);
        Files.write(dst,new byte[8]);
        check(!tree84(drive,true));
        Files.write(dst,LEVEL84);
        Files.writeString(root.resolve("Orbit.exe"),"bad");
        check(!tree84(drive,true));
    }
}
'''
        with tempfile.TemporaryDirectory() as tmp:
            f=Path(tmp)/'Check.java'
            f.write_text(src)
            subprocess.run(['java',str(f),tmp],check=True,timeout=60)

    def test_inputs(self):
        y=(ROOT.parent/'.github/workflows/charoite-next.yml').read_text()
        for name,data in [('first.dat',b'LVL1\x07\x00\x2a\x00'),('defaults.ini',b'Volume=65\r\n')]:
            self.assertIn(hashlib.sha256(data).hexdigest()+'  $dest/'+name,y)
        self.assertIn('if (multi84) scratchName=V84_ROOT;',JAVA)
        self.assertEqual(C.count('CopyFileW('),3)
        runtime=C[C.index('    BYTE level[9];'):]
        self.assertNotIn('Orbit Media',runtime)
        self.assertIn('exact(levelFile,level,8)',runtime)
        self.assertIn("volume(defaultFile,'6')",runtime)
        self.assertIn(r'C:\\CharoiteOrbit\\Data\\Levels\\first.dat',C)
        self.assertIn(r'C:\\CharoiteOrbit\\Data\\Audio Defaults.ini',C)
        reader=C[C.index("if (*arg!=L'R'"):]
        self.assertIn("volume(userFile,'3')",reader)
        self.assertIn('progress[4]!=level[4]',reader)
        for word in ('CopyFileW','Orbit Media','GENERIC_WRITE','RegSetValue','CREATE_NEW'):
            self.assertNotIn(word,reader)
        code=JAVA[JAVA.index('    private static String check84'):JAVA.index('    private static final String V83_ROOT')]
        checks=['installer,child(scratch,"install.log"),"I"','tree84(drive,false)',
                '"W"+token','live.destroy()','tree84(drive,true)','return readPersistence(']
        self.assertEqual([code.index(c) for c in checks],sorted(code.index(c) for c in checks))
