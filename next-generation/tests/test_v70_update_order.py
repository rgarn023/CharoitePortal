"""Exercise the production return logic with fake Android lifecycle events."""
import shutil
import subprocess
import tempfile
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
SOURCE = (ROOT / "CharoiteNextInstallStatusReceiver.java").read_text()


class ReturnOrder(unittest.TestCase):
    def test_match_fresh_notification(self):
        start=SOURCE.index('    private static final int FRESH_OPEN=')
        method=SOURCE[start:SOURCE.index('    private static boolean scheduleVerification',start)]
        src=r"""
class Shortcut {
    static final String CHANNEL="next_update_complete",NOTICE_TAP="tap";
    static final int NOTICE=27412;
    static boolean enabled=true;
    static String notificationState(Context c){return enabled?"available":"notifications disabled";}
    static class Intent {Intent putExtra(String name,boolean value){return this;}}
    static Intent returnIntent(Context c,long b){return new Intent();}
    static class PendingIntent {
        static final int FLAG_NO_CREATE=1,FLAG_IMMUTABLE=2;
        static PendingIntent getActivity(Context c,int id,Intent i,int flags){
            if(id!=101376 || flags!=3)throw new AssertionError();
            return c.existing;
        }
    }
    static class Context {
        PendingIntent existing=new PendingIntent();
        NotificationManager manager=new NotificationManager();
        NotificationManager getSystemService(Class<?> c){return manager;}
    }
    static class Notification {
        String channel=CHANNEL;
        PendingIntent contentIntent;
        String getChannelId(){return channel;}
    }
    static class Item {
        int id=NOTICE; String tag;
        Notification n=new Notification();
        int getId(){return id;}
        String getTag(){return tag;}
        Notification getNotification(){return n;}
    }
    static class NotificationManager {
        Item item=new Item();
        Item[] getActiveNotifications(){return new Item[]{item};}
    }
""" + method.replace("android.service.notification.StatusBarNotification","Item") + """
    public static void main(String[] args){
        String[] expected={"verified","notifications disabled","fresh tap token missing",
            "notification not active","notification not active","channel mismatch","tap token mismatch",
            "active notification query failed","tap action missing"};
        for(int i=0;i<expected.length;i++){
            Context c=new Context();
            Item item=c.manager.item;
            item.n.contentIntent=c.existing;
            enabled=i!=1;
            if(i==2)c.existing=null;
            if(i==3)item.id=27413;
            if(i==4)item.tag="unrelated";
            if(i==5)item.n.channel="different";
            if(i==6)item.n.contentIntent=new PendingIntent();
            if(i==7)c.manager=null;
            if(i==8)item.n.contentIntent=null;
            if(!expected[i].equals(shortcutStatus(c,1376)))throw new AssertionError(i);
        }
    }
}
"""
        with tempfile.TemporaryDirectory() as tmp:
            source=Path(tmp)/'Shortcut.java'
            source.write_text(src)
            subprocess.run(['java','-XX:-UsePerfData',str(source)],check=True,timeout=45)

    @unittest.skipUnless(shutil.which("java"),"Java source launcher unavailable")
    def test_callbacks(self):
        def part(start,end):
            return SOURCE[SOURCE.index(start):SOURCE.index(end,SOURCE.index(start))]
        logic = (part("    static void expect(", "    static void failed(")
                 + part("    private static final String RETURN_BUILD", "    private static void cancelNotice")
                 + part("    public static void portalVisible", "    private static Intent returnIntent")
                 + part("    static boolean armRecovery(", "    private static void watchReturn(")
                 + part("    private static String exitDetail(", "    private static String exitSummary(")
                 + part("    static String handoffSummary(", "    public static void showReport(")
                 + part("    private static void recordLaunchWarning(", "    private static void watchLaunchPolicy("))
        with tempfile.TemporaryDirectory() as tmp:
            source=Path(tmp)/"Harness.java"
            base=STUBS.replace("    static class Context {", "    static class Context {\n"+START_SERVICE)
            source.write_text(base + START_TYPES + logic + CHECKS)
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
    static class CharoiteNextInAppInstaller {
        static boolean phoneDisplay(Context c,String stage){return c.phone;}
    }
    static class Context {
        Context getApplicationContext(){return this;}
        boolean phone=true;
        SharedPreferences prefs=new SharedPreferences();
        PackageManager pm=new PackageManager();
        int launches;
        String getPackageName(){return "com.charoitx";}
        PackageManager getPackageManager(){return pm;}
        void startActivity(Intent i){launches++;}
    }
    static class Activity extends Context {
        boolean isTaskRoot(){return true;}
        int getTaskId(){return 8;}
        boolean isFinishing(){return false;}
        boolean isDestroyed(){return false;}
    }
    static class Intent {
        static String ACTION_MAIN="MAIN";
        static final int FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY=0x100000;
        int flags;
        int getFlags(){return flags;}
        String action=ACTION_MAIN;
        String getAction(){return action;}
        boolean tap;
        boolean hasExtra(String k){return true;}
        long version=2;
        long getLongExtra(String k,long d){return version;}
        boolean getBooleanExtra(String k,boolean d){return tap;}
    }
    static class Build {static String MANUFACTURER="samsung",MODEL="SM-S948U"; static class VERSION {static int SDK_INT=37;}}
    static class android {static class os {static class SystemClock {static long elapsedRealtimeNanos(){return System.nanoTime();}} static class Process {static int myPid(){return 123;}}} static class util {static class Log {
        static void w(String tag,String msg,Exception e){throw new AssertionError(e);}
    }}}
    static SharedPreferences state(Context c){return c.prefs;}
    static final int NOTICE=27412;
    static String shortcut="absent";
    static String activeNotice(Context c,int id){check(id==NOTICE);return shortcut;}
    static void cancelNotice(Context c){}
    static Runnable queued;
    static int published;
    static boolean queueOK=true;
    static boolean scheduleVerification(Context c,Runnable r){if(queueOK) queued=r;return queueOK;}
    static String publishShortcut(Context c,Intent launch,boolean pending,boolean fresh){
        check(fresh && !pending && launch.version==1376);
        published++;
        return notifyAvailable?"posted":"disabled";
    }
    static String shortcutStatus(Context c,long build){return "active".equals(shortcut)?"verified":shortcut;}
    static void verifyNow(){Runnable r=queued;queued=null;if(r!=null)r.run();}
    static boolean notifyAvailable;
    static int posted;
    static boolean postReturn(Context c,Intent i,boolean b){if(notifyAvailable) posted++; return notifyAvailable;}
    static void watchReturn(Context c,long b){}
    static void watchLaunchPolicy(Context c,long b){}
    static void sampleTasks(Context c,SharedPreferences.Editor e,String key) {
        e.putString(key,"retained").putInt(key+"_id",8);
    }
    static Intent returnIntent(Context c,long b){
        Intent i=new Intent();i.version=b;i.action="com.charoitx.action.RETURN_AFTER_UPDATE";return i;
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
    static Activity controlPhone(){
        Activity a=approved();
        a.pm.info.version=1376;
        a.prefs.edit().putLong("expected",1376).putLong("target",1376).putString("backup","posted").apply();
        return a;
    }
    static void isolationTests(){
        check(verifiedReturnPolicy(1376) && verifiedReturnPolicy(1500) && !verifiedReturnPolicy(1375));
        Build.MODEL="other";check(!verifiedReturnPolicy(1376));Build.MODEL="SM-S948U";
        Build.MANUFACTURER="other";check(!verifiedReturnPolicy(1376));Build.MANUFACTURER="Samsung";
        notifyAvailable=true;
        for(int route=0;route<3;route++){
            shortcut="active";
            Activity a=controlPhone();
            a.prefs.edit().remove("backup").apply();
            published=0;
            if(route==0)reopen(a,42,false);
            else if(route==1)reopen(a,-1,true);
            else recoverPending(a);
            check(queued!=null && published==1 && a.launches==0);
            reopen(a,-1,true);reopen(a,42,false);recoverPending(a);
            check(published==1 && a.launches==0);
            verifyNow();
            check("verified".equals(a.prefs.getString("fresh_check","")));
            check(a.prefs.getLong("control_build",-1)==1376 && !armRecovery(a));
            check(!checkReturn(a,1376,false) && a.prefs.contains("check4"));
            shortcut="absent";
            recoverPending(a);reopen(a,-1,true);reopen(a,42,false);
            check(a.launches==0 && !a.prefs.contains("request_ms") && !a.prefs.contains("attempted"));
            check(a.prefs.contains("success_ms") && a.prefs.contains("package_ms"));
            check(handoffSummary(a.prefs,1376).contains("No launch requested"));
            Intent entry=route==0?returnIntent(a,1376):new Intent();
            entry.tap=route==0;
            bootStarted(a,entry,false);noteLauncher(a,entry);portalVisible(a);
            check(a.prefs.contains("delivery_ms")==entry.tap);
            check(returnReport(a,1376).contains(entry.tap?"notification tap":"without an explicit"));
            check(!checkReturn(a,1376,true) && a.prefs.contains("check15"));
            reopen(a,-1,true);check(a.launches==0);
            expect(a,43,1377);
            check(!a.prefs.contains("control_build") && !a.prefs.contains("control_ms") && !a.prefs.contains("control_reason"));
        }
        shortcut="active";
        Activity ext=controlPhone();ext.phone=false;reopen(ext,42,false);
        check(ext.launches==0 && !ext.prefs.contains("control_build"));
        for(int scenario=0;scenario<4;scenario++){
            Activity change=controlPhone();reopen(change,42,false);
            check(queued!=null);
            if(scenario==0)change.phone=false;
            if(scenario==1){
                bootStarted(change,new Intent(),false);
                check(change.prefs.contains("entry_success"));
                check(change.prefs.getString("boot_stage","").startsWith("shortcut check started"));
            }
            if(scenario==2)expect(change,43,1377);
            if(scenario==3)portalVisible(change);
            verifyNow();
            check(change.launches==0 && !change.prefs.contains("control_build"));
            if(scenario==0)check(change.prefs.contains("manual_display_return"));
        }
        for(int i=0;i<5;i++) {
            Activity a=controlPhone();
            shortcut=i==0?"absent":i==1?"unknown":"active";
            notifyAvailable=i!=2;
            queueOK=i!=3;
            if(i==4)Build.VERSION.SDK_INT=36;
            reopen(a,42,false);verifyNow();reopen(a,-1,true);
            if(i<4)check(a.prefs.contains("fresh_check"));
            check(a.launches==1 && !a.prefs.contains("control_build"));
        }
        Build.VERSION.SDK_INT=37;
        shortcut="absent";notifyAvailable=false;posted=0;
    }
    public static void main(String[] args){
        Activity early=controlPhone();
        bootStarted(early,new Intent(),false);
        portalVisible(early);
        reopen(early,99,false);
        check(!early.prefs.contains("entry_success"));
        reopen(early,42,false);
        reopen(early,-1,true);
        check(early.prefs.contains("entry_package") && early.prefs.contains("entry_success"));
        check(early.prefs.getString("boot_stage","").startsWith("no callback entry"));
        check(early.launches==0 && !early.prefs.contains("fresh_post"));
        expect(early,43,1377);
        check(!early.prefs.contains("entry_package") && !early.prefs.contains("entry_success") && !early.prefs.contains("boot_stage"));
        check(exitDetail(null).contains("unavailable"));
        check(exitDetail("private /data/person").contains("no recognized"));
        check(exitDetail("Package REPLACED /data/person").equals("description mentions replace, package"));
        Activity a0=controlPhone();
        bootStarted(a0,new Intent(),true);
        SharedPreferences p0=a0.prefs;
        check(taskEvidence(p0).endsWith("true / true / unknown"));
        p0.edit().putInt("approval_task",8).putLong("boot_elapsed_ns",82200000000L).putLong("boot_ns",2000000000L).putLong("boot_ms",500).apply();
        check(taskEvidence(p0).endsWith(" / same"));
        check(taskChain(p0).equals("incomplete"));
        p0.edit().putInt("process_task_id",8).apply();
        check(taskChain(p0).equals("same throughout"));
        p0.edit().putInt("approval_task",9).apply();
        check(taskChain(p0).startsWith("changed before") && taskEvidence(p0).endsWith(" / different"));
        p0.edit().putInt("process_task_id",9).apply();
        check(taskChain(p0).startsWith("changed between"));
        check(StartHistory.read(a0,p0).contains("0 / 0 / 0 / 0"));
        ApplicationStartInfo row=new ApplicationStartInfo();
        a0.am.rows.add(row);
        check(StartHistory.read(a0,p0).contains(" · 1 / 0 / 0"));
        row.times.put(0,0L);
        check(StartHistory.read(a0,p0).contains(" · 1 / 0 / 0"));
        row.times.put(0,1000000000L);
        check(StartHistory.read(a0,p0).endsWith("500 ms before window"));
        row.times.put(0,2100000000L);
        check(StartHistory.read(a0,p0).endsWith("100 ms after boot"));
        row.times.put(0,82167000000L);
        check(StartHistory.read(a0,p0).contains("80200 ms / 1"));
        check(StartHistory.read(a0,p0).startsWith("no matching start"));
        row.times.put(0,2000000001L);
        check(StartHistory.read(a0,p0).endsWith("<1 ms after boot"));
        row.times.put(0,1700000000L);
        row.pid=456;
        check(StartHistory.read(a0,p0).contains("1 / 0 / 0 / 0"));
        row.pid=123;
        row.name="com.charoitx:other";
        check(StartHistory.read(a0,p0).contains("1 / 1 / 0 / 0"));
        row.name="com.charoitx";
        check(StartHistory.read(a0,p0).startsWith("launcher / cold / 300 ms before boot"));
        check(StartHistory.read(a0,p0).contains("1 / 1 / 1 / 1"));
        row.reason=7;
        check(StartHistory.read(a0,p0).startsWith("Recents"));
        a0.am.rows.add(row);
        check(StartHistory.read(a0,p0).startsWith("multiple"));
        expect(a0,45,1377);
        check(!p0.contains("boot_pid") && !p0.contains("boot_saved") && !p0.contains("approval_task"));
        isolationTests();
        // A backup posted by the previous APK can work without a callback or a launch request.
        Activity external=approved(); external.phone=false;
        reopen(external,42,false);
        check(external.launches==0 && !external.prefs.contains("request_ms"));
        external.phone=true;
        reopen(external,-1,true);
        check(external.launches==0 && external.prefs.getLong("manual_display_return",-1)==2);
        check(returnReport(external,2).contains("display guard"));
        check(handoffSummary(external.prefs,2).contains("display change"));
        Activity backup=approved();
        Intent direct=returnIntent(backup,2); direct.tap=true;
        bootStarted(backup,direct,false); noteLauncher(backup,direct); portalVisible(backup);
        check(backup.launches==0 && !backup.prefs.contains("callback"));
        check(returnReport(backup,2).contains("notification tap"));
        // Galaxy 1319: launcher entry before fallback, no installer callbacks.
        Activity launcher=approved();
        check(armRecovery(launcher));
        check("retained".equals(launcher.prefs.getString("process_task","")));
        check(launcher.prefs.getInt("process_task_id",-1)==8);
        launcher.prefs.edit().putString("process_task","first sample").apply();
        check(armRecovery(launcher) && launcher.prefs.getString("process_task","").equals("first sample"));
        Intent main=new Intent();
        bootStarted(launcher,main,false); noteLauncher(launcher,main); bootFocused(launcher);
        check("absent".equals(launcher.prefs.getString("notice_at_boot","")));
        recoverPending(launcher);
        portalVisible(launcher); recoverPending(launcher);
        check(launcher.launches==0 && !armRecovery(launcher));
        check("launcher intent".equals(launcher.prefs.getString("boot_route","")));
        for(String key:new String[]{"process_ms","boot_ms","focus_ms","visible_ms"})
            check(launcher.prefs.contains(key));
        for(String key:new String[]{"request_ms","delivery_ms","recovery_ms","callback","package_ms","success_ms","session"})
            check(!launcher.prefs.contains(key));
        check(returnReport(launcher,2).contains("without a recorded return request"));
        expect(launcher,43,3);
        check(!launcher.prefs.contains("process_task") && !launcher.prefs.contains("process_task_id"));
        // A history launch may replay a stale return intent. Never count it as delivery.
        Activity recent=approved(); reopen(recent,42,false);
        long stamp=recent.prefs.getLong("request_ms",-1);
        String warning="android.os.strictmode.BackgroundActivityLaunchViolation";
        recordLaunchWarning(recent.prefs,1,stamp,20,warning);
        recordLaunchWarning(recent.prefs,2,stamp+1,20,warning);
        recordLaunchWarning(recent.prefs,2,stamp,4001,warning);
        recordLaunchWarning(recent.prefs,2,stamp,20,"UnrelatedViolation");
        check(!recent.prefs.contains("bal_ms"));
        recordLaunchWarning(recent.prefs,2,stamp,36,warning);
        recordLaunchWarning(recent.prefs,2,stamp,40,warning);
        check(recent.prefs.getLong("bal_ms",-1)==36);
        shortcut="active";
        check(!checkReturn(recent,2,false) && !checkReturn(recent,2,true));
        Intent history=returnIntent(recent,2);
        history.flags=Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY;
        bootStarted(recent,history,false); noteLauncher(recent,history);
        shortcut="absent";
        bootStarted(recent,history,true);
        portalVisible(recent);
        check("active".equals(recent.prefs.getString("notice_at_boot","")));
        check(recent.launches==1 && !recent.prefs.contains("delivery_ms"));
        check(returnReport(recent,2).contains("task history"));
        check(taskMatch(recent.prefs).equals("same / same / same"));
        recent.prefs.edit().putInt("task4_id",9).remove("task15_id").apply();
        check(taskMatch(recent.prefs).equals("same / different / unknown"));
        expect(recent,43,3);
        for(String key:new String[]{"bal","bal_ms","task0","task0_id","task4","task4_id",
                "task15","task15_id","notice_at_boot","history_boot","boot_task"}) check(!recent.prefs.contains(key));
        shortcut="absent";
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
        // Galaxy 1350: missing installer callbacks and a usable notification.
        notifyAvailable=true;
        Activity fallback=approved();
        recoverPending(fallback); recoverPending(fallback);
        check(fallback.launches==0 && posted==1 && !armRecovery(fallback));
        check(!fallback.prefs.contains("attempted") && fallback.prefs.contains("tap_recovery"));
        Intent tap=returnIntent(fallback,2); tap.tap=true;
        bootStarted(fallback,tap,false); noteLauncher(fallback,tap); portalVisible(fallback);
        check(returnReport(fallback,2).contains("notification tap"));
        reopen(fallback,42,false); check(fallback.launches==0);
        expect(fallback,43,3); check(!fallback.prefs.contains("tap_recovery"));
        Activity late=approved(); recoverPending(late); reopen(late,42,false); reopen(late,-1,true);
        check(late.launches==1 && late.prefs.contains("request_ms"));
        notifyAvailable=false;
        // Galaxy 1356 process arrived 19.578 s after replacement. No late background launch.
        for(boolean available:new boolean[]{false,true}) {
            notifyAvailable=available;
            Activity slow=approved(); slow.pm.info.lastUpdateTime-=19578;
            check(armRecovery(slow)); recoverPending(slow); recoverPending(slow);
            check(slow.launches==0 && !slow.prefs.contains("request_ms"));
            check(slow.prefs.getBoolean("tap_recovery",false)==available);
            check(handoffSummary(slow.prefs,2).contains(available?"shortcut offered":"Recovery checked"));
            reopen(slow,42,false); reopen(slow,-1,true);
            check(slow.launches==1 && handoffSummary(slow.prefs,2).contains("delivery unconfirmed"));
        }
        Activity expired=approved(); expired.pm.info.lastUpdateTime-=70000;
        check(!armRecovery(expired)); recoverPending(expired);
        check(expired.launches==0 && handoffSummary(expired.prefs,2).contains("outside recovery window"));
        notifyAvailable=false;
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

START_TYPES = r"""
    static class ActivityManager {
        List<ApplicationStartInfo> rows=new ArrayList<>();
        List<ApplicationStartInfo> getHistoricalProcessStartReasons(int limit){return rows;}
    }
    static class ApplicationStartInfo {
        static final int START_REASON_LAUNCHER=6,START_REASON_LAUNCHER_RECENTS=7,START_REASON_BROADCAST=3,
            START_REASON_START_ACTIVITY=11,START_REASON_SERVICE=10,START_REASON_JOB=5,START_REASON_CONTENT_PROVIDER=4,
            START_TIMESTAMP_LAUNCH=0,START_TYPE_COLD=1,START_TYPE_WARM=2,START_TYPE_HOT=3;
        int pid=123,reason=6;
        String name="com.charoitx";
        Map<Integer,Long> times=new HashMap<>();
        int getPid(){return pid;}
        int getReason(){return reason;}
        int getStartType(){return START_TYPE_COLD;}
        String getProcessName(){return name;}
        Map<Integer,Long> getStartupTimestamps(){return times;}
    }
"""
START_SERVICE = r"""
        ActivityManager am=new ActivityManager();
        ActivityManager getSystemService(Class<?> type){return am;}
"""
