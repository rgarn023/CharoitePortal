"""Run the real timing and callback code against the existing Android lifecycle fakes."""
from pathlib import Path
import runpy
import subprocess
import tempfile
import unittest

HERE=Path(__file__).resolve().parent
HARNESS=runpy.run_path(str(HERE/'test_v70_update_order.py'))
SRC=HARNESS['SOURCE']

def part(start,end):
    a=SRC.index(start)
    return SRC[a:SRC.index(end,a)]

class Timeline(unittest.TestCase):
    def test_install_and_replacement(self):
        logic=(part("    static void expect(", "    static void failed(")
            + part("    private static final String RETURN_BUILD", "    private static void cancelNotice")
            + part("    public static void portalVisible", "    private static Intent returnIntent")
            + part("    static boolean armRecovery(", "    private static void watchReturn(")
            + part("    private static String interval(", "    public static void showReport("))
        checks=r"""
    static void check(boolean ok){if(!ok)throw new AssertionError();}
    public static void main(String[] args) {
        for(int route=0;route<3;route++) {
            Activity a=new Activity();
            expect(a,42,2);
            SharedPreferences p=a.prefs;
            long update=a.pm.info.lastUpdateTime;
            p.edit().putLong("started",update-8000).apply();
            if(route==0)reopen(a,-1,true);
            if(route==1)reopen(a,42,false);
            portalVisible(a);
            check(!p.contains("started") && !p.contains("session"));
            check(p.getLong("verified_at",0)==update-8000);
            String old=installTimeline(p,2,update);
            check(old.contains("8000 ms") && old.contains("no markers recorded"));
            check(installTimeline(p,3,update).isEmpty());
            p.edit().putLong("approval_pending_at",update-7900)
              .putLong("approval_launch_at",update-7399).putLong("approval_loss_at",update-7377)
              .putLong("request_ms",543).putLong("delivery_ms",600).putLong("received",2)
              .putLong("focus_ms",802).putLong("visible_ms",7687).apply();
            String report=installTimeline(p,2,update);
            for(String t:new String[]{"100 ms","501 ms","22 ms","7399 ms","7377 ms","57 ms","6885 ms"})
                check(report.contains(t));
            check(report.contains("all markers recorded"));
            p.edit().remove("approval_loss_at").apply();
            String partial=installTimeline(p,2,update);
            check(partial.contains("partial") && partial.contains("7399 ms")
                  && partial.contains("focus loss · not recorded"));
            p.edit().putLong("approval_launch_at",update-7950).apply();
            check(installTimeline(p,2,update).contains("inconsistent timestamps"));
            p.edit().putLong("approval_launch_at",update-7399).putLong("approval_loss_at",update+10).apply();
            check(installTimeline(p,2,update).contains("inconsistent timestamps"));
            p.edit().putLong("approval_loss_at",update-7377).apply();
            p.edit().putBoolean("notice_tap",true).apply();
            check(!installTimeline(p,2,update).contains("Automatic return"));
            expect(a,43,3);
            long start=p.getLong("started",-1);
            check(matchesAttempt(p,43,start) && !matchesAttempt(p,42,start) && !matchesAttempt(p,43,start-1));
            for(String k:new String[]{"verified_at","approval_pending_at","approval_launch_at","approval_loss_at"})
                check(!p.contains(k));
        }
        // Build 1368: user saw unattended boot, no matching intent delivery.
        Activity phone=new Activity();
        SharedPreferences prefs=phone.prefs;
        prefs.edit().putLong("target",1368).putLong("opened",1368).putLong("attempted",1368)
             .putLong("request_ms",485).putLong("boot_ms",802).putLong("focus_ms",938)
             .putLong("visible_ms",7894).putLong("bal_ms",14).apply();
        String baseline=returnReport(phone,1368);
        check(baseline.contains("without confirmed return delivery"));
        for(int choice=-1;choice<=5;choice++) {
            String answer=observedStartup(choice);
            check(answer.contains("Boot started on its own")== (choice==0));
            check(answer.contains("not provided")== (choice<0 || choice>4));
            check(!prefs.contains("received") && !prefs.contains("delivery_ms"));
            check(returnReport(phone,1368).equals(baseline));
        }
        check(installTimeline(prefs,1368,10000).contains("6956 ms"));
        check(interval(1,1800002).contains("outside"));
        check(interval(100,99).contains("outside"));
        check(interval(0,99).contains("not recorded"));
    }
}
"""
        with tempfile.TemporaryDirectory() as d:
            path=Path(d)/'Harness.java'
            path.write_text(HARNESS['STUBS']+logic+checks)
            subprocess.run(['java','-XX:-UsePerfData',str(path)],check=True,timeout=45)

    def test_observe_only_after_guarded_launch(self):
        code=(HERE.parent/'CharoiteNextInAppInstaller.java').read_text().split('static void showInstallerConfirmation',1)[1]
        self.assertLess(code.index('if(!ready)'),code.index('owner.startActivity(confirmation)'))
        self.assertLess(code.index('owner.startActivity(confirmation)'),code.index('observeConfirmation(owner'))
        observer=part('    static void observeConfirmation','    public static String notificationState')
        for s in ['matchesAttempt(p,session,started)','removeOnWindowFocusChangeListener','postDelayed(loss,30000)']:
            self.assertIn(s,observer)
        for s in ['startActivity(', 'getPackageInstaller(', 'getTraceInputStream','reopen(']:
            self.assertNotIn(s,observer)
