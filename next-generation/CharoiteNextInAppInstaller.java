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

    static boolean readyForApproval(boolean sameSession, boolean alive, boolean focused,
                                    boolean changed, boolean phone) {
        return sameSession && alive && focused && !changed && phone;
    }

    static boolean phoneDisplay(android.content.Context c,String stage) {
        return inspect(c,stage,null);
    }

    static boolean inspect(android.content.Context c,String stage,StringBuilder report) {
        boolean allowed=false;
        String details="display information unavailable";
        try {
            android.content.res.Configuration cfg=c.getResources().getConfiguration();
            boolean systemDesk=(cfg.uiMode & android.content.res.Configuration.UI_MODE_TYPE_MASK)
                    ==android.content.res.Configuration.UI_MODE_TYPE_DESK;
            boolean desk=systemDesk;
            String samsung="n/a";
            if("samsung".equalsIgnoreCase(Build.MANUFACTURER)) {
                try {
                    Class<?> type=cfg.getClass();
                    boolean enabled=type.getField("semDesktopModeEnabled").getInt(cfg)
                            ==type.getField("SEM_DESKTOP_MODE_ENABLED").getInt(null);
                    samsung=String.valueOf(enabled);
                    desk |= enabled;
                } catch(ReflectiveOperationException | SecurityException unavailable) {
                    samsung="unavailable";
                }
            }
            int host=0;
            boolean multi=false;
            if(c instanceof Activity) {
                Activity owner=(Activity)c;
                multi=Build.VERSION.SDK_INT>=24 && owner.isInMultiWindowMode();
                android.view.Display display=Build.VERSION.SDK_INT>=30 ? owner.getDisplay()
                        : owner.getWindowManager().getDefaultDisplay();
                host=display==null || !display.isValid() ? -1 : display.getDisplayId();
            }
            android.view.Display[] screens=c.getSystemService(android.hardware.display.DisplayManager.class).getDisplays();
            boolean primary=false;
            StringBuilder ids=new StringBuilder();
            for(android.view.Display screen:screens) {
                if(screen.getDisplayId()==android.view.Display.DEFAULT_DISPLAY && screen.isValid()) primary=true;
                if(ids.length()>0) ids.append(", ");
                ids.append(screen.getDisplayId()).append(screen.isValid()?"":" invalid");
            }
            allowed=!multi && allowPhoneInstall(desk,host,screens.length,primary);
            details="Desk mode="+systemDesk+", Samsung DeX="+samsung
                    +", host="+(c instanceof Activity?String.valueOf(host):"background")
                    +", multi-window="+multi+", display IDs=["+ids+"], primary valid="+primary;
        } catch(RuntimeException unavailable) { allowed=false; }
        if(stage!=null) CharoiteNextInstallStatusReceiver.recordDisplay(c,stage,allowed,details);
        if(report!=null) report.append(details);
        return allowed;
    }

    // Only the simulation collects display properties. Keep a bounded sample even
    // when a device sends a burst of refresh-rate callbacks on the main thread.
    private static final class Timeline {
        final long start;
        final StringBuilder first=new StringBuilder();
        String last="";
        String firstHold;
        int added,removed,updated;
        Timeline(long start) {this.start=start;}
        long opening=-1, lost=-1, gained=-1, closing=-1, back=-1;
        int beforeOpen, beforeClose;
        int count(){return added+removed+updated;}
        void open(long now){opening=now-start;beforeOpen=count();}
        void ownerFocus(long now,boolean focused) {
            if(opening<0) return;
            if(!focused && closing<0 && lost<0) lost=now-start;
            if(focused && closing>=0 && back<0) back=now-start;
        }
        void dialogFocus(long now) {
            if(opening>=0 && closing<0 && gained<0) gained=now-start;
        }
        void dismiss(long now){closing=now-start;beforeClose=count();}
        boolean completed(boolean focused) {
            return focused && lost>=opening && gained>=opening && opening>=0
                    && closing>=lost && closing>=gained && back>=closing;
        }
        String stamp(long t){return t<0?"unseen":"+"+t+" ms";}
        String focusSummary(boolean focused) {
            if(opening<0) return "Focus test skipped, Portal was unavailable or unfocused";
            return (completed(focused)?"Focus returned":"Focus path incomplete")
                    +"\nShow / Portal lost / dialog focused · "+stamp(opening)+" / "+stamp(lost)+" / "+stamp(gained)
                    +"\nDismiss / Portal regained · "+stamp(closing)+" / "+stamp(back)
                    +(closing<0?"":"\nDisplay callbacks before / during / after dialog · "
                    +beforeOpen+" / "+(beforeClose-beforeOpen)+" / "+(count()-beforeClose));
        }
        void record(long now,String type,int id,boolean blocks,String details) {
            if("added".equals(type)) added++;
            else if("removed".equals(type)) removed++;
            else updated++;
            String row="\n+"+(now-start)+" ms · "+type+" #"+id
                    +(blocks?" · hold":" · observed")+" · "+details;
            if(blocks && firstHold==null)firstHold=row;
            if(added+removed+updated<=8) first.append(row);
            else last=row;
        }
        // A blocking event can otherwise disappear in the middle of a callback burst.
        String windowReport(long now,String before,String after) {
            return "\nDisplays at tap\n"+before
                    +"\nDisplays at second sample\n"+after
                    +"\nFirst blocking display event · "+(firstHold==null?"none":firstHold.trim())
                    +"\n"+summary(now);
        }
        String summary(long now) {
            int omitted=added+removed+updated-9;
            return "Callbacks over "+(now-start)+" ms · added "+added+", removed "+removed
                    +", changed "+updated+first+(omitted>0?"\n"+omitted+" intervening callbacks omitted":"")+last;
        }
    }

    // Keep even a brief connect/disconnect latched through the approval callback.
    private static final class Watch implements android.hardware.display.DisplayManager.DisplayListener {
        final android.hardware.display.DisplayManager manager;
        volatile boolean changed;
        volatile int session=-1;
        Timeline trace;
        Watch(Activity owner) {
            manager=owner.getSystemService(android.hardware.display.DisplayManager.class);
            manager.registerDisplayListener(this,MAIN);
        }
        String mode(android.view.Display screen) {
            if(screen==null || !screen.isValid()) return "unavailable";
            android.view.Display.Mode m=screen.getMode();
            return m.getPhysicalWidth()+"x"+m.getPhysicalHeight()+" @"+Math.round(screen.getRefreshRate())
                    +"Hz rot="+(90*screen.getRotation())+" state="+screen.getState();
        }
        String snapshot() {
            StringBuilder result=new StringBuilder();
            try {
                for(android.view.Display screen:manager.getDisplays()) {
                    if(result.length()>0) result.append("\n");
                    result.append("#").append(screen.getDisplayId()).append(" ").append(mode(screen));
                    if(result.length()>360) { result.append(" …"); break; }
                }
            } catch(RuntimeException unavailable) {return "unavailable";}
            return result.length()==0?"none":result.toString();
        }
        void event(String type,int id,boolean blocks) {
            if(blocks) changed=true;
            if(trace==null) return;
            long now=android.os.SystemClock.elapsedRealtime();
            String details="unavailable";
            if("removed".equals(type)) details="disconnected";
            else try { details=mode(manager.getDisplay(id)); } catch(RuntimeException ignored) {}
            trace.record(now,type,id,blocks,details);
        }
        public void onDisplayAdded(int id) { event("added",id,true); }
        public void onDisplayRemoved(int id) { event("removed",id,true); }
        public void onDisplayChanged(int id) { event("changed",id,id!=android.view.Display.DEFAULT_DISPLAY); }
        void close() {
            changed=true;
            try {manager.unregisterDisplayListener(this);} catch(RuntimeException ignored) {}
        }
    }
    private static volatile Watch activeWatch;

    // A diagnostic listener only. Never share the install watch or session.
    static final class TransitionDisplays {
        private final Watch listener;
        TransitionDisplays(Activity owner,long start) {
            if(BUSY.get() || simulating) throw new IllegalStateException("Busy");
            listener=new Watch(owner);
            listener.trace=new Timeline(start);
            simulating=true;
        }
        int count(){return listener.trace.count();}
        String stop(long now) {
            listener.close();
            simulating=false;
            return listener.trace.summary(now);
        }
    }

    // Only the most recent simulation survives activity recreation in this process.
    private static String lastSimulation;
    private static boolean simulating;
    private static void showSimulation(Activity owner,String report) {
        new AlertDialog.Builder(owner).setTitle("Handoff result").setMessage(report)
                .setPositiveButton("Close",null)
                .setNeutralButton("Copy",(dialog,which)->{
                    android.content.ClipboardManager clip=owner.getSystemService(android.content.ClipboardManager.class);
                    if(clip!=null) clip.setPrimaryClip(android.content.ClipData.newPlainText("Portal handoff",report));
                }).show();
    }

    // Focus changes here belong to Portal windows only. Never call the OS installer.
    private static final class FocusProbe {
        final Activity owner;
        final Timeline trace;
        final android.view.ViewTreeObserver.OnWindowFocusChangeListener portalListener;
        final android.view.ViewTreeObserver.OnWindowFocusChangeListener dialogListener;
        android.view.ViewTreeObserver portalTree,dialogTree;
        AlertDialog window;
        FocusProbe(Activity activity,Timeline timeline) {
            owner=activity;
            trace=timeline;
            portalListener=focused->trace.ownerFocus(now(),focused);
            dialogListener=focused->{if(focused) trace.dialogFocus(now());};
        }
        long now(){return android.os.SystemClock.elapsedRealtime();}
        void open() {
            if(!ownerAlive(owner) || !owner.hasWindowFocus()) return;
            try {
                portalTree=owner.getWindow().getDecorView().getViewTreeObserver();
                portalTree.addOnWindowFocusChangeListener(portalListener);
                window=new AlertDialog.Builder(owner).setTitle("Portal focus test")
                        .setMessage("This window will close automatically. No installation is taking place.")
                        .setCancelable(false).create();
                trace.open(now());
                window.show();
                dialogTree=window.getWindow().getDecorView().getViewTreeObserver();
                dialogTree.addOnWindowFocusChangeListener(dialogListener);
                if(window.getWindow().getDecorView().hasWindowFocus()) trace.dialogFocus(now());
            } catch(RuntimeException unavailable) { dismiss(); }
        }
        void dismiss() {
            if(window==null) return;
            if(dialogTree!=null && dialogTree.isAlive()) dialogTree.removeOnWindowFocusChangeListener(dialogListener);
            trace.dismiss(now());
            try {if(window.isShowing()) window.dismiss();} catch(RuntimeException detached) {}
            window=null;
        }
        void finish() {
            dismiss();
            if(portalTree!=null && portalTree.isAlive()) portalTree.removeOnWindowFocusChangeListener(portalListener);
        }
    }

    // A separate monitor and synthetic session. Never touch the active install or trace.
    public static void testHandoff(Activity owner) {
        if(!ownerAlive(owner) || !PACKAGE.equals(owner.getPackageName())) return;
        if(BUSY.get() || simulating) {
            error(owner,"Wait for the current download or check to finish.");
            return;
        }
        AlertDialog.Builder prompt=new AlertDialog.Builder(owner)
                .setTitle("Test update handoff")
                .setMessage("Keep Portal in front for 5 seconds. A test window will open and close automatically. No download or installation. If Portal changes screens, return here and tap Last result.")
                .setNegativeButton("Cancel",null)
                .setPositiveButton("Start check",(d,w)->{
                    if(BUSY.get() || simulating || !ownerAlive(owner)) return;
                    final Watch probe;
                    try {probe=new Watch(owner);}
                    catch(RuntimeException unavailable) {error(owner,"Display monitor unavailable.");return;}
                    simulating=true;
                    probe.trace=new Timeline(android.os.SystemClock.elapsedRealtime());
                    StringBuilder before=new StringBuilder();
                    boolean initial=inspect(owner,null,before);
                    String startModes=probe.snapshot();
                    probe.session=1;
                    FocusProbe focus=new FocusProbe(owner,probe.trace);
                    MAIN.postDelayed(focus::open,1500);
                    MAIN.postDelayed(focus::dismiss,3500);
                    MAIN.postDelayed(()->{
                        focus.finish();
                        boolean alive=ownerAlive(owner);
                        boolean focused=alive && owner.hasWindowFocus();
                        StringBuilder after=new StringBuilder();
                        boolean phone=alive && inspect(owner,null,after);
                        boolean changed=probe.changed;
                        boolean ready=readyForApproval(probe.session==1,alive,focused,changed,initial && phone);
                        String timeline=probe.trace.summary(android.os.SystemClock.elapsedRealtime());
                        probe.close();
                        simulating=false;
                        lastSimulation="Meteorite Alpha · handoff simulation · API "+Build.VERSION.SDK_INT
                                +"\n"+(ready?"Phone display checks passed":"Approval would be held")
                                +"\n"+probe.trace.focusSummary(focused)
                                +"\nStart · "+before+"\n"+startModes
                                +"\n"+timeline+"\nEnd · "+(alive?after.toString():"original window closed")
                                +"\n"+probe.snapshot()
                                +"\nFocused="+focused+", blocking event="+changed
                                +"\nNo APK or installer session used. Keep DeX off for real updates.";
                        if(focused) showSimulation(owner,lastSimulation);
                    },5000);
                });
        if(lastSimulation!=null) prompt.setNeutralButton("Last result",(d,w)->showSimulation(owner,lastSimulation));
        prompt.show();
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
            long expectedBytes, String expectedDigest, long newVersionCode, UpdateWindow ui) {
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
        if(BUSY.get() || simulating) return;
        CharoiteNextInstallStatusReceiver.beginDisplayLog(activity);
        if(!phoneDisplay(activity,"preflight")) {
            CharoiteNextUpdateChecker.showDisplayCheck(activity);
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
                        if(!phoneDisplay(activity,"preflight")) {
                            CharoiteNextUpdateChecker.showDisplayCheck(activity);
                            return;
                        }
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
        final Watch watch;
        try { watch=new Watch(activity); }
        catch(RuntimeException unavailable) {
            BUSY.set(false);
            error(activity,"Cannot monitor displays. Update paused.");
            return;
        }
        activeWatch=watch;
        boolean phoneAtStart=phoneDisplay(activity,"download");
        if(!phoneAtStart) {
            watch.close();
            BUSY.set(false);
            CharoiteNextUpdateChecker.showDisplayCheck(activity);
            return;
        }
        final AtomicBoolean cancel=ui.cancel;
        final AlertDialog progress=ui.dialog;
        final TextView state=ui.state;
        final ProgressBar bar=ui.bar;
        try {ui.begin(false);}
        catch(RuntimeException lost){
            watch.close();
            BUSY.set(false);
            progress.dismiss();
            return;
        }
        new Thread(() -> {

            PackageInstaller.Session session=null;
            HttpURLConnection connection=null;
            boolean committed=false;
            boolean held=false;
            int pendingSession=-1;
            try {
                if(cancel.get())throw new InterruptedException("Download canceled");
                requireWindow(activity,ui,watch,"progress",500);
                MAIN.post(()->state.setText("Checking verified release…"));
                PackageInstaller installer=activity.getPackageManager().getPackageInstaller();
                android.content.SharedPreferences saved=CharoiteNextInstallStatusReceiver.verifiedSession(activity);
                int previous=retainedSession(installer,saved,newVersionCode,expectedBytes,expectedDigest,cancel);
                if(cancel.get())throw new InterruptedException("Download canceled");
                final int id;
                if(previous>=0) {
                    requireWindow(activity,ui,watch,"session",0);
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
                connection=openPinnedGitHubAsset(downloadUrl);
                int response=connection.getResponseCode();
                if(response!=HttpURLConnection.HTTP_OK)
                    throw new SecurityException("GitHub APK HTTP status "+response);
                long length=connection.getContentLengthLong();
                if(length>=0 && length!=expectedBytes)
                    throw new SecurityException("GitHub APK length differs from release metadata");
                requireWindow(activity,ui,watch,"session",0);
                id=installer.createSession(params);
                try{session=installer.openSession(id);}
                catch(Exception unavailable){installer.abandonSession(id);throw unavailable;}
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
                if(!phoneDisplay(activity,"commit") || !phoneAtStart || !ownerAlive(activity) || watch.changed) {
                    if(watch.changed) CharoiteNextInstallStatusReceiver.recordDisplay(activity,"change",false,"display connected or removed");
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
                requireWindow(activity,ui,watch,"verified window",0);
                if(previous>=0 && !saved.edit().clear().commit()) throw new IllegalStateException("Session state");
                Intent statusIntent=new Intent(activity,
                        CharoiteNextInstallStatusReceiver.class);
                statusIntent.setAction(CharoiteNextInstallStatusReceiver.ACTION);
                statusIntent.putExtra("session_id",id);
                PendingIntent callback=PendingIntent.getBroadcast(activity,id,statusIntent,
                        PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_MUTABLE);
                pendingSession=id;
                CharoiteNextInstallStatusReceiver.expect(activity,id,newVersionCode);
                watch.session=id;
                if(watch.changed || !phoneDisplay(activity,"handoff") || !ownerAlive(activity))
                    throw new IllegalStateException("Display changed");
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
                        : ex instanceof DisplayHold ? "Update paused. Keep Portal visible and focused on the phone with DeX off and all external displays disconnected."
                        : "In-app update could not complete ("+ex.getClass().getSimpleName()
                          +"). Nothing was installed. Try Check for updates again.";
                MAIN.post(()->{
                    if(!ownerAlive(activity))return;
                    if(progress.isShowing())progress.dismiss();
                    if(!activity.isFinishing() && !activity.isDestroyed())error(activity,message);
                });
            }finally{
                if(!committed) watch.close();
                else MAIN.postDelayed(watch::close,60000);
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

    private static void pauseApproval(android.content.Context context,int sessionId,String reason) {
        CharoiteNextInstallStatusReceiver.recordDisplay(context,"approval hold",false,reason);
        try {context.getPackageManager().getPackageInstaller().abandonSession(sessionId);}
        catch(RuntimeException unavailable) {}
        CharoiteNextInstallStatusReceiver.failed(context,sessionId);
        android.widget.Toast.makeText(context,"Installation paused. Keep Portal open on the disconnected phone "
                +"and check for updates again.",android.widget.Toast.LENGTH_LONG).show();
    }

    static void showInstallerConfirmation(android.content.Context context,
            Intent confirmation,int sessionId){
        if(confirmation==null)return;
        // Allow the download dialog to dismiss and focus to return to the original window.
        MAIN.postDelayed(()->{
            Activity owner=currentOwner.get();
            Watch watch=activeWatch;
            boolean same=watch!=null && watch.session==sessionId;
            boolean alive=ownerAlive(owner);
            boolean focused=alive && owner.hasWindowFocus();
            boolean changed=!same || watch.changed;
            boolean phone=alive && phoneDisplay(owner,"approval");
            boolean ready=readyForApproval(same,alive,focused,changed,phone);
            if(same) watch.close();
            if(!ready) {
                pauseApproval(context,sessionId,"same session="+same+", focused="+focused+", display changed or expired="+changed);
                return;
            }
            long launchAt=System.currentTimeMillis();
            try {owner.startActivity(confirmation);}
            catch(RuntimeException unavailable){pauseApproval(context,sessionId,"approval unavailable");return;}
            CharoiteNextInstallStatusReceiver.observeConfirmation(owner,sessionId,launchAt);
        },500);
    }

    private static boolean ownerAlive(Activity activity) {
        return activity!=null && !activity.isFinishing() && !activity.isDestroyed();
    }

    // One dialog owns consent and progress. Do not open a second window on tap.
    static final class UpdateWindow {
        final AlertDialog dialog;
        final TextView state;
        final ProgressBar bar;
        final LinearLayout panel;
        final AtomicBoolean cancel=new AtomicBoolean(false);
        boolean started;
        UpdateWindow(Activity owner,AlertDialog.Builder prompt){
            panel=new LinearLayout(owner);
            panel.setOrientation(LinearLayout.VERTICAL);
            int pad=Math.round(16*owner.getResources().getDisplayMetrics().density);
            panel.setPadding(pad,pad,pad,pad);
            state=new TextView(owner);
            bar=new ProgressBar(owner,null,android.R.attr.progressBarStyleHorizontal);
            bar.setMax(100);
            panel.addView(state);
            panel.addView(bar);
            panel.setVisibility(android.view.View.GONE);
            dialog=prompt.setView(panel).create();
        }
        void show(Runnable action){
            dialog.show();
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
                if(started)return;
                try {action.run();}
                finally {if(!started)dialog.dismiss();}
            });
        }
        void begin(boolean test){
            dialog.setCancelable(false);
            dialog.setTitle(test?"Update window test":"Updating Meteorite Alpha");
            dialog.setMessage(test?"Display check only. No download or installation.":
                    "Keep Portal open on the disconnected phone. Android will ask for approval after verification.");
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setVisibility(android.view.View.GONE);
            android.widget.Button neutral=dialog.getButton(AlertDialog.BUTTON_NEUTRAL);
            if(neutral!=null)neutral.setVisibility(android.view.View.GONE);
            android.widget.Button stop=dialog.getButton(AlertDialog.BUTTON_NEGATIVE);
            stop.setText(test?"Cancel test":"Cancel download");
            stop.setOnClickListener(v->{cancel.set(true);dialog.dismiss();});
            state.setText("Checking display and window focus…");
            panel.setVisibility(android.view.View.VISIBLE);
            started=true;
        }
    }

    static boolean windowReady(boolean phone,boolean focused,boolean attached,boolean changed){
        return phone && focused && attached && !changed;
    }

    // Only called on the UI thread. The dialog, not its activity, owns focus.
    private static boolean sampleWindow(Activity owner,UpdateWindow ui,Watch watch,StringBuilder details){
        boolean phone=ownerAlive(owner) && inspect(owner,null,details);
        android.view.Window window=ui.dialog.getWindow();
        android.view.View decor=window==null?null:window.getDecorView();
        boolean focused=decor!=null && decor.hasWindowFocus();
        android.view.Display display=decor==null?null:decor.getDisplay();
        boolean attached=ui.dialog.isShowing() && decor!=null && decor.isAttachedToWindow()
                && display!=null && display.isValid() && display.getDisplayId()==android.view.Display.DEFAULT_DISPLAY
                && display.getState()==android.view.Display.STATE_ON;
        details.append(", dialog display=").append(display==null?-1:display.getDisplayId())
                .append(", focus=").append(focused).append(", changed=").append(watch.changed);
        return windowReady(phone,focused,attached,watch.changed);
    }

    private static final class DisplayHold extends Exception {}
    private static void requireWindow(Activity owner,UpdateWindow ui,Watch watch,String stage,long delay)
            throws DisplayHold,InterruptedException {
        if(ui.cancel.get())throw new InterruptedException();
        java.util.concurrent.FutureTask<Boolean> check=new java.util.concurrent.FutureTask<>(()->{
            StringBuilder details=new StringBuilder();
            boolean ready=sampleWindow(owner,ui,watch,details);
            CharoiteNextInstallStatusReceiver.recordDisplay(owner,stage,ready,details.toString());
            return ready;
        });
        MAIN.postDelayed(check,delay);
        try{
            if(!check.get(4,java.util.concurrent.TimeUnit.SECONDS) || watch.changed)throw new DisplayHold();
        }catch(java.util.concurrent.ExecutionException | java.util.concurrent.TimeoutException failure){
            throw new DisplayHold();
        }finally{MAIN.removeCallbacks(check);}
        if(ui.cancel.get())throw new InterruptedException();
    }

    public static void testUpdateWindow(Activity owner){
        if(!ownerAlive(owner) || !PACKAGE.equals(owner.getPackageName()) || BUSY.get() || simulating)return;
        UpdateWindow ui=new UpdateWindow(owner,new AlertDialog.Builder(owner)
                .setTitle("Test update window")
                .setMessage("Checks the update button transition without contacting the installer or downloading an APK.")
                .setNegativeButton("Back",null).setPositiveButton("Run test",null));
        ui.show(()->{
            if(BUSY.get() || simulating)return;
            final long tapped=android.os.SystemClock.elapsedRealtime();
            final Watch probe;
            try{probe=new Watch(owner);}catch(RuntimeException ex){error(owner,"Display monitor unavailable.");return;}
            simulating=true;
            probe.trace=new Timeline(tapped);
            ui.dialog.setOnDismissListener(d->{probe.close();simulating=false;});
            String initialDisplays=probe.snapshot();
            StringBuilder report=new StringBuilder("Meteorite Alpha · Update window test · API "+Build.VERSION.SDK_INT);
            StringBuilder before=new StringBuilder();
            boolean first=sampleWindow(owner,ui,probe,before);
            report.append("\nAt tap · ").append(first?"PHONE READY":"BLOCKED").append(" · ").append(before);
            try {ui.begin(true);} catch(RuntimeException lost){ui.dialog.dismiss();return;}
            MAIN.postDelayed(()->{
                if(!ui.dialog.isShowing() || !ownerAlive(owner)){ui.dialog.dismiss();return;}
                StringBuilder after=new StringBuilder();
                boolean second=sampleWindow(owner,ui,probe,after);
                long sampled=android.os.SystemClock.elapsedRealtime();
                report.append("\nAfter ").append(sampled-tapped).append(" ms · ").append(second?"PHONE READY":"BLOCKED").append(" · ").append(after)
                        .append(probe.trace.windowReport(sampled,initialDisplays,probe.snapshot()))
                        .append("\nNo installer session, network request or approval.");
                probe.trace=null;
                ui.panel.setVisibility(android.view.View.GONE);
                ui.dialog.setMessage(report.toString());
                android.widget.Button close=ui.dialog.getButton(AlertDialog.BUTTON_NEGATIVE);
                close.setText("Close");
                android.widget.Button copy=ui.dialog.getButton(AlertDialog.BUTTON_POSITIVE);
                copy.setText("Copy");
                copy.setOnClickListener(v->{
                    android.content.ClipboardManager clip=owner.getSystemService(android.content.ClipboardManager.class);
                    if(clip!=null)clip.setPrimaryClip(android.content.ClipData.newPlainText("Update window",report.toString()));
                });
                copy.setVisibility(android.view.View.VISIBLE);
                ui.dialog.setCancelable(true);
            },500);
        });
    }

    private static void error(Activity activity,String message){
        new AlertDialog.Builder(activity)
            .setTitle("Charoite Next update")
            .setMessage(message)
            .setPositiveButton("Close",null).show();
    }
}
