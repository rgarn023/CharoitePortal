"""Owner-controlled, SHA-256-verified Charoite Next in-app Android updater."""
from pathlib import Path
import unittest

ROOT=Path(__file__).resolve().parents[1]
I=(ROOT/"CharoiteNextInAppInstaller.java").read_text()
R=(ROOT/"CharoiteNextInstallStatusReceiver.java").read_text()
C=(ROOT/"CharoiteNextUpdateChecker.java").read_text()
P=(ROOT/"prepare_next.py").read_text()
W=(ROOT.parent/".github/workflows/charoite-next.yml").read_text()

class InAppUpdater(unittest.TestCase):
    def test_true_in_app_not_browser_and_android_approval(self):
        for s in (
            'setPositiveButton("Update in app"',
            "CharoiteNextInAppInstaller.updateWithConsent(",
            "result.expectedSize", "result.sha256", "result.versionCode",
            "checkOnLaunch(Activity activity)", "checkNow(Activity activity)"
        ):self.assertIn(s,C)
        for old in ("Open GitHub download","Intent.ACTION_VIEW"):
            self.assertNotIn(old,C)
        for s in (
            "params.setRequireUserAction(",
            "USER_ACTION_REQUIRED", "getPackageInstaller()",
            "session.commit(callback.getIntentSender())",
            "FLAG_MUTABLE", "canRequestPackageInstalls()",
            "Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES",
            "Cancel download"
        ):self.assertIn(s,I)
        for s in (
            "STATUS_PENDING_USER_ACTION",
            "showInstallerConfirmation(context,confirmation,session)",
            "Intent.EXTRA_INTENT", 'String ACTION="com.charoitx.action.NEXT_APK_INSTALL_STATUS"'
        ):self.assertIn(s,R)
        self.assertIn('if(state(context).getInt("session",-1)!=session) return;',R)
        self.assertIn('phoneDisplay(owner,"approval")',I)
        self.assertIn('readyForApproval(same,alive,focused,changed,phone)',I)
        self.assertNotIn('context.startActivity(confirmation)',I)
        self.assertNotIn('showFallbackApproval',I)
        self.assertNotIn("USER_ACTION_NOT_REQUIRED",I)
        self.assertNotIn("UPDATE_PACKAGES_WITHOUT_USER_ACTION",I)

    def test_only_expected_next_release_and_no_data_access(self):
        for s in (
            'private static final String PACKAGE = "com.charoitx"',
            'github\\\\.com/rgarn023/CharoitePortal/releases/download/',
            "release-assets.githubusercontent.com",
            'host.equals("objects.githubusercontent.com")',
            "redirect<6", "setInstanceFollowRedirects(false)",
            "expectedDigest.matches(", "expectedBytes > MAX_APK",
            "count>expectedBytes", 'MessageDigest.getInstance("SHA-256")',
            "expectedDigest.equals(sha.toString())", "session.abandon()",
            "params.setAppPackageName(PACKAGE)", "newVersionCode<=installed",
            "cancel.get()", "BUSY.compareAndSet(false,true)"
        ):self.assertIn(s,I)
        for bad in ("getNoBackupFilesDir(", "getFilesDir(", "getCacheDir(",
                    "FileInputStream(", "FileOutputStream(", "ProcessBuilder(",
                    "getSharedPreferences(", "clearApplicationUserData(",
                    ".delete(", ".mkdir(", "Runtime.getRuntime()",
                    "Wine29V28FocusedInfProbe.run(", "startActivity(new Intent(Intent.ACTION_VIEW"):
            self.assertNotIn(bad,I)
        self.assertIn("CharoiteNextInstallStatusReceiver.class",I)
        self.assertIn('"com.charoitx".equals(context.getPackageName())',R)
        self.assertNotIn("ProcessBuilder(",R)

    def test_only_experimental_manifest_ci_and_release(self):
        for s in (
            "android.permission.REQUEST_INSTALL_PACKAGES",
            'com.charoitegames.core.CharoiteNextInstallStatusReceiver',
            'ns + "exported": "false"',
            '"CharoiteNextInAppInstaller.java"',
            '"CharoiteNextInstallStatusReceiver.java"',
            "versionCode 157","11.2-next.0.126",
            "No browser or manual APK"
        ):self.assertIn(s,P)
        for s in (
            "CharoiteNextInAppInstaller.java legal-bundle/",
            "CharoiteNextInstallStatusReceiver.java legal-bundle/",
            "NEXT_IN_APP_ANDROID_PACKAGE_INSTALLER_GATES=PASS",
            "charoite-next-vc157",
            "versionCode='157' versionName='11.2-next.0.126'",
            "--latest=false"
        ):self.assertIn(s,W)
        self.assertNotIn("gh release delete",W)
        self.assertNotIn("gh release upload --clobber",W)

    def test_update_return_is_private_and_once_per_build(self):
        self.assertIn('android.intent.action.MY_PACKAGE_REPLACED', P)
        self.assertIn('CharoiteNextInstallStatusReceiver.portalVisible(this)', P)
        self.assertLess(I.index('expectedDigest.equals(sha.toString())'), I.index('Receiver.expect('))
        self.assertLess(I.index('Receiver.expect('), I.index('session.commit('))
        self.assertIn('!committed && pendingSession>=0', I)
        for token in ('ACTION_MY_PACKAGE_REPLACED', 'pending!=session', 'getInstallingPackageName()',
                      'getLong("expected",-1)!=installed', 'getLong("opened",-1)==installed',
                      'getLong("attempted",-1)==installed', 'session<0', 'lastUpdateTime>120000',
                      'RETURN_AFTER_UPDATE', 'Intent.FLAG_ACTIVITY_SINGLE_TOP', 'CharoiteNextBootActivity.class',
                      'PendingIntent.FLAG_IMMUTABLE', 'cancel(NOTICE)'):
            self.assertIn(token, R)
        self.assertLess(R.index('putLong("attempted",installed)'), R.index('context.startActivity(launch)'))
        self.assertIn('if(status==PackageInstaller.STATUS_SUCCESS) {\n            reopen(context,session,false);', R)
        self.assertIn('if(confirmation==null) { failed(context,session); return; }',R)
        self.assertNotIn('reopen(', R.rsplit('failed(context,session);',1)[1])
        self.assertNotIn('FLAG_ACTIVITY_CLEAR_TASK', R)
        self.assertNotIn('FLAG_ACTIVITY_CLEAR_TOP', R)
        boot=(ROOT/"CharoiteNextBootActivity.java").read_text()
        existing=boot.split('void onNewIntent(Intent intent)',1)[1].split('@Override',1)[0]
        self.assertIn('noteLauncher(this,intent,true)',existing)
        self.assertNotIn('startActivity(',existing)
        self.assertNotIn('playCrystalChime(',existing)
        self.assertNotIn('startActivity(',R.split('static boolean checkReturn(',1)[1].split('// Bound diagnostics',1)[0])

    def test_update_fallback_and_exit_history(self):
        self.assertIn('if(!state(context).edit()',R)
        self.assertLess(R.index('prepareReturn(context,session);'),R.index('showInstallerConfirmation(context,confirmation,session)'))
        self.assertIn('prefs.getInt("session",-1)!=session',R)
        self.assertIn('if(prefs.getLong("expected",-1)>installed) return;',R)
        self.assertIn('!name.equals(exit.getProcessName())',R)
        self.assertIn('delta < -120000 || delta > 300000',R)
        self.assertIn('getHistoricalProcessExitReasons(name,0,32)',R)
        for code in ('REASON_PACKAGE_UPDATED','REASON_CRASH_NATIVE','REASON_CRASH','REASON_ANR'):
            self.assertIn(code,R)
        self.assertIn('CharoiteNextInstallStatusReceiver.showReport(this)',P)
        self.assertIn('ACTION_APP_NOTIFICATION_SETTINGS',C)
        self.assertIn('if(!ownerAlive(activity))return;',I)
        self.assertNotIn('FLAG_ACTIVITY_RESET_TASK_IF_NEEDED',R)
        self.assertNotIn('getTraceInputStream',R)

if __name__=="__main__":unittest.main()
