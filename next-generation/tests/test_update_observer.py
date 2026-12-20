"""Exercise production task sampling and the temporary VM monitor with Android stand-ins."""
import subprocess
import tempfile
import unittest
from pathlib import Path
from test_v70_update_order import SOURCE, STUBS

class UpdateObserver(unittest.TestCase):
    def test_cleanup_and_tasks(self):
        base=STUBS[:STUBS.index("    static class Activity extends Context")]
        base=base.replace("        int launches;", """
        int launches;
        ActivityManager manager=new ActivityManager();
        ActivityManager getSystemService(Class<?> c){return manager;}
        Object getMainLooper(){return null;}
        """).replace("void startActivity(Intent i){launches++;}","")
        methods=SOURCE[SOURCE.index("    private static void sampleTasks("):SOURCE.index("    // Bound diagnostics")]
        with tempfile.TemporaryDirectory() as tmp:
            src=Path(tmp)/'Harness.java'
            src.write_text(base+SIM+methods+TEST)
            subprocess.run(['java',str(src)],check=True,timeout=60)

SIM=r'''
    static SharedPreferences state(Context c){return c.prefs;}
    static class Build { static class VERSION { static int SDK_INT=37; } }
    static class ActivityManager {
        List<AppTask> tasks=new ArrayList<>();
        List<AppTask> getAppTasks(){return tasks;}
        static class RecentTaskInfo { int taskId=8; boolean isRunning; }
        static class AppTask {
            RecentTaskInfo info=new RecentTaskInfo();
            RecentTaskInfo getTaskInfo(){return info;}
        }
    }
    static Runnable cleanup;
    static boolean available=true;
    static class android { static class os {
        static class SystemClock { static long elapsedRealtime(){return 10L;} }
        static class Handler {
            Handler(Object o){}
            boolean post(Runnable r){r.run();return true;}
            boolean postDelayed(Runnable r,long ms){check(ms==4000);cleanup=r;return true;}
        }
        static class StrictMode {
            static VmPolicy current=new VmPolicy();
            static VmPolicy getVmPolicy(){return current;}
            static void setVmPolicy(VmPolicy p){current=p;}
            static class VmPolicy {
                static class Builder {
                    Builder(VmPolicy p){check(p==current);}
                    public Builder detectBlockedBackgroundActivityLaunch(){
                        if(!available)throw new UnsupportedOperationException();
                        return this;
                    }
                    Builder penaltyListener(java.util.concurrent.Executor e,java.util.function.Consumer<Object> c){return this;}
                    VmPolicy build(){return new VmPolicy();}
                }
            }
        }
    }}
    static void check(boolean ok){if(!ok)throw new AssertionError();}
'''
TEST=r'''
    public static void main(String[] args){
        Context c=new Context();
        SharedPreferences p=c.prefs;
        p.edit().putLong("target",2).putLong("attempted",2).putLong("request_ms",410).apply();
        var prior=android.os.StrictMode.current;
        watchLaunchPolicy(c,2);
        check(android.os.StrictMode.current!=prior);
        cleanup.run();
        check(android.os.StrictMode.current==prior && p.getString("bal","").equals("no warning observed"));
        watchLaunchPolicy(c,2);
        var newer=new android.os.StrictMode.VmPolicy();
        android.os.StrictMode.current=newer;
        cleanup.run();
        check(android.os.StrictMode.current==newer && p.getString("bal","").equals("monitor interrupted"));
        watchLaunchPolicy(c,2);
        recordLaunchWarning(p,2,410,20,"android.os.strictmode.BackgroundActivityLaunchViolation");
        cleanup.run();
        check(android.os.StrictMode.current==newer && p.getString("bal","").equals("background launch warning"));
        available=false;
        watchLaunchPolicy(c,2);
        check(android.os.StrictMode.current==newer && p.getString("bal","").equals("monitor unavailable"));
        Build.VERSION.SDK_INT=35;
        watchLaunchPolicy(c,2);
        check(p.getString("bal","").equals("unsupported"));
        var e=p.edit();
        sampleTasks(c,e,"empty");
        var task=new ActivityManager.AppTask();
        c.manager.tasks.add(task);
        sampleTasks(c,e,"one");
        task.info.isRunning=true;
        sampleTasks(c,e,"live");
        c.manager.tasks.add(new ActivityManager.AppTask());
        sampleTasks(c,e,"multiple");
        e.apply();
        check(p.getString("empty","").equals("none") && p.getString("one","").equals("retained"));
        check(p.getString("live","").equals("running") && p.getInt("live_id",-1)==8);
        check(!p.contains("multiple_id") && p.getString("multiple","").equals("2 tasks (1 running)"));
    }
}
'''
