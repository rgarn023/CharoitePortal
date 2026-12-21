package com.charoitegames.core;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.PendingIntent;
import android.content.Intent;
import android.content.pm.PackageInstaller;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.ref.WeakReference;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Owner-triggered, token-free IN-APP APK download and Android PackageInstaller.
 * No browser/file manager or app storage write. PackageInstaller alone stages
 * the verified signed Next update; Android user confirmation is REQUIRED.
 * Never executes Wine or reads/manipulates game data, rootfs or Wine prefixes.
 */
public final class CharoiteNextInAppInstaller {
    private static final String PACKAGE = "com.charoitx";
    private static final long MIN_APK = 1024L * 1024L;
    private static final long MAX_APK = 1024L * 1024L * 1024L;
    private static final AtomicBoolean BUSY = new AtomicBoolean(false);
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static volatile WeakReference<Activity> currentOwner =
            new WeakReference<>(null);

    private CharoiteNextInAppInstaller() {}

    // A display can be present even when this activity is on the handset.
    // Never infer that installation is safe just from the Portal layout.
    static boolean allowPhoneInstall(boolean desk, int host, int displays, boolean primary) {
        return !desk && host==0 && displays==1 && primary;
    }

    static boolean phoneDisplay(android.content.Context c,String stage) {
        boolean allowed=false;
        String details="display information unavailable";
        try {
            android.content.res.Configuration cfg=c.getResources().getConfiguration();
            boolean desk=(cfg.uiMode & android.content.res.Configuration.UI_MODE_TYPE_MASK)
                    ==android.content.res.Configuration.UI_MODE_TYPE_DESK;
            if("samsung".equalsIgnoreCase(Build.MANUFACTURER)) {
                try {
                    Class<?> type=cfg.getClass();
                    desk |= type.getField("semDesktopModeEnabled").getInt(cfg)
                            ==type.getField("SEM_DESKTOP_MODE_ENABLED").getInt(null);
                } catch(ReflectiveOperationException | SecurityException unavailable) {
                    // Display enumeration and the actual host remain independent checks.
                }
            }
            int host=0;
            if(c instanceof Activity) {
                Activity owner=(Activity)c;
                android.view.Display display=Build.VERSION.SDK_INT>=30 ? owner.getDisplay()
                        : owner.getWindowManager().getDefaultDisplay();
                host=display==null ? -1 : display.getDisplayId();
            }
            android.view.Display[] screens=c.getSystemService(android.hardware.display.DisplayManager.class).getDisplays();
            boolean primary=false;
            for(android.view.Display screen:screens)
                if(screen.getDisplayId()==android.view.Display.DEFAULT_DISPLAY && screen.isValid()) primary=true;
            allowed=allowPhoneInstall(desk,host,screens.length,primary);
            details="desk/DeX="+desk+", host="+(c instanceof Activity?String.valueOf(host):"background")
                    +", visible displays="+screens.length+", primary="+primary;
        } catch(RuntimeException unavailable) { allowed=false; }
        c.getSharedPreferences("next_display_guard",0).edit().putString(stage,
                (allowed?"phone only":"held")+" ("+details+")").apply();
        return allowed;
    }

    static String displayReport(android.content.Context c) {
        android.content.SharedPreferences p=c.getSharedPreferences("next_display_guard",0);
        StringBuilder out=new StringBuilder();
        for(String key:new String[]{"download","commit","approval","return"})
            if(p.contains(key)) out.append("\nDisplay at ").append(key).append(" · ").append(p.getString(key,""));
        return out.toString();
    }

    // Recover only a verified, uncommitted session created by this updater.
    // Re-read all bytes against the current release before Android approval.
    private static int retainedSession(PackageInstaller installer,android.content.SharedPreferences prefs,
                                       long version,long size,String digest,AtomicBoolean cancel) {
        int id=prefs.getInt("id",-1);
        if(id<0) return -1;
        boolean reusable=false;
        try(PackageInstaller.Session saved=installer.openSession(id)) {
            if(prefs.getLong("version",0)!=version || !digest.equals(prefs.getString("digest",""))) return -1;
            MessageDigest sha=MessageDigest.getInstance("SHA-256");
            try(InputStream in=saved.openRead("base.apk")) {
                long count=0;
                byte[] buf=new byte[131072];
                for(int n;(n=in.read(buf))!=-1;) {
                    count+=n;
                    if(cancel.get() || count>size) return -1;
                    sha.update(buf,0,n);
                }
                if(count!=size) return -1;
            }
            StringBuilder hex=new StringBuilder("sha256:");
            for(byte v:sha.digest()) hex.append(String.format(Locale.US,"%02x",v&255));
            reusable=digest.equals(hex.toString());
            return reusable?id:-1;
        } catch(Exception stale) { return -1; }
        finally {
            if(!reusable) {
                prefs.edit().clear().commit();
                try {installer.abandonSession(id);} catch(RuntimeException expired) {}
            }
        }
    }

    public static void updateWithConsent(Activity activity, String downloadUrl,
            long expectedBytes, String expectedDigest, long newVersionCode) {
        if (!PACKAGE.equals(activity.getPackageName()) || activity.isFinishing()
                || activity.isDestroyed()) return;
        if (!downloadUrl.matches("https://github\\.com/rgarn023/CharoitePortal/releases/download/charoite-next-vc[1-9][0-9]{0,8}/Charoite-Next-Android\\.apk")
                || !expectedDigest.matches("sha256:[a-f0-9]{64}")
                || expectedBytes < MIN_APK || expectedBytes > MAX_APK
                || newVersionCode < 1) {
            error(activity,"Update metadata failed the trusted GitHub release check.");
            return;
        }
        long installed;
        try {
            installed=activity.getPackageManager()
                    .getPackageInfo(PACKAGE,0).getLongVersionCode();
        } catch(Exception ex) {
            error(activity,"Cannot verify the installed Charoite Next version.");
            return;
        }
        if(newVersionCode<=installed) {
            error(activity,"The selected release is not newer than installed Next.");
            return;
        }
        if(!activity.getPackageManager().canRequestPackageInstalls()){
            new AlertDialog.Builder(activity)
                .setTitle("Allow Charoite Next to install its own updates")
                .setMessage("Android requires permission to install an APK from this app. "
                    +"Enable 'Allow from this source', return to Charoite Next, then "
                    +"tap Check for updates → Update in app again. This does NOT "
                    +"uninstall, reset or touch any Wine prefix.")
                .setNegativeButton("Not now",null)
                .setPositiveButton("Open Android settings",(d,w)-> {
                    try {
                        Intent settings=new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                Uri.parse("package:"+PACKAGE));
                        activity.startActivity(settings);
                    }catch(Exception ignored) {
                        error(activity,"Unable to open Android installation settings.");
                    }
                }).show();
            return;
        }
        if(!BUSY.compareAndSet(false,true)){
            error(activity,"An in-app Charoite Next update is already in progress.");
            return;
        }
        currentOwner=new WeakReference<>(activity);
        activity.getSharedPreferences("next_display_guard",0).edit().clear().apply();
        boolean phoneAtStart=phoneDisplay(activity,"download");
        final AtomicBoolean cancel=new AtomicBoolean(false);
        final LinearLayout panel=new LinearLayout(activity);
        panel.setOrientation(LinearLayout.VERTICAL);
        int pad=Math.round(20*activity.getResources().getDisplayMetrics().density);
        panel.setPadding(pad,pad,pad,pad);
        final TextView state=new TextView(activity);
        state.setText("Preparing verified GitHub APK download…");
        final ProgressBar bar=new ProgressBar(activity,null,
                android.R.attr.progressBarStyleHorizontal);
        bar.setMax(100);
        bar.setProgress(0);
        panel.addView(state);
        panel.addView(bar);
        final AlertDialog progress=new AlertDialog.Builder(activity)
            .setTitle("Updating Charoite Next in app")
            .setMessage("Only the official Next release will be staged. "
                +"GitHub SHA-256 and APK size must match. Android will ask "
                +"for confirmation to install over the existing app. "
                +(phoneAtStart?"Stay disconnected from external displays until the update finishes."
                :"Download only. Exit DeX and disconnect external displays before installing."))
            .setView(panel)
            .setNegativeButton("Cancel download",(d,w)->cancel.set(true))
            .create();
        progress.setCancelable(false);
        progress.show();
        new Thread(() -> {

            PackageInstaller.Session session=null;
            HttpURLConnection connection=null;
            boolean committed=false;
            boolean held=false;
            int pendingSession=-1;
            try {
                if(cancel.get())throw new InterruptedException("Download canceled");
                PackageInstaller installer=activity.getPackageManager().getPackageInstaller();
                android.content.SharedPreferences saved=activity.getSharedPreferences("next_verified_session",0);
                int previous=retainedSession(installer,saved,newVersionCode,expectedBytes,expectedDigest,cancel);
                if(cancel.get())throw new InterruptedException("Download canceled");
                final int id;
                if(previous>=0) {
                    id=previous;
                    session=installer.openSession(id);
                } else {
                PackageInstaller.SessionParams params=new PackageInstaller.SessionParams(
                        PackageInstaller.SessionParams.MODE_FULL_INSTALL);
                params.setAppPackageName(PACKAGE);
                params.setSize(expectedBytes);
                if(Build.VERSION.SDK_INT>=31)
                    params.setRequireUserAction(
                            PackageInstaller.SessionParams.USER_ACTION_REQUIRED);
                id=installer.createSession(params);
                session=installer.openSession(id);
                connection=openPinnedGitHubAsset(downloadUrl);
                int response=connection.getResponseCode();
                if(response!=HttpURLConnection.HTTP_OK)
                    throw new SecurityException("GitHub APK HTTP status "+response);
                long length=connection.getContentLengthLong();
                if(length>=0 && length!=expectedBytes)
                    throw new SecurityException("GitHub APK length differs from release metadata");
                MessageDigest digest=MessageDigest.getInstance("SHA-256");
                long count=0,prevPercent=-1;
                try(InputStream input=connection.getInputStream();
                    OutputStream staged=session.openWrite("base.apk",0,expectedBytes)){
                    byte[] bytes=new byte[128*1024];int n;
                    while((n=input.read(bytes))!=-1){
                        if(cancel.get())throw new InterruptedException("Download canceled");
                        count+=n;
                        if(count>expectedBytes || count>MAX_APK)
                            throw new SecurityException("APK exceeded signed release size");
                        digest.update(bytes,0,n);
                        staged.write(bytes,0,n);
                        final int percent=(int)(count*100/expectedBytes);
                        if(percent>=prevPercent+2){
                            prevPercent=percent;
                            MAIN.post(() -> {
                                if(ownerAlive(activity) && progress.isShowing()){
                                    bar.setProgress(percent);
                                    state.setText("Verified download: "+percent+"%");
                                }
                            });
                        }
                    }
                    session.fsync(staged);
                }
                StringBuilder sha=new StringBuilder("sha256:");
                for(byte byteValue:digest.digest())
                    sha.append(String.format(Locale.US,"%02x",byteValue&255));
                if(count!=expectedBytes || !expectedDigest.equals(sha.toString()))
                    throw new SecurityException("APK SHA-256 mismatch — install blocked");
                if(cancel.get())throw new InterruptedException("Download canceled");
                }
                if(cancel.get())throw new InterruptedException("Download canceled");
                if(!phoneDisplay(activity,"commit") || !phoneAtStart || !ownerAlive(activity)) {
                    held=saved.edit().putInt("id",id).putLong("version",newVersionCode)
                            .putString("digest",expectedDigest).commit();
                    if(!held) throw new IllegalStateException("Cannot retain verified download");
                    MAIN.post(()->{
                        if(!ownerAlive(activity)) return;
                        progress.dismiss();
                        error(activity,"Download verified. Installation paused. Exit DeX, disconnect external displays, "
                                +"then select Check for updates → Update in app on the phone. Keep it disconnected "
                                +"until installation finishes. The saved download will be checked again.");
                    });
                    return;
                }
                if(previous>=0 && !saved.edit().clear().commit()) throw new IllegalStateException("Session state");
                Intent statusIntent=new Intent(activity,
                        CharoiteNextInstallStatusReceiver.class);
                statusIntent.setAction(CharoiteNextInstallStatusReceiver.ACTION);
                statusIntent.putExtra("session_id",id);
                PendingIntent callback=PendingIntent.getBroadcast(activity,id,statusIntent,
                        PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_MUTABLE);
                pendingSession=id;
                CharoiteNextInstallStatusReceiver.expect(activity,id,newVersionCode);
                session.commit(callback.getIntentSender());
                committed=true;
                MAIN.post(()->{
                    if(!ownerAlive(activity))return;
                    if(progress.isShowing()){
                        state.setText("Verified. Opening Android installation approval…");
                        progress.dismiss();
                    }
                    if(!activity.isFinishing() && !activity.isDestroyed())
                        android.widget.Toast.makeText(activity,
                            "APK verified. Approve Android's installer to update in place.",
                            android.widget.Toast.LENGTH_LONG).show();
                });
            }catch(Exception ex){
                final String message=cancel.get() || ex instanceof InterruptedException
                        ? "Update canceled. No APK installed or app data changed."
                        : "In-app update could not complete ("+ex.getClass().getSimpleName()
                          +"). Nothing was installed. Try Check for updates again.";
                MAIN.post(()->{
                    if(!ownerAlive(activity))return;
                    if(progress.isShowing())progress.dismiss();
                    if(!activity.isFinishing() && !activity.isDestroyed())error(activity,message);
                });
            }finally{
                if(!committed && pendingSession>=0)
                    CharoiteNextInstallStatusReceiver.failed(activity,pendingSession);
                if(connection!=null)connection.disconnect();
                if(session!=null){
                    if(!committed && !held)try{session.abandon();}catch(Exception ignored){}
                    try{session.close();}catch(Exception ignored){}
                }
                BUSY.set(false);
            }
        },"CharoiteNextVerifiedInAppApkUpdate").start();
    }

    /** HTTPS + exact domain allowlist; GitHub release assets use signed redirects. */
    private static HttpURLConnection openPinnedGitHubAsset(String location)
            throws Exception {
        URL current=new URL(location);
        for(int redirect=0;redirect<6;redirect++){
            if(!"https".equalsIgnoreCase(current.getProtocol())
                    || (current.getPort()!=-1 && current.getPort()!=443)
                    || current.getUserInfo()!=null || current.getRef()!=null)
                throw new SecurityException("Unsafe GitHub release redirect");
            String host=current.getHost().toLowerCase(Locale.US);
            if(!host.equals("github.com")
                    && !host.equals("release-assets.githubusercontent.com")
                    && !host.equals("objects.githubusercontent.com"))
                throw new SecurityException("Update redirect host not trusted");
            HttpURLConnection c=(HttpURLConnection)current.openConnection();
            c.setRequestMethod("GET");
            c.setInstanceFollowRedirects(false);
            c.setConnectTimeout(15000);
            c.setReadTimeout(30000);
            c.setRequestProperty("Accept","application/octet-stream");
            c.setRequestProperty("User-Agent","CharoiteNext-VerifiedUpdater/1");
            int status=c.getResponseCode();
            if(status==HttpURLConnection.HTTP_MOVED_PERM
                    || status==HttpURLConnection.HTTP_MOVED_TEMP
                    || status==307 || status==308){
                String next=c.getHeaderField("Location");
                c.disconnect();
                if(next==null || next.length()>4096)
                    throw new SecurityException("Invalid GitHub asset redirect");
                current=new URL(current,next);
                continue;
            }
            if(status!=HttpURLConnection.HTTP_OK){
                c.disconnect();
                throw new SecurityException("GitHub asset download refused");
            }
            return c;
        }
        throw new SecurityException("Too many GitHub release redirects");
    }

    private static boolean allowApproval(android.content.Context context,int sessionId) {
        if(phoneDisplay(context,"approval")) return true;
        try {context.getPackageManager().getPackageInstaller().abandonSession(sessionId);}
        catch(RuntimeException unavailable) {}
        CharoiteNextInstallStatusReceiver.failed(context,sessionId);
        android.widget.Toast.makeText(context,"Installation paused. Exit DeX and disconnect external displays, "
                +"then check for updates on your phone.",android.widget.Toast.LENGTH_LONG).show();
        return false;
    }

    public static void showInstallerConfirmation(android.content.Context context,
            Intent confirmation,int sessionId){
        if(confirmation==null)return;
        Activity owner=currentOwner.get();
        if(owner!=null && !owner.isFinishing() && !owner.isDestroyed()){
            MAIN.post(()->{
                if(!ownerAlive(owner)) { showFallbackApproval(context,confirmation,sessionId); return; }
                if(!allowApproval(owner,sessionId)) return;
                try {owner.startActivity(confirmation);}
                catch(Exception ignored){showFallbackApproval(context,confirmation,sessionId);}
            });
        } else showFallbackApproval(context,confirmation,sessionId);
    }

    private static void showFallbackApproval(android.content.Context context,
            Intent confirmation,int sessionId){
        if(!allowApproval(context,sessionId)) return;
        try {
            confirmation.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(confirmation);
        } catch(Exception ignored) {
            // System may restrict background UI. The user can open app again.
            android.widget.Toast.makeText(context,
                "Android install confirmation could not open. Return to Charoite Next.",
                android.widget.Toast.LENGTH_LONG).show();
        }
    }

    private static boolean ownerAlive(Activity activity) {
        return activity!=null && !activity.isFinishing() && !activity.isDestroyed();
    }

    private static void error(Activity activity,String message){
        new AlertDialog.Builder(activity)
            .setTitle("Charoite Next update")
            .setMessage(message)
            .setPositiveButton("Close",null).show();
    }
}
