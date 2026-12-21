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
        for(int invalid:new int[]{-1,0,1,2,3,4,5,6,7,8,9,10,13}) {
            try {runGui93(c,invalid,target);throw new AssertionError();}
            catch(IllegalArgumentException expected){}
        }
        for(int n=11;n<=12;n++){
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

    def test_label_regions_exclude_border_and_caption(self):
        start = HOST.index("private static int edges93")
        end = HOST.index("private void measure93",start)
        src = "class Regions {\n" + HOST[start:end] + """
    public static void main(String[] args) {
        int[] pixels=new int[221*147];
        java.util.Arrays.fill(pixels,0xffefefef);
        java.util.Arrays.fill(pixels,0,221*22,0xff0000aa);
        if(edges93(pixels,221,147,3,22,215,122,17)!=0) throw new AssertionError("blank client");
        for(int x=66;x<160;x+=3) pixels[221*58+x]=0xff000000;
        if(edges93(pixels,221,147,3,22,215,122,17)<=0) throw new AssertionError("line two");
        if(edges93(pixels,221,147,3,22,215,122,7)!=0) throw new AssertionError("line one");
        if(edges93(pixels,221,147,3,30,215,122,17)!=-1) throw new AssertionError("bounds");
    }
}
"""
        with tempfile.TemporaryDirectory() as directory:
            path=Path(directory)/"Regions.java"
            path.write_text(src)
            subprocess.run(["java","-XX:-UsePerfData",str(path)], check=True)
        self.assertIn('verified && n>=5 && "yes".equals(seen)',HOST)

    def test_galaxy_window_selection(self):
        start = HOST.index("private static boolean mainCandidate93")
        end = HOST.index("// Zoom the Android", start)
        size = HOST[HOST.index("private static boolean readableSize93"):HOST.index("// Win32App uses")]
        src = "class Selection {\n" + size + HOST[start:end] + """
    public static void main(String[] args) {
        if(readableSize93(6,25,0,0) || readableSize93(180,94,0,0)
                || !readableSize93(220,135,214,110)) throw new AssertionError("About geometry");
        int style = 0x14cf0000;
        if (!mainCandidate93(style,0,220,110)) throw new AssertionError("Galaxy 1354");
        if (!mainCandidate93(style,0,640,480)) throw new AssertionError("Default size");
        if (mainCandidate93(style,0,1,1) || mainCandidate93(style,1,640,480)
                || mainCandidate93(style|0x40000000,0,220,110)
                || mainCandidate93(style&~0x10000000,0,220,110)
                || mainCandidate93(0x90000000,0,220,110))
            throw new AssertionError("Unexpected main window");
        if (!dialogCandidate93(0x90c800c0,0x20032,0x20032)
                || dialogCandidate93(0x90000000,0x20032,0x20032)
                || dialogCandidate93(0x90c800c0,0x20033,0x20032))
            throw new AssertionError("Dialog or menu misclassified");
    }
}
"""
        with tempfile.TemporaryDirectory() as directory:
            path = Path(directory) / "Selection.java"
            path.write_text(src)
            subprocess.run(["java", "-XX:-UsePerfData", str(path)], check=True)
        self.assertIn("gui93<11 || gui93>12", HOST)
        self.assertIn("n>11?report93(a,11)", HOST)
        self.assertIn("n>12?report93(a,12)", HOST)
