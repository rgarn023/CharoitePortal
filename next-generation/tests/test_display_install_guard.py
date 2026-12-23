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
        start = INSTALLER.index('if(!phoneDisplay(activity,"preflight"))')
        self.assertLess(start, INSTALLER.index('canRequestPackageInstalls()'))
        self.assertLess(start, INSTALLER.index('installer.createSession('))
        self.assertLess(INSTALLER.index('phoneDisplay(activity,"handoff")'),commit)
        approval = INSTALLER.split('static void showInstallerConfirmation',1)[1]
        self.assertLess(approval.index('if(!ready)'),approval.index('owner.startActivity(confirmation)'))
        self.assertIn('owner.hasWindowFocus()',approval)
        self.assertNotIn('context.startActivity(confirmation)',INSTALLER)

    def test_display_event_timeline(self):
        code=INSTALLER[INSTALLER.index("    private static final class Timeline"):INSTALLER.index("    private static volatile Watch")]
        code=code.replace("android.view.","").replace("android.hardware.display.","").replace("android.os.","")
        src=r"""
class TraceTest {
    static Object MAIN=new Object();
    static class SystemClock { static long tick=200; static long elapsedRealtime(){return tick++;} }
    static class Display {
        static final int DEFAULT_DISPLAY=0;
        int getDisplayId(){return 8;}
        boolean isValid(){return true;}
        static class Mode {int getPhysicalWidth(){return 1920;} int getPhysicalHeight(){return 1080;}}
        Mode getMode(){return new Mode();}
        float getRefreshRate(){return 60;}
        int getRotation(){return 1;}
        int getState(){return 2;}
    }
    static class DisplayManager {
        interface DisplayListener {}
        boolean closed;
        void registerDisplayListener(DisplayListener l,Object handler){}
        void unregisterDisplayListener(DisplayListener l){closed=true;}
        Display[] getDisplays(){return new Display[]{new Display()};}
        Display getDisplay(int id){if(id==7)throw new IllegalStateException(); return new Display();}
    }
    static class Activity { DisplayManager getSystemService(Class<?> c){return new DisplayManager();} }
""" + code + r"""
    static void check(boolean ok){if(!ok) throw new AssertionError();}
    public static void main(String[] args) {
        Watch w=new Watch(new Activity());
        w.trace=new Timeline(100);
        check(w.snapshot().contains("#8 1920x1080 @60Hz rot=90"));
        w.onDisplayChanged(0);
        check(!w.changed && w.trace.summary(201).contains("+100 ms · changed #0 · observed"));
        w.onDisplayChanged(8);
        check(w.changed && w.trace.summary(202).contains("+101 ms · changed #8 · hold"));
        w.onDisplayRemoved(8);
        w.onDisplayAdded(7);
        String r=w.trace.summary(204);
        check(r.contains("removed #8") && r.contains("added #7 · hold · unavailable"));
        for(int i=0;i<1000;i++)w.onDisplayChanged(8);
        r=w.trace.summary(1500);
        check(r.contains("added 1, removed 1, changed 1002") && r.contains("995 intervening"));
        check(r.contains("+1103 ms") && r.length()<1200);
        check(w.trace.windowReport(1500,"A","B").contains("First blocking display event · +101 ms · changed #8"));
        Timeline burst=new Timeline(100);
        for(int i=0;i<10;i++)burst.record(100+i,"changed",0,false,"primary");
        check(burst.windowReport(115,"A","B").contains("First blocking display event · none"));
        burst.record(120,"removed",195,true,"disconnected");
        burst.record(125,"added",195,true,"reconnected");
        for(int i=0;i<1000;i++)burst.record(130+i,"changed",0,false,"primary");
        String report=burst.windowReport(1150,"#0 and #195","#0 and #195");
        check(report.contains("First blocking display event · +20 ms · removed #195"));
        check(report.contains("added 1, removed 1, changed 1010") && report.length()<1200);
        check(report.contains("Displays at second sample\n#0 and #195"));
        w.close(); check(w.manager.closed);
        Watch install=new Watch(new Activity());
        install.onDisplayChanged(0);check(!install.changed && install.trace==null);
        install.onDisplayAdded(8);check(install.changed);
        Watch unplug=new Watch(new Activity());unplug.onDisplayRemoved(8);check(unplug.changed);
    }
}
"""
        with tempfile.TemporaryDirectory() as directory:
            path=Path(directory)/"TraceTest.java"
            path.write_text(src)
            subprocess.run(["java","-XX:-UsePerfData",str(path)],check=True)

    def test_focus_sequence_and_callback_windows(self):
        timeline=INSTALLER[INSTALLER.index("    private static final class Timeline"):INSTALLER.index("    // Keep even a brief")]
        src="class FocusTest {"+timeline+"""
    static void check(boolean ok){if(!ok) throw new AssertionError();}
    public static void main(String[] args) {
        for(int mask=0;mask<16;mask++) {
            Timeline t=new Timeline(500);
            t.ownerFocus(510,true);
            check(!t.completed(true) && t.focusSummary(true).contains("skipped"));
            t.record(550,"changed",0,false,"");
            t.open(2000);
            if((mask&1)==0)t.ownerFocus(2010,false);
            if((mask&2)==0)t.dialogFocus(2020);
            t.record(2200,"changed",9,true,"");
            t.record(2300,"changed",0,false,"");
            t.ownerFocus(3500,true);
            check(!t.completed(true));
            t.dismiss(4000);
            t.dialogFocus(4001);
            if((mask&4)==0)t.ownerFocus(4010,true);
            boolean focused=(mask&8)==0;
            check(t.completed(focused)==(mask==0));
            check(t.focusSummary(focused).contains("1 / 2 / 0"));
            if(mask==0)check(t.focusSummary(true).contains("+3500 ms / +3510 ms"));
        }
    }
}
"""
        with tempfile.TemporaryDirectory() as directory:
            path=Path(directory)/"FocusTest.java"
            path.write_text(src)
            subprocess.run(["java","-XX:-UsePerfData",str(path)],check=True)

    def test_handoff_simulation_has_no_installer_side_effects(self):
        simulation=INSTALLER.split('private static final class FocusProbe',1)[1].split('// Recover only',1)[0]
        for required in ['focus::open,1500','focus::dismiss,3500','focus.finish()',
                         'removeOnWindowFocusChangeListener(portalListener)',
                         'removeOnWindowFocusChangeListener(dialogListener)','new Watch(owner)','probe.close()', 'inspect(owner,null,before)',
                         'inspect(owner,null,after)', 'readyForApproval(', 'owner.hasWindowFocus()']:
            self.assertIn(required,simulation)
        for forbidden in ['activeWatch','currentOwner','PackageInstaller','startActivity','openPinned',
                          'updateWithConsent','phoneDisplay(', 'recordDisplay','InstallStatusReceiver']:
            self.assertNotIn(forbidden,simulation)

    def test_read_only_check(self):
        checker=(ROOT/'CharoiteNextUpdateChecker.java').read_text()
        screen=checker.split('private static String displaySnapshot',1)[1].split('static void openNotificationSettings',1)[0]
        self.assertIn('inspect(activity,null,details)',screen)
        for forbidden in ['updateWithConsent','PackageInstaller','startActivity','beginDisplayLog','fetchPublicReleases']:
            self.assertNotIn(forbidden,screen)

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
        for(int i=0;i<32;i++)
            if(readyForApproval((i&1)==0,(i&2)==0,(i&4)==0,(i&8)!=0,(i&16)==0)!=(i==0))
                throw new AssertionError("approval state "+i);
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

class UpdateWindowGuard(unittest.TestCase):
    def test_window_decision(self):
        start=INSTALLER.index("    static boolean windowReady")
        decision=INSTALLER[start:INSTALLER.index("    // Only called on the UI thread",start)]
        with tempfile.TemporaryDirectory() as tmp:
            path=Path(tmp)/"WindowGuard.java"
            path.write_text("class WindowGuard {"+decision+"""
                public static void main(String[] args){
                    for(int i=0;i<16;i++)
                        if(windowReady((i&1)==0,(i&2)==0,(i&4)==0,(i&8)!=0)!=(i==0))
                            throw new AssertionError("window "+i);
                }
            }""")
            subprocess.run(["java",str(path)],check=True,timeout=60)

    def test_transition_order_and_test_isolation(self):
        live=INSTALLER.split('public static void updateWithConsent',1)[1].split('private static HttpURLConnection',1)[0]
        self.assertNotIn('progress.show()',live)
        order=['ui.begin(false)', 'requireWindow(activity,ui,watch,"progress",500)',
               'getPackageInstaller()', 'retainedSession(installer,', 'connection=openPinnedGitHubAsset',
               'length!=expectedBytes','requireWindow(activity,ui,watch,"session",0)',
               'installer.createSession(params)','APK SHA-256 mismatch',
               'requireWindow(activity,ui,watch,"verified window",0)','session.commit(']
        cursor=0
        for token in order:
            cursor=live.index(token,cursor)+len(token)
        dry=INSTALLER.split('public static void testUpdateWindow',1)[1].split('private static void error',1)[0]
        self.assertEqual(dry.count("sampleWindow(owner,ui,probe,"),2)
        self.assertIn("probe.trace=new Timeline(tapped)",dry)
        self.assertIn("probe.trace.windowReport(sampled,initialDisplays,probe.snapshot())",dry)
        self.assertIn("probe.close()",dry)
        for token in ('getPackageInstaller','updateWithConsent','openPinned','recordDisplay',
                      'startActivity','createSession','requireWindow('):
            self.assertNotIn(token,dry)
