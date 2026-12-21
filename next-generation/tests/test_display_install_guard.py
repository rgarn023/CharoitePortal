"""Compile the actual updater decision and retained session readback on a host JVM."""
import subprocess
import tempfile
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
INSTALLER = (ROOT / "CharoiteNextInAppInstaller.java").read_text()


class DisplayGuard(unittest.TestCase):
    def test_install_order(self):
        commit = INSTALLER.index("session.commit(")
        check = INSTALLER.index('phoneDisplay(activity,"commit")')
        self.assertLess(INSTALLER.index("APK SHA-256 mismatch"), check)
        self.assertLess(check, commit)
        self.assertIn("!phoneAtStart", INSTALLER[check:commit])
        self.assertIn("!committed && !held", INSTALLER)
        self.assertLess(INSTALLER.index("!allowApproval(owner,"),INSTALLER.index("owner.startActivity(confirmation)"))
        self.assertLess(INSTALLER.index("!allowApproval(context,"),INSTALLER.index("context.startActivity(confirmation)"))

    def test_phone_only_and_reverification(self):
        guard = INSTALLER[INSTALLER.index("static boolean allowPhoneInstall"):INSTALLER.index("static boolean phoneDisplay")]
        saved = INSTALLER[INSTALLER.index("private static int retainedSession"):INSTALLER.index("public static void updateWithConsent")]
        src = """
import java.io.*;
import java.util.*;
import java.security.*;
import java.util.concurrent.atomic.AtomicBoolean;
class Probe {
    static class Prefs {
        int getInt(String k,int d){return 7;}
        long getLong(String k,long d){return 42;}
        String getString(String k,String d){return digest;}
        Prefs edit(){return this;}
        Prefs clear(){return this;}
        boolean commit(){return true;}
    }
    static class PackageInstaller {
        boolean abandoned;
        static class Session implements AutoCloseable {
            public void close(){}
            InputStream openRead(String name){return new ByteArrayInputStream(data);}
        }
        Session openSession(int id){return new Session();}
        void abandonSession(int id){abandoned=true;}
    }
    static byte[] data={1,2,3};
    static String digest;
""" + guard + saved.replace("android.content.SharedPreferences","Prefs") + """
    public static void main(String[] args) throws Exception {
        for(int i=0;i<16;i++)
            if(allowPhoneInstall((i&1)!=0,i&2,(i&4)==0?1:2,(i&8)==0)!=(i==0))
                throw new AssertionError("display state "+i);
        digest="sha256:"+HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data));
        for(int scenario=0;scenario<5;scenario++){
            PackageInstaller pi=new PackageInstaller();
            if(scenario==4)data[0]=9;
            int result=retainedSession(pi,new Prefs(),scenario==1?43:42,scenario==2?4:3,
                    digest,new AtomicBoolean(scenario==3));
            if(result!=(scenario==0?7:-1) || pi.abandoned!=(scenario!=0))
                throw new AssertionError("session "+scenario);
        }
    }
}
"""
        with tempfile.TemporaryDirectory() as directory:
            path=Path(directory)/"Probe.java"
            path.write_text(src)
            subprocess.run(["java","-XX:-UsePerfData",str(path)],check=True)
