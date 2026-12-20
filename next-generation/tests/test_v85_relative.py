"""Test the production working-directory selector and relative Orbit restart contract."""
from pathlib import Path
import subprocess
import tempfile
import unittest

ROOT=Path(__file__).resolve().parents[1]
JAVA=(ROOT/'CharoiteWine29V28FocusedInfProbe.java').read_text()
C=(ROOT/'charoite-wine/fixtures/x64-orbit-v85.c').read_text()

class RelativeTest(unittest.TestCase):
    def test_directory_selection(self):
        method=JAVA[JAVA.index('    private static File clientDirectory'):JAVA.index('    private static String cwdResult85')]
        fields=''.join(line+'\n' for line in JAVA.splitlines() if 'static final String V85_ROOT=' in line or 'static final String ORBIT_PATH=' in line)
        src='import java.io.*;import java.nio.file.*;class Check {\n'+fields+method+r'''
    static void check(boolean ok){if(!ok)throw new AssertionError();}
    static void blocked(File root,File prefix,File exe,String arg) throws Exception {
        try { clientDirectory(root,prefix,exe,new String[]{arg}); throw new AssertionError(); }
        catch(SecurityException expected){}
    }
    public static void main(String[] args) throws Exception {
        File root=new File(args[0],V85_ROOT), p=new File(root,"prefix"), exe=new File(p,ORBIT_PATH);
        File app=exe.getParentFile(), empty=new File(p,"drive_c/Orbit Check");
        check(app.mkdirs() && exe.createNewFile() && empty.mkdir());
        check(clientDirectory(root,p,exe,new String[]{"N"}).equals(empty));
        for(String arg:new String[]{"R","W0123456789abcdef0123456789abcdef"})
            check(clientDirectory(root,p,exe,new String[]{arg}).equals(app));
        File setup=new File(p,"drive_c/setup.exe");
        check(clientDirectory(root,p,setup,new String[]{"I"}).equals(root));
        File old=new File(args[0],"charoite-next-wine29-orbit-v84");
        check(clientDirectory(old,p,exe,new String[]{"R"}).equals(old));
        for (String bad:new String[]{"I","W","W../","Nanything","../"}) blocked(root,p,exe,bad);
        Files.delete(empty.toPath());
        blocked(root,p,exe,"N");
        Files.createSymbolicLink(empty.toPath(),app.toPath());
        blocked(root,p,exe,"N");
        Files.delete(exe.toPath());
        blocked(root,p,exe,"R");
    }
}
'''
        with tempfile.TemporaryDirectory() as tmp:
            f=Path(tmp)/'Check.java'
            f.write_text(src)
            subprocess.run(['java',str(f),tmp],check=True,timeout=60)

    def test_windows_paths(self):
        for name in ['file','save','defaultFile','levelFile','userFile']:
            value=C.split('WCHAR '+name+'[]=L"')[1].split('"')[0]
            self.assertNotIn(':',value)
            self.assertFalse(value.startswith('\\'))
            self.assertNotIn('..',value)
        self.assertNotIn('SetCurrentDirectoryW(',C)
        self.assertIn('GetCurrentDirectoryW(1024,cwd)',C)
        self.assertIn('!missing(levelFile) || !missing(defaultFile)',C)
        self.assertIn('if (!sameFolder(folder)) return 125;',C)
        self.assertIn('process.directory(clientDirectory(scratch,prefix,executable,arguments))',JAVA)
        self.assertIn('if (!controlOK) return',JAVA)

    def test_no_repair(self):
        code=JAVA[JAVA.index('    private static String reopen85'):JAVA.index('    private static final String V84_ROOT')]
        for required in ['!restarted85(c)','versionCode!=s.getInt("build"', 'treeMatches(drive,true,SHA85)',
                         'progress81(prefix,token)','orbitProfile(prefix,token)','orbitSettings(prefix,token)',
                         'fingerprint78(root)','return readPersistence(']:
            self.assertIn(required,code)
        for bad in ['mkdir','stageX64Emulator','resourceInput','stageV28SetupModule','"W"+token']:
            self.assertNotIn(bad,code)
