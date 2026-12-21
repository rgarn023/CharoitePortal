import subprocess
import tempfile
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
PROBE = (ROOT / "CharoiteWine29V28FocusedInfProbe.java").read_text()
HOST = (ROOT / "WineActivity.java").read_text()


class Gui93(unittest.TestCase):
    def test_launcher_integrity(self):
        """Exercise actual Java staging and dispatch with in-memory assets."""
        src = """
import java.io.*;
import java.util.*;
import java.security.*;
class GuiTest {
"""
        for signature in ("private static File child(", "private static void mkdir(",
                          "private static String hex(", "private static void stageV28SetupModule(",
                          "private static String verifyX64Asset(", "public interface WindowLauncher",
                          "private static final class Gui93", "public static String runGui93("):
            start = PROBE.index(signature)
            src += PROBE[start:PROBE.index("\n    }", start)+6] + "\n"
        src += """
    static class Context { byte[] image=new byte[2048]; byte[] sums; }
    static byte[] readStandaloneAsset(Context c,String name,int limit){
        if(name.equals("wine29-v93/Win32App.exe")) return c.image;
        if(name.equals("wine29-v93/SHA256SUMS")) return c.sums;
        throw new AssertionError();
    }
    static String runX64Window(Context c,WindowLauncher w){return "ok";}
    static int calls;
    public static void main(String[] args) throws Exception {
        Context c=new Context();
        c.sums=(hex(MessageDigest.getInstance("SHA-256").digest(c.image))+"  Win32App.exe").getBytes();
        WindowLauncher target=(host,cmd,env)->{
            if(!cmd[0].equals("loader") || !cmd[1].equals(new File(host,"Win32App.exe").getCanonicalPath())
                    || !env[0].equals("test") || !Arrays.equals(c.image,java.nio.file.Files.readAllBytes(new File(cmd[1]).toPath())))
                throw new AssertionError();
            calls++;
        };
        for(int invalid:new int[]{-1,0,3}) {
            try {runGui93(c,invalid,target);throw new AssertionError();}
            catch(IllegalArgumentException expected){}
        }
        for(int n=1;n<=2;n++){
            File host=new File(args[0],"host"+n);
            Gui93 launcher=new Gui93(c,n,target);
            String[] cmd={"loader","old"}, env={"test"};
            c.image[0]=1;
            try {launcher.launch(host,cmd,env);throw new AssertionError();}
            catch(SecurityException expected){}
            if(host.exists())throw new AssertionError();
            c.image[0]=0;
            launcher.launch(host,cmd,env);
            try {launcher.launch(host,cmd,env);throw new AssertionError();}
            catch(SecurityException expected){}
        }
        if(calls!=2)throw new AssertionError();
    }
}
"""
        with tempfile.TemporaryDirectory() as directory:
            path = Path(directory) / "GuiTest.java"
            path.write_text(src)
            subprocess.run(["java", "-XX:-UsePerfData", str(path), directory], check=True)

    def test_two_scoped_reports(self):
        self.assertIn('scratchName="charoite-next-gui-v93-"+((Gui93)launcher).attempt', PROBE)
        self.assertIn('"charoite-next-gui-v93-"+n+"/x64-window-native.log"', HOST)
        report = HOST[HOST.index("private static String report93"):HOST.index("public static void offer93")]
        for evidence in ("getPid()", "getTimestamp()", "getProcessName()", "REASON_EXIT_SELF",
                         "getStatus()==0", "ok && marker", "main frame", "owned dialog after input",
                         "dialog closed"):
            self.assertIn(evidence, report)
        self.assertIn("owners93.get(hwnd)!=main93", HOST)
        self.assertIn("!v.getGlobalVisibleRect", HOST)
