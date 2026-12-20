"""Exercise the production return logic with fake Android lifecycle events."""
import shutil
import subprocess
import tempfile
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
SOURCE = (ROOT / "CharoiteNextInstallStatusReceiver.java").read_text()


class ReturnOrder(unittest.TestCase):
    @unittest.skipUnless(shutil.which("java"),"Java source launcher unavailable")
    def test_callbacks(self):
        def part(start,end):
            return SOURCE[SOURCE.index(start):SOURCE.index(end,SOURCE.index(start))]
        logic = (part("    static void expect(", "    static void failed(")
                 + part("    private static final String RETURN_BUILD", "    private static void cancelNotice")
                 + part("    public static void portalVisible", "    private static Intent returnIntent")
                 + part("    static boolean armRecovery(", "    private static void watchReturn("))
        with tempfile.TemporaryDirectory() as tmp:
            source=Path(tmp)/"Harness.java"
            source.write_text(STUBS + logic + CHECKS)
            subprocess.run(["java",str(source)],check=True,timeout=30)


STUBS = r"""
import java.util.*;
class Harness {
    static class SharedPreferences {
        Map<String,Object> data=new HashMap<>();
        String getString(String k,String d){return (String)data.getOrDefault(k,d);}
        boolean contains(String k){return data.containsKey(k);}
        long getLong(String k,long d){return (long)data.getOrDefault(k,d);}
        int getInt(String k,int d){return (int)data.getOrDefault(k,d);}
        boolean getBoolean(String k,boolean d){return (boolean)data.getOrDefault(k,d);}
        Editor edit(){return new Editor();}
        class Editor {
            Map<String,Object> edits=new HashMap<>();
            Editor putLong(String k,long v){edits.put(k,v);return this;}
            Editor putInt(String k,int v){edits.put(k,v);return this;}
            Editor putBoolean(String k,boolean v){edits.put(k,v);return this;}
            Editor putString(String k,String v){edits.put(k,v);return this;}
            Editor remove(String k){edits.put(k,null);return this;}
            boolean commit(){apply();return true;}
            void apply(){edits.forEach((k,v)->{if(v==null)data.remove(k);else data.put(k,v);});}
        }
    }
    static class PackageInfo {
        long lastUpdateTime=System.currentTimeMillis(),version=2;
        long getLongVersionCode(){return version;}
    }
    static class PackageManager {
        PackageInfo info=new PackageInfo();
        PackageInfo getPackageInfo(String n,int flags){return info;}
        PackageManager getInstallSourceInfo(String n){return this;}
        String source="com.charoitx";
        String getInstallingPackageName(){return source;}
        String getInstallerPackageName(String n){return "com.charoitx";}
    }
    static class Context {
        SharedPreferences prefs=new SharedPreferences();
        PackageManager pm=new PackageManager();
        int launches;
        String getPackageName(){return "com.charoitx";}
        PackageManager getPackageManager(){return pm;}
        void startActivity(Intent i){launches++;}
    }
    static class Activity extends Context {
        boolean isFinishing(){return false;}
        boolean isDestroyed(){return false;}
    }
    static class Intent {
        static String ACTION_MAIN="MAIN";
        String action=ACTION_MAIN;
        String getAction(){return action;}
        boolean hasExtra(String k){return true;}
        long getLongExtra(String k,long d){return 2L;}
        boolean getBooleanExtra(String k,boolean d){return false;}
    }
    static class Build {static class VERSION {static int SDK_INT=37;}}
    static class android {static class util {static class Log {
        static void w(String tag,String msg,Exception e){throw new AssertionError(e);}
    }}}
    static SharedPreferences state(Context c){return c.prefs;}
    static final int NOTICE=27412;
    static String shortcut="absent";
    static String activeNotice(Context c,int id){check(id==NOTICE);return shortcut;}
    static void cancelNotice(Context c){}
    static boolean postReturn(Context c,Intent i,boolean b){return false;}
    static void watchReturn(Context c,long b){}
    static Intent returnIntent(Context c,long b){
        Intent i=new Intent();i.action="com.charoitx.action.RETURN_AFTER_UPDATE";return i;
    }
"""

CHECKS = r"""
    static void check(boolean ok){if(!ok)throw new AssertionError();}
    static Activity fresh(){boot.clear();Activity a=new Activity();expect(a,42,2);return a;}
    static Activity approved(){
        Activity a=fresh();
        a.prefs.edit().putString("progress","Android approval requested").commit();
        return a;
    }
    public static void main(String[] args){
        // Galaxy 1319: launcher entry before fallback, no installer callbacks.
        Activity launcher=approved();
        check(armRecovery(launcher));
        Intent main=new Intent();
        bootStarted(launcher,main,false); noteLauncher(launcher,main); bootFocused(launcher);
        recoverPending(launcher);
        portalVisible(launcher); recoverPending(launcher);
        check(launcher.launches==0 && !armRecovery(launcher));
        check("launcher intent".equals(launcher.prefs.getString("boot_route","")));
        for(String key:new String[]{"process_ms","boot_ms","focus_ms","visible_ms"})
            check(launcher.prefs.contains(key));
        for(String key:new String[]{"request_ms","delivery_ms","recovery_ms","callback","package_ms","success_ms","session"})
            check(!launcher.prefs.contains(key));
        check(returnReport(launcher,2).contains("without a recorded return request"));
        Activity missing=approved(); reopen(missing,42,false);
        missing.prefs.edit().putString("notice","posted").apply();
        check(checkReturn(missing,2,false) && !checkReturn(missing,2,true));
        check("absent".equals(missing.prefs.getString("shortcut4","")));
        Activity dismissed=approved(); reopen(dismissed,42,false);
        shortcut="active";
        check(!checkReturn(dismissed,2,false));
        check("active".equals(dismissed.prefs.getString("shortcut4","")));
        shortcut="absent";
        check(checkReturn(dismissed,2,true) && dismissed.launches==1);
        expect(dismissed,43,3);
        check(!dismissed.prefs.contains("shortcut4") && !dismissed.prefs.contains("shortcut15"));
        Activity delayed=approved(); reopen(delayed,-1,true);
        check(delayed.prefs.contains("request_ms"));
        check(checkReturn(delayed,2,false));
        check(!checkReturn(delayed,2,false));
        bootStarted(delayed,new Intent(),false);
        noteLauncher(delayed,new Intent()); bootFocused(delayed);
        check(!delayed.prefs.contains("delivery_ms") && delayed.prefs.contains("focus_ms"));
        check(!checkReturn(delayed,2,true) && delayed.launches==1);
        portalVisible(delayed);
        check(returnReport(delayed,2).contains("without confirmed return delivery"));
        expect(delayed,43,3);
        check(!checkReturn(delayed,2,true) && !delayed.prefs.contains("assistance"));
        check(!delayed.prefs.contains("check4") && !delayed.prefs.contains("focus_ms"));
        Activity hot=approved();reopen(hot,-1,true);bootStarted(hot,new Intent(),false);
        noteLauncher(hot,returnIntent(hot,2),true);bootFocused(hot);
        check(hot.prefs.contains("delivery_ms") && !checkReturn(hot,2,false));
        portalVisible(hot);check(!checkReturn(hot,2,true));
        check(returnReport(hot,2).contains("existing boot") && hot.launches==1);
        Activity stalled=approved();reopen(stalled,42,false);
        bootStarted(stalled,returnIntent(stalled,2),false);bootFocused(stalled);
        check(!checkReturn(stalled,2,false) && checkReturn(stalled,2,true));
        check(stalled.launches==1);
        Activity retry=approved();
        check(armRecovery(retry)); recoverPending(retry); recoverPending(retry);
        check(retry.launches==1 && retry.prefs.contains("recovery_ms"));
        check(!retry.prefs.contains("callback") && !retry.prefs.contains("success_ms"));
        reopen(retry,-1,true); reopen(retry,42,false);
        check(retry.launches==1 && retry.prefs.contains("package_ms") && retry.prefs.contains("success_ms"));
        retry=approved(); check(armRecovery(retry)); reopen(retry,42,false); recoverPending(retry);
        check(retry.launches==1 && !retry.prefs.contains("recovery_ms"));
        retry=approved(); bootStarted(retry,new Intent(),false); recoverPending(retry);
        check(!armRecovery(retry) && retry.launches==0);
        retry=approved(); retry.pm.info.lastUpdateTime-=135000; check(!armRecovery(retry));
        recoverPending(retry); check(retry.launches==0 && retry.prefs.contains("process_ms"));
        retry=approved(); retry.pm.source="external"; recoverPending(retry); check(retry.launches==0);
        retry=approved(); retry.pm.info.version=1; check(!armRecovery(retry)); recoverPending(retry); check(retry.launches==0);
        retry=fresh(); recoverPending(retry); check(retry.launches==0);
        for(boolean packageFirst:new boolean[]{true,false}){
            for(int stage=0;stage<3;stage++){
                Activity a=fresh();
                if(stage>=1)bootStarted(a,new Intent(),false);
                if(stage==2)portalVisible(a);
                reopen(a,packageFirst?-1:42,packageFirst);
                if(stage==0)noteLauncher(a,returnIntent(a,2));
                portalVisible(a);
                reopen(a,packageFirst?42:-1,!packageFirst);
                check(a.launches==(stage==0?1:0));
                check(a.prefs.contains("package_ms") && a.prefs.contains("success_ms"));
                check(a.prefs.contains("visible_ms") && !a.prefs.contains("session"));
                check(returnReport(a,2).contains(stage==0?"automatic launch":"duplicate launch skipped"));
            }
        }
        Activity a=fresh();
        reopen(a,99,false); check(a.launches==0 && !a.prefs.contains("callback"));
        a.pm.info.version=1; portalVisible(a); reopen(a,-1,true);
        check(a.prefs.contains("session") && a.launches==0);
        a.pm.info.version=2; a.pm.info.lastUpdateTime-=130000; reopen(a,42,false); check(a.launches==0);
        a=fresh(); bootStarted(a,new Intent(),false); bootDestroyed(a);
        reopen(a,42,false); reopen(a,-1,true); check(a.launches==1);
        a=fresh(); portalVisible(a); reopen(a,99,false);check(!a.prefs.contains("success_ms"));
    }
}
"""
