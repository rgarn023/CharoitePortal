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
                 + part("    static boolean armRecovery(", "    // Bound diagnostics"))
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
        String getAction(){return ACTION_MAIN;}
        boolean hasExtra(String k){return true;}
        long getLongExtra(String k,long d){return 2L;}
        boolean getBooleanExtra(String k,boolean d){return false;}
    }
    static class Build {static class VERSION {static int SDK_INT=37;}}
    static class android {static class util {static class Log {
        static void w(String tag,String msg,Exception e){throw new AssertionError(e);}
    }}}
    static SharedPreferences state(Context c){return c.prefs;}
    static void cancelNotice(Context c){}
    static boolean postReturn(Context c,Intent i,boolean b){return false;}
    static Intent returnIntent(Context c,long b){return new Intent();}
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
                if(stage==0)noteLauncher(a,new Intent());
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
