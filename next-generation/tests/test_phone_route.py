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
        self.assertEqual(SRC.count('startActivity('),2)
        self.assertIn('startActivity(info,ActivityOptions.makeBasic().setLaunchDisplayId(Display.DEFAULT_DISPLAY)',SRC)
        self.assertIn('android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS',SRC)
        self.assertIn('android.net.Uri.fromParts("package","com.charoitx",null)',SRC)
        self.assertIn('mode!=Mode.SETTINGS || trip.phone()',SRC)
        for required in ('new Intent(owner,CharoiteNextPhoneRouteActivity.class)',
                         'setLaunchDisplayId(Display.DEFAULT_DISPLAY)', 'owner.startActivity(test,options.toBundle())',
                         'main.removeCallbacks(timeout)', 'main.removeCallbacks(launch)', 'monitor.stop(now)',
                         'isKeyguardLocked()', 'Display.STATE_ON','screen(this)!=Display.DEFAULT_DISPLAY'):
            self.assertIn(required,SRC)
        for forbidden in ('PackageInstaller','getPackageInstaller','updateWithConsent','finishAffinity',
                          'owner.finish','getSharedPreferences','FLAG_ACTIVITY_CLEAR_TASK','getContentResolver'):
            self.assertNotIn(forbidden,SRC)

    def test_recovery_controls(self):
        for required in ('main.removeCallbacks(expire)', 'postDelayed(r.expire,8000)',
                         'SystemClock.elapsedRealtime()-phoneFocus>=8000', 'child.hasWindowFocus()',
                         'r.mode==Mode.INTERRUPT && !isFinishing() && !isChangingConfigurations()',
                         'protected void onStop()', 'r.complete(Mode.INTERRUPT', 'postDelayed(ask,3000)',
                         'if(live(child)) child.finish()', 'proof.recovered(end,task,window.click,available)'):
            self.assertIn(required,SRC)
        self.assertNotIn('moveTaskToBack(',SRC)
        self.assertNotIn('ACTION_HOME',SRC)

    def test_focus_observation(self):
        self.assertIn('CharoiteNextPhoneRouteActivity.portalInput(this)',PREP)
        self.assertIn('CharoiteNextPhoneRouteActivity.portalFocus(this,hasFocus)',PREP)
        for required in ('a==r.owner && r.eventAt>=0','postDelayed(ask,10000)',
                         'response.setFocusable(false)','main.removeCallbacks(ask)',
                         'main.removeCallbacks(done)','removeView(response)'):
            self.assertIn(required,SRC)
        self.assertLess(SRC.index('window.finishWait('),SRC.index('decor.addView(response'))
        for forbidden in ('requestFocus(', 'moveTaskToFront(', 'getRawX(', 'getKeyCode('):
            self.assertNotIn(forbidden,SRC)

    def test_route_evidence(self):
        logic=SRC[SRC.index("    static final class Evidence"):SRC.index("    public static void portalInput")]
        main="""
        public static void main(String[] args) {
            for(int mask=0;mask<1024;mask++) {
                Evidence p=new Evidence((mask&1)==0?14:0,(mask&2)==0?21:-1);
                p.destination=(mask&4)==0?0:14;
                p.childTask=(mask&8)==0?22:21;
                p.focused=(mask&16)==0;
                p.observed=(mask&32)==0?Mode.CONFIRM:null;
                p.closed=(mask&64)==0;
                p.changed=(mask&128)!=0;
                boolean pass=p.routed((mask&256)==0?14:0,(mask&512)==0?21:22);
                if(pass!=(mask==0))throw new AssertionError(mask);
            }
            for(Mode planned:Mode.values()) for(Mode actual:Mode.values()) {
                for(int m=0;m<64;m++){
                    Evidence p=new Evidence(40,21);
                    p.destination=0;p.childTask=22;
                    p.focused=(m&1)==0;
                    p.changed=(m&2)!=0;
                    p.closed=(m&4)!=0;
                    if((m&8)!=0)p.childTask=21;
                    boolean accepted=p.completed(planned,actual,(m&16)==0,(m&32)==0);
                    if(accepted!=(m==0 && planned==actual))throw new AssertionError(m);
                    if(!accepted && p.observed!=null)throw new AssertionError();
                    if(!accepted)continue;
                    if(p.completed(planned,actual,true,true))throw new AssertionError("duplicate");
                    if(p.routed(40,21))throw new AssertionError("phone still open");
                    p.closed=true;
                    if(!p.routed(40,21) || p.recovered(40,21,-1,true)
                        || p.recovered(40,21,3210,false) || p.recovered(40,23,3210,true)
                        || p.recovered(0,21,3210,true) || !p.recovered(40,21,3210,true))
                        throw new AssertionError(planned);
                }
            }
            SettingsTrip trip=new SettingsTrip();
            trip.location=0;
            trip.pause(1);trip.resume(2);
            if(trip.phone())throw new AssertionError("before launch");
            trip.requested=10;trip.resume(11);
            if(trip.phone())throw new AssertionError("before pause");
            trip.pause(12);trip.resume(25);
            if(!trip.phone())throw new AssertionError("phone");
            trip.location=1;
            if(trip.phone())throw new AssertionError("monitor");
            trip.location=2;
            if(trip.phone())throw new AssertionError("unknown");
            Focus retained=new Focus();
            retained.begin(true);
            retained.finishWait(10000,true);
            retained.sample(10500,false);
            if(!retained.passive().startsWith("focus retained"))throw new AssertionError();
            Focus delayed=new Focus();
            delayed.begin(false);
            delayed.sample(4200,true);
            delayed.finishWait(10000,true);
            delayed.interaction(11500);
            if(delayed.gain!=4200 || !delayed.passive().startsWith("focus observed"))throw new AssertionError();
            Focus manual=new Focus();
            manual.begin(false);
            manual.finishWait(10000,false);
            manual.sample(11000,true);
            manual.interaction(11001);
            if(manual.gain!=11000 || !manual.passive().startsWith("unfocused"))throw new AssertionError();
            Focus early=new Focus();
            early.begin(false);
            early.sample(799,true);
            early.interaction(800);
            early.finishWait(10000,true);
            if(!early.passive().contains("uncertain"))throw new AssertionError();
            Focus brief=new Focus();
            brief.begin(false);
            brief.sample(200,true);
            brief.finishWait(10000,false);
            if(!brief.passive().contains("briefly"))throw new AssertionError();
        }
        """
        with tempfile.TemporaryDirectory() as tmp:
            f=Path(tmp)/"Harness.java"
            f.write_text("class Harness {"+logic+main+"}")
            subprocess.run(["java",str(f)],check=True,timeout=45)

class UpdateGuard(unittest.TestCase):
    def test_read_only_samples(self):
        self.assertIn('CharoiteNextInAppInstaller.inspect(host,null,details)',SRC)
        for phase in ('monitor before Settings','phone before Settings','phone after Settings',
                      'monitor after Settings','monitor at finish'):
            self.assertIn(phase,SRC)
        self.assertNotIn('createSession(',SRC)
        self.assertNotIn('updateWithConsent(',SRC)
