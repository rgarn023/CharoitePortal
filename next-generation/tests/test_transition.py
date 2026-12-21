"""Same-task activity test is explicit, private, and independent of APK replacement."""
import subprocess
import tempfile
import unittest
from pathlib import Path

ROOT=Path(__file__).resolve().parents[1]
SOURCE=(ROOT/"CharoiteNextTransitionActivity.java").read_text()
PREP=(ROOT/"prepare_next.py").read_text()

class ActivitySwitch(unittest.TestCase):
    def test_private_activity(self):
        declaration=PREP.split('ns + "name": "com.charoitegames.core.CharoiteNextTransitionActivity"',1)[1].split('})',1)[0]
        self.assertIn('ns + "exported": "false"',declaration)
        self.assertNotIn('process',declaration)
        self.assertIn('CharoiteNextTransitionActivity.prompt(this)',PREP)
        self.assertEqual(SOURCE.count('startActivity('),1)
        self.assertIn('owner.startActivity(new Intent(owner,CharoiteNextTransitionActivity.class)',SOURCE)
        for forbidden in ['NEW_TASK','PackageInstaller','updateWithConsent','getPackageInstaller','getSharedPreferences','finishAffinity','finishAndRemoveTask','setLaunchDisplayId','http:','https:']:
            self.assertNotIn(forbidden,SOURCE)
        for cleanup in ['unregisterActivityLifecycleCallbacks(this)','removeOnWindowFocusChangeListener(focus)',
                        'displays.stop(now())','main.removeCallbacks(launch)','main.removeCallbacks(timeout)',
                        'main.removeCallbacks(closeScreen)']:
            self.assertIn(cleanup,SOURCE)

    def test_actual_transition_evidence(self):
        code=SOURCE[SOURCE.index("    static final class Path"):SOURCE.index("    private static final class Run")]
        src='class Harness {'+code+"""
          public static void main(String[] args) {
            for(int mask=0;mask<256;mask++) {
              Path p=new Path(7,10);
              if((mask&1)==0)p.pause(true);
              if((mask&2)==0)p.resume(false);
              p.childFocus=(mask&4)==0;
              if((mask&8)==0)p.pause(false);
              if((mask&16)==0)p.resume(true);
              p.sample((mask&32)==0?7:9,(mask&64)==0?10:0);
              p.sample(7,10);
              if(p.passed((mask&128)==0)!=(mask==0))throw new AssertionError(mask);
            }
            Path early=new Path(7,0);
            early.resume(false);early.pause(true);early.childFocus=true;early.pause(false);early.resume(true);
            if(early.passed(true))throw new AssertionError("out of order");
            Path invalid=new Path(1,-1);
            invalid.sample(1,-1);
            if(invalid.sameDisplay)throw new AssertionError("missing display");
          }
        }
        """
        with tempfile.TemporaryDirectory() as tmp:
            path=Path(tmp)/'Harness.java'
            path.write_text(src)
            subprocess.run(['java','-XX:-UsePerfData',str(path)],check=True,timeout=45)
