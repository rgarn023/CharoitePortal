"""Regression tests for two-stage restart proof without an Android device."""
from pathlib import Path
import tempfile
import subprocess
import unittest

ROOT=Path(__file__).resolve().parents[1]
JAVA=(ROOT/'CharoiteWine29V28FocusedInfProbe.java').read_text()


class PortalRestart(unittest.TestCase):
    def test_process_and_files(self):
        source = """import java.io.*;
import java.nio.file.*;
import java.security.MessageDigest;
class Check {
    static void check(boolean v) { if (!v) throw new AssertionError(); }
    static String hex(byte[] b) { return java.util.Arrays.toString(b); }
""" + JAVA[JAVA.index("    private static boolean changedProcess"):JAVA.index("    private static boolean restarted78")] + JAVA[JAVA.index("    private static String digest78"):JAVA.index("    private static ProcessBuilder serverBuilder")] + """
    public static void main(String[] args) throws Exception {
        check(!changedProcess(23,10,23,10));
        check(!changedProcess(23,10,24,10));
        check(!changedProcess(23,10,23,12));
        check(!changedProcess(23,10,24,1));
        check(!changedProcess(-1,-1,24,30));
        check(changedProcess(23,10,24,12));
        File dir=new File(args[0]);
        for(String file:new String[]{"runtime/lib/wine/aarch64-windows/test.exe","runtime/lib/wine/arm64-windows/boot.exe",
                "runtime/share/wine/nls/test.nls","runtime/share/wine/wine.inf","prefix/drive_c/windows/system32/xtajit64.dll",
                "prefix/drive_c/windows/system32/libarm64ecfex.dll"}) {
            Path p=dir.toPath().resolve(file);
            Files.createDirectories(p.getParent());
            Files.writeString(p,"first");
        }
        String before=fingerprint78(dir);
        check(before.equals(fingerprint78(dir)));
        Path exe=dir.toPath().resolve("runtime/lib/wine/aarch64-windows/test.exe");
        Files.writeString(exe,"other");
        check(!before.equals(fingerprint78(dir)));
        Files.delete(exe);
        try { fingerprint78(dir); throw new AssertionError(); } catch(SecurityException expected) {}
        Files.createSymbolicLink(exe,dir.toPath().resolve("runtime/share/wine/wine.inf"));
        try { fingerprint78(dir); throw new AssertionError(); } catch(SecurityException expected) {}
    }
}
"""
        with tempfile.TemporaryDirectory() as folder:
            src=Path(folder)/'Check.java'
            src.write_text(source)
            subprocess.run(['java',str(src),folder],check=True,timeout=60)

    def test_reader_does_not_recreate(self):
        reader=JAVA[JAVA.index("    private static String readAfterRestart"):JAVA.index("    private static final String V77_ROOT")]
        order=['!restarted78(c)','new File(c.getNoBackupFilesDir().getCanonicalFile(),V78_ROOT)',
               'v77DiskFile(prefix,token)','v77Registry(prefix,token)','if (!disk || !registry)',
               'verifyV6Native(c)','fingerprint78(root)','return readPersistence(']
        self.assertEqual(sorted(reader.index(x) for x in order),[reader.index(x) for x in order])
        for forbidden in ('mkdir','stageX64Emulator','prepareFreshDriveC','"W"+token','Provider.RESTART','V77_ROOT'):
            self.assertNotIn(forbidden,reader)

    def test_preserve_reports(self):
        host=(ROOT/'WineActivity.java').read_text()
        for v in ('77','78'):
            self.assertIn('hasV'+v+'(portal)',host)
        self.assertIn('if (restart) scratchName=V78_ROOT;',JAVA)
        self.assertIn('if (!restart) saveV77(',JAVA)
        self.assertIn('if (pass && restart)',JAVA)
        self.assertIn('if (!reg) return trace+',JAVA)
        self.assertIn('if (new File(scratch,"reader.log").exists()',JAVA)
