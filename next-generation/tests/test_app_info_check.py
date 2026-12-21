"""Test the actual Portal return decision without opening Settings."""
from pathlib import Path
import subprocess
import tempfile
import unittest

ROOT=Path(__file__).resolve().parents[1]
SOURCE=(ROOT/'CharoiteNextAppInfoCheck.java').read_text()

class AppInfoCheck(unittest.TestCase):
    def test_only_own_app_details_and_cleanup(self):
        prep=(ROOT/'prepare_next.py').read_text()
        self.assertIn('CharoiteNextAppInfoCheck.prompt(this)',prep)
        self.assertIn('"CharoiteNextAppInfoCheck.java"',prep)
        self.assertEqual(SOURCE.count('startActivity('),1)
        for required in ['PACKAGE="com.charoitx"', 'PACKAGE.equals(owner.getPackageName())',
                         'new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS',
                         'Uri.fromParts("package",PACKAGE,null)', 'unregisterActivityLifecycleCallbacks(this)',
                         'removeOnWindowFocusChangeListener(listener)', 'MAIN.removeCallbacks(launch)',
                         'MAIN.removeCallbacks(timeout)','MAIN.removeCallbacks(settled)',
                         'displays.stop(now())','MAIN.postDelayed(timeout,60000)']:
            self.assertIn(required,SOURCE)
        for forbidden in ['PackageInstaller','updateWithConsent','getSharedPreferences','NEW_TASK',
                          'setLaunchDisplayId','startActivityForResult','getContentResolver',
                          'Settings.System','REQUEST_INSTALL_PACKAGES','finishAffinity','Runtime.getRuntime']:
            self.assertNotIn(forbidden,SOURCE)

    def test_return_evidence(self):
        code=SOURCE[SOURCE.index("    static final class Evidence"):SOURCE.index("    private static final class Run")]
        src='class Probe {'+code+"""
            static void check(boolean ok){if(!ok)throw new AssertionError();}
            public static void main(String[] args) {
                for(int mask=0;mask<128;mask++){
                    Evidence e=new Evidence(17342,12);
                    if((mask&1)==0)e.pause();
                    if((mask&2)==0)e.focus(false);
                    e.sample((mask&4)==0?17342:42,(mask&8)==0?12:0);
                    e.sample(17342,12);
                    if((mask&16)==0)e.resume();
                    if((mask&32)==0)e.focus(true);
                    boolean complete=e.complete((mask&64)==0);
                    check(complete==(mask==0));
                    for(int answer=-1;answer<4;answer++)
                        check(Evidence.verdict(complete,answer).startsWith("PASS")==
                              (mask==0 && (answer==0 || answer==1)));
                }
                Evidence e=new Evidence(42,0);
                e.resume();e.focus(true);e.focus(false);e.pause();
                check(!e.complete(true));
                e.focus(true);check(!e.back());
                e.resume();check(e.complete(true));
                e.pause();check(!e.back());
                e.resume();e.focus(false);check(!e.complete(true));
                Evidence split=new Evidence(42,0);
                split.focus(false);split.focus(true);
                check(split.back() && !split.complete(true));
                Evidence missing=new Evidence(1,-1);
                check(!missing.same);
            }
        }
        """
        with tempfile.TemporaryDirectory() as tmp:
            p=Path(tmp)/'Probe.java'
            p.write_text(src)
            subprocess.run(['java','-XX:-UsePerfData',str(p)],check=True,timeout=45)
