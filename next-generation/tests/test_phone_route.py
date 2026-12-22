"""The DeX simulation owns only an explicit private activity and a temporary task."""
import subprocess
import tempfile
import unittest
from pathlib import Path

ROOT=Path(__file__).resolve().parents[1]
SRC=(ROOT/"CharoiteNextPhoneRouteActivity.java").read_text()
PREP=(ROOT/"prepare_next.py").read_text()

class PhoneRoute(unittest.TestCase):
    def test_private_route_only(self):
        decl=PREP.split('ns + "name": "com.charoitegames.core.CharoiteNextPhoneRouteActivity"',1)[1].split('})',1)[0]
        for attr in ('"exported": "false"', '"taskAffinity": ""', '"excludeFromRecents": "true"'):
            self.assertIn(attr,decl)
        self.assertIn('CharoiteNextPhoneRouteActivity.prompt(this)',PREP)
        self.assertIn('"CharoiteNextPhoneRouteActivity.java"',PREP)
        self.assertEqual(SRC.count('startActivity('),1)
        for required in ('new Intent(owner,CharoiteNextPhoneRouteActivity.class)',
                         'setLaunchDisplayId(Display.DEFAULT_DISPLAY)', 'owner.startActivity(test,options.toBundle())',
                         'main.removeCallbacks(timeout)', 'main.removeCallbacks(launch)', 'monitor.stop(now)',
                         'isKeyguardLocked()', 'Display.STATE_ON','screen(this)!=Display.DEFAULT_DISPLAY'):
            self.assertIn(required,SRC)
        for forbidden in ('PackageInstaller','getPackageInstaller','updateWithConsent','finishAffinity',
                          'owner.finish','getSharedPreferences','FLAG_ACTIVITY_CLEAR_TASK','getContentResolver'):
            self.assertNotIn(forbidden,SRC)

    def test_route_evidence(self):
        logic=SRC[SRC.index("    static final class Evidence"):SRC.index("    private static final class Run")]
        main="""
        public static void main(String[] args) {
            for(int mask=0;mask<4096;mask++) {
                Evidence p=new Evidence((mask&1)==0?14:0,(mask&2)==0?21:-1);
                p.destination=(mask&4)==0?0:14;
                p.childTask=(mask&8)==0?22:21;
                p.focused=(mask&16)==0;
                p.tapped=(mask&32)==0;
                p.closed=(mask&64)==0;
                p.changed=(mask&128)!=0;
                boolean pass=p.passed((mask&256)==0?14:0,(mask&512)==0?21:22,
                                      (mask&1024)==0,(mask&2048)==0);
                if(pass!=(mask==0))throw new AssertionError(mask);
            }
        }
        """
        with tempfile.TemporaryDirectory() as tmp:
            f=Path(tmp)/"Harness.java"
            f.write_text("class Harness {"+logic+main+"}")
            subprocess.run(["java",str(f)],check=True,timeout=45)
