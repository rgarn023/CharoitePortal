package com.charoitegames.core;

import android.app.Activity;
import android.app.ActivityManager;
import android.app.AlertDialog;
import android.app.ApplicationExitInfo;
import android.app.ApplicationStartInfo;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;
import android.os.Build;
import android.widget.Toast;

/** Private installer callback. Only the approved Next update can request a return to Portal. */
public final class CharoiteNextInstallStatusReceiver extends BroadcastReceiver {
    public static final String ACTION="com.charoitx.action.NEXT_APK_INSTALL_STATUS";
    static final String CHANNEL="next_update_complete";
    private static final int NOTICE=27412;

    private static SharedPreferences state(Context context) {
        return context.getSharedPreferences("next_update_return", Context.MODE_PRIVATE);
    }

    static android.content.SharedPreferences verifiedSession(Context c) {
        return c.getSharedPreferences("next_verified_session",Context.MODE_PRIVATE);
    }

    static void beginDisplayLog(Context c) {
        c.getSharedPreferences("next_display_guard",Context.MODE_PRIVATE).edit().clear().apply();
    }

    static void recordDisplay(Context c,String stage,boolean allowed,String details) {
        c.getSharedPreferences("next_display_guard",0).edit().putString(stage,
                (allowed?"phone only":"held")+" ("+details+")").apply();

    }

    static String displayReport(android.content.Context c) {
        android.content.SharedPreferences p=c.getSharedPreferences("next_display_guard",0);
        StringBuilder out=new StringBuilder();
        for(String key:new String[]{"preflight","download","progress","session","verified window","commit","change","handoff","approval","approval hold","return"})
            if(p.contains(key)) out.append("\nDisplay at ").append(key).append(" · ").append(p.getString(key,""));
        return out.toString();
    }

    static void expect(Context context, int session, long version) {
        if(!state(context).edit().putInt("session",session).putLong("expected",version)
                .putLong("started",System.currentTimeMillis()).putLong("target",version)
                .putString("progress","verified APK").remove("callback").remove("notice")
                .remove("bal").remove("bal_ms").remove("task0").remove("task0_id")
                .remove("task4").remove("task4_id").remove("task15").remove("task15_id")
                .remove("notice_at_boot").remove("history_boot").remove("boot_task").remove("tap_recovery")
                .remove("request_ms").remove("delivery_ms").remove("delivery_route").remove("focus_ms")
                .remove("shortcut4").remove("shortcut15").remove("check4").remove("check15").remove("assistance")
                .remove("boot_pid").remove("boot_ns").remove("boot_elapsed_ns").remove("boot_saved").remove("boot_root").remove("approval_task")
                .remove("entry_package").remove("entry_success").remove("boot_stage")
                .remove("fresh_post").remove("fresh_check").remove("control_build").remove("control_ms").remove("control_reason")
                .remove("verified_at").remove("approval_pending_at").remove("approval_launch_at")
                .remove("approval_loss_at").remove("dispatch").remove("backup").remove("v70_session")
                .remove("process_task").remove("process_task_id").remove("process_ms").remove("recovery_ms").remove("boot_route").remove("boot_ms").remove("visible_ms")
                .remove("package_ms").remove("success_ms").remove("skip").commit())
            throw new IllegalStateException("Could not save update session");
    }

    // Preserve the previous build's existing start marker, including upgrades
    // from 1367. These diagnostic fields never authorize a launch or session.
    private static void preserveStart(SharedPreferences p,SharedPreferences.Editor edit,long installed) {
        if(p.getLong("expected",-1)==installed && p.getLong("target",-1)==installed
                && p.getInt("session",-1)>=0 && p.contains("started") && !p.contains("verified_at"))
            edit.putLong("verified_at",p.getLong("started",0));
    }

    private static boolean matchesAttempt(SharedPreferences p,int session,long started) {
        return session>=0 && started>0 && p.getInt("session",-1)==session
                && p.getLong("started",-1)==started && p.getLong("expected",-1)>0
                && p.getLong("expected",-1)==p.getLong("target",-1);
    }

    static void failed(Context context, int session) {
        SharedPreferences prefs=state(context);
        if(session>=0 && prefs.getInt("session",-1)==session) {
            prefs.edit().remove("session").remove("expected").remove("started")
                    .putString("progress","installation cancelled or failed").apply();
            cancelNotice(context);
        }
    }

    // Diagnostic only. Never use launcher extras to authorize a return or installation.
    private static final String RETURN_BUILD="com.charoitx.return_build";
    private static final String NOTICE_TAP="com.charoitx.notice_tap";
    // Activity and installer callbacks run on the main thread. A process death
    // must not leave behind a persistent "boot in progress" lock.
    private static java.lang.ref.WeakReference<Activity> boot = new java.lang.ref.WeakReference<>(null);

    private static boolean fromHistory(Intent intent) {
        return intent!=null && (intent.getFlags() & Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY)!=0;
    }

    static void bootStarted(Activity activity, Intent intent, boolean restored) {
        boot = new java.lang.ref.WeakReference<>(activity);
        try {
            PackageInfo info=activity.getPackageManager().getPackageInfo(activity.getPackageName(),0);
            SharedPreferences prefs=state(activity);
            long build=info.getLongVersionCode();
            if (prefs.getLong("target",-1)!=build || prefs.contains("boot_ms")
                    || prefs.getLong("opened",-1)==build) return;
            String route=restored ? "restored activity" : "other entry";
            if (!restored && intent!=null) {
                if (Intent.ACTION_MAIN.equals(intent.getAction())) route="launcher intent";
                else if ("com.charoitx.action.RETURN_AFTER_UPDATE".equals(intent.getAction()))
                    route="update intent";
            }
            String root="unknown";
            try { root=String.valueOf(activity.isTaskRoot()); } catch(RuntimeException ignored) { }
            prefs.edit().putString("boot_route",route)
                    .putInt("boot_pid",android.os.Process.myPid()).putLong("boot_ns",System.nanoTime())
                    .putLong("boot_elapsed_ns",android.os.SystemClock.elapsedRealtimeNanos())
                    .putBoolean("boot_saved",restored).putString("boot_root",root)
                    .putString("boot_stage",stageAtBoot(prefs,build))
                    .putInt("boot_task",activity.getTaskId()).putBoolean("history_boot",fromHistory(intent))
                    .putLong("boot_ms",System.currentTimeMillis()-info.lastUpdateTime)
                    .putString("notice_at_boot",activeNotice(activity,NOTICE)).commit();
        } catch(Exception ignored) { }
    }

    static void bootDestroyed(Activity activity) {
        if (boot.get()==activity) boot.clear();
    }

    static String skipReason(boolean visible, boolean received, boolean attempted, boolean starting) {
        if (visible) return "Portal already visible";
        if (received) return "return intent already received";
        if (attempted) return "return already requested";
        if (starting) return "Portal already starting";
        return null;
    }

    static void bootFocused(Activity activity) {
        try {
            SharedPreferences prefs=state(activity);
            if (!prefs.contains("boot_ms") || prefs.contains("focus_ms")) return;
            PackageInfo info=activity.getPackageManager().getPackageInfo(activity.getPackageName(),0);
            if (prefs.getLong("target",-1)==info.getLongVersionCode())
                prefs.edit().putLong("focus_ms",System.currentTimeMillis()-info.lastUpdateTime).apply();
        } catch(Exception ignored) { }
    }

    static void noteLauncher(Context context, Intent intent) {
        noteLauncher(context,intent,false);
    }

    static void noteLauncher(Context context, Intent intent, boolean existing) {
        try {
            // A task restored from history can replay the old base intent, including notification extras.
            if(intent==null || fromHistory(intent) || !"com.charoitx.action.RETURN_AFTER_UPDATE".equals(intent.getAction())
                    || !intent.hasExtra(RETURN_BUILD))return;
            long build=intent.getLongExtra(RETURN_BUILD,-1);
            SharedPreferences prefs=state(context);
            if(build<1 || (prefs.getLong("attempted",-1)!=build &&
                    !(intent.getBooleanExtra(NOTICE_TAP,false) && prefs.getLong("expected",-1)==build))
                    || prefs.getLong("opened",-1)==build || prefs.getLong("received",-1)==build) return;
            PackageInfo info=context.getPackageManager().getPackageInfo(context.getPackageName(),0);
            if(info.getLongVersionCode()!=build || prefs.getLong("target",-1)!=build) return;
            prefs.edit().putLong("received",build)
                    .putLong("delivery_ms",System.currentTimeMillis()-info.lastUpdateTime)
                    .putString("delivery_route",existing ? "existing boot activity" : "new boot activity")
                    .putBoolean("notice_tap",intent.getBooleanExtra(NOTICE_TAP,false)).commit();
        } catch(Exception ignored) { }
    }

    public static String returnReport(Context context,long build) {
        SharedPreferences prefs=state(context);
        String label="Update return: ";
        if(prefs.getLong("control_build",-1)==build && prefs.getLong("received",-1)!=build)
            return label+(prefs.getLong("opened",-1)==build
                    ? "Portal opened without an explicit launch request" : "waiting for Portal to open");
        if(prefs.getLong("target",-1)==build && prefs.getLong("manual_display_return",-1)==build
                && prefs.getLong("received",-1)!=build)
            return label+"display guard held automatic return"+(prefs.getLong("opened",-1)==build
                    ? ", Portal opened separately" : ", open Portal manually");
        if (prefs.getLong("target",-1)==build && prefs.getLong("opened",-1)==build
                && prefs.getLong("received",-1)!=build && prefs.getBoolean("history_boot",false))
            return label+"Portal opened from task history, direct delivery unconfirmed";
        if(prefs.getLong("opened",-1)==build && prefs.getLong("received",-1)==build
                && "existing boot activity".equals(prefs.getString("delivery_route","")))
            return label+"return reached an existing boot screen, Portal opened";
        if(prefs.getLong("opened",-1)==build && prefs.getLong("received",-1)==build)
            return label+(prefs.getBoolean("notice_tap",false) ? "notification tap" : "automatic launch")
                    +" reached Portal";
        if (prefs.getLong("target",-1)==build && prefs.getBoolean("tap_recovery",false)
                && prefs.getLong("attempted",-1)!=build)
            return label+(prefs.getLong("opened",-1)==build ? "Portal opened separately after notification" : "Open Portal tap available");
        if(prefs.getLong("attempted",-1)==build)
            return label+(prefs.getLong("opened",-1)==build ? "Portal opened without confirmed return delivery" : "requested, Portal not yet visible");
        if(prefs.getLong("opened",-1)==build) {
            if(prefs.getLong("target",-1)==build && prefs.contains("skip"))
                return label+"Portal opened, duplicate launch skipped";
            return label+"Portal opened without a recorded return request";
        }
        return label+"no request recorded for this build";
    }

    private static String taskMatch(SharedPreferences prefs) {
        int bootTask=prefs.getInt("boot_task",-1);
        if (bootTask<0) return "no boot task recorded";
        StringBuilder matches=new StringBuilder();
        for (String key:new String[]{"task0_id","task4_id","task15_id"}) {
            if (matches.length()>0) matches.append(" / ");
            int id=prefs.getInt(key,-1);
            matches.append(id<0 ? "unknown" : id==bootTask ? "same" : "different");
        }
        return matches.toString();
    }

    private static void cancelNotice(Context context) {
        try { context.getSystemService(NotificationManager.class).cancel(NOTICE); }
        catch(RuntimeException ignored) { }
    }

    public static void portalVisible(Context context) {
        try {
            long installed=context.getPackageManager().getPackageInfo(context.getPackageName(),0).getLongVersionCode();
            SharedPreferences prefs=state(context);
            // Resuming the old build under Android's confirmation UI must not remove the fallback.
            if(prefs.getLong("expected",-1)>installed) return;
            boot.clear();
            cancelNotice(context);
            if(prefs.getLong("opened",-1)!=installed) {
                SharedPreferences.Editor edit=prefs.edit().putLong("opened",installed);
                if(prefs.getLong("target",-1)==installed)
                    edit.putLong("visible_ms",System.currentTimeMillis()-
                            context.getPackageManager().getPackageInfo(context.getPackageName(),0).lastUpdateTime);
                preserveStart(prefs,edit,installed);
                if(prefs.getLong("expected",-1)==installed)
                    edit.putInt("v70_session",prefs.getInt("session",-1)).remove("session").remove("expected").remove("started")
                            .putString("progress",prefs.contains("callback") ? "Portal visible" : "Installed, Portal visible without a recorded callback");
                edit.apply();
            }
        } catch(Exception ignored) { }
    }

    private static Intent returnIntent(Context context,long build) {
        // A distinct explicit action starts boot instead of resuming a stale launcher task.
        return new Intent(context,CharoiteNextBootActivity.class)
                .setAction("com.charoitx.action.RETURN_AFTER_UPDATE")
                .putExtra(RETURN_BUILD,build)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_SINGLE_TOP);
    }

    private static void prepareReturn(Context context,int session) {
        SharedPreferences prefs=state(context);
        long target=prefs.getLong("expected",-1);
        if(target<1 || prefs.getInt("session",-1)!=session) return;
        long callbackAt=System.currentTimeMillis();
        Intent backup=returnIntent(context,target);
        // An early tap during approval should not clear the active Portal.
        backup.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_SINGLE_TOP);
        boolean posted=postReturn(context,backup,true);
        prefs.edit().putLong("approval_pending_at",prefs.getLong("approval_pending_at",callbackAt))
                .putString("progress","Android approval requested")
                .putString("backup",posted ? "posted" : "unavailable").commit();
    }

    // Android owns the confirmation window. Record the request and our own
    // first focus loss only, never infer an approval tap from either signal.
    static void observeConfirmation(Activity owner,int session,long launchAt) {
        try {
            SharedPreferences p=state(owner);
            long started=p.getLong("started",-1);
            if(!matchesAttempt(p,session,started) || p.contains("approval_launch_at")) return;
            p.edit().putLong("approval_launch_at",launchAt).putInt("approval_task",owner.getTaskId()).apply();
            android.view.ViewTreeObserver tree=owner.getWindow().getDecorView().getViewTreeObserver();
            if(!tree.isAlive()) return;
            class Loss implements android.view.ViewTreeObserver.OnWindowFocusChangeListener,Runnable {
                boolean closed;
                public void run() {
                    if(closed) return;
                    closed=true;
                    if(tree.isAlive()) tree.removeOnWindowFocusChangeListener(this);
                }
                public void onWindowFocusChanged(boolean focused) {
                    if(focused || closed) return;
                    run();
                    if(matchesAttempt(p,session,started) && p.getLong("approval_launch_at",0)==launchAt)
                        p.edit().putLong("approval_loss_at",System.currentTimeMillis()).apply();
                }
            }
            Loss loss=new Loss();
            new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(loss,30000);
            tree.addOnWindowFocusChangeListener(loss);
            if(!owner.hasWindowFocus()) loss.onWindowFocusChanged(false);
        } catch(RuntimeException ignored) { /* Observation cannot fail installation. */ }
    }

    public static String notificationState(Context context) {
        try {
            if(Build.VERSION.SDK_INT>=33 && context.checkSelfPermission("android.permission.POST_NOTIFICATIONS")
                    !=PackageManager.PERMISSION_GRANTED) return "notifications not allowed";
            NotificationManager nm=context.getSystemService(NotificationManager.class);
            if(!nm.areNotificationsEnabled())return "app notifications off";
            if(Build.VERSION.SDK_INT>=26) {
                NotificationChannel ch=nm.getNotificationChannel(CHANNEL);
                if(ch!=null && ch.getImportance()==NotificationManager.IMPORTANCE_NONE) return "update channel off";
            }
            return "available";
        } catch(RuntimeException unavailable) { return "unavailable"; }
    }

    static boolean canNotify(Context context) {
        return "available".equals(notificationState(context));
    }

    private static final int TEST_NOTICE=27413;

    private static String activeNotice(Context context,int id) {
        try {
            NotificationManager manager=context.getSystemService(NotificationManager.class);
            for(android.service.notification.StatusBarNotification item:manager.getActiveNotifications())
                if(item.getId()==id && item.getTag()==null) return "active";
            return "absent";
        } catch(RuntimeException unavailable) { return "unknown"; }
    }

    // Same notification slot, distinct tap token from the pre-install shortcut.
    private static final int FRESH_OPEN=100000;
    private static int freshCode(long version) {
        return FRESH_OPEN+(int)version;
    }
    private static String shortcutStatus(Context context,long build) {
        String permission=notificationState(context);
        if(!"available".equals(permission)) return permission;
        String stage="token lookup";
        try {
            PendingIntent existing=PendingIntent.getActivity(context,freshCode(build),
                    returnIntent(context,build).putExtra(NOTICE_TAP,true),
                    PendingIntent.FLAG_NO_CREATE|PendingIntent.FLAG_IMMUTABLE);
            if(existing==null) return "fresh tap token missing";
            stage="active notification query";
            NotificationManager manager=context.getSystemService(NotificationManager.class);
            for(android.service.notification.StatusBarNotification item:manager.getActiveNotifications()) {
                if(item.getId()!=NOTICE || item.getTag()!=null) continue;
                Notification notification=item.getNotification();
                if(!CHANNEL.equals(notification.getChannelId())) return "channel mismatch";
                if(notification.contentIntent==null) return "tap action missing";
                return existing.equals(notification.contentIntent) ? "verified" : "tap token mismatch";
            }
            return "notification not active";
        } catch(RuntimeException unavailable) {return stage+" failed";}
    }

    private static boolean scheduleVerification(Context context,Runnable verify) {
        return new android.os.Handler(context.getMainLooper()).postDelayed(verify,250);
    }

    private static Notification.Builder updateBuilder(Context context) {
        if(Build.VERSION.SDK_INT<26) return new Notification.Builder(context);
        NotificationManager manager=context.getSystemService(NotificationManager.class);
        manager.createNotificationChannel(new NotificationChannel(CHANNEL,
                "Update complete",NotificationManager.IMPORTANCE_DEFAULT));
        return new Notification.Builder(context,CHANNEL);
    }

    // Separate ID, no launch intent and no writes to the real install session.
    static void testShortcut(Activity activity) {
        try {
            if(Build.VERSION.SDK_INT<26 || !canNotify(activity)) {
                Toast.makeText(activity,notificationState(activity),Toast.LENGTH_LONG).show();
                return;
            }
            Notification test=updateBuilder(activity).setTimeoutAfter(60000L)
                    .setSmallIcon(com.winlator.R.drawable.ic_charoite_status)
                    .setContentTitle("Meteorite Alpha notification test")
                    .setContentText("Test only. No update was installed. Swipe to dismiss.")
                    .setOnlyAlertOnce(true).build();
            activity.getSystemService(NotificationManager.class).notify(TEST_NOTICE,test);
            new android.os.Handler(activity.getMainLooper()).postDelayed(() -> {
                if(activity.isFinishing() || activity.isDestroyed()) return;
                String status=activeNotice(activity,TEST_NOTICE);
                Toast.makeText(activity,"Test notification: "+status+". Check the notification panel.",
                        Toast.LENGTH_LONG).show();
            },1000);
        } catch(RuntimeException unavailable) {
            Toast.makeText(activity,"Could not send the test notification.",Toast.LENGTH_LONG).show();
        }
    }

    private static boolean postReturn(Context context, Intent launch, boolean pending) {
        return "posted".equals(publishShortcut(context,launch,pending,false));
    }

    private static String publishShortcut(Context context,Intent launch,boolean pending,boolean fresh) {
        String stage="notification setup";
        try {
            NotificationManager notifications=context.getSystemService(NotificationManager.class);
            String permission=notificationState(context);
            if(!"available".equals(permission)) return permission;
            Notification.Builder builder=updateBuilder(context);
            permission=notificationState(context);
            if(!"available".equals(permission)) return permission;
            stage="tap token creation";
            PendingIntent open=PendingIntent.getActivity(context,fresh?freshCode(launch.getLongExtra(RETURN_BUILD,-1)):NOTICE,new Intent(launch).putExtra(NOTICE_TAP,true),
                    PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
            if(open==null) return "tap token unavailable";
            stage="notification post";
            if(Build.VERSION.SDK_INT>=26) builder.setTimeoutAfter(pending ? 1800000L : 600000L);
            builder.addAction(new Notification.Action.Builder(
                    android.R.drawable.ic_menu_view,"Open Portal",open).build());
            notifications.notify(NOTICE,builder.setSmallIcon(com.winlator.R.drawable.ic_charoite_status)
                    .setContentTitle(pending ? "Meteorite Alpha update" : "Meteorite Alpha updated")
                    .setOnlyAlertOnce(fresh || pending || state(context).contains("request_ms"))
                    .setContentText(pending ? "After installation, tap Open Portal." : "Tap to reopen, or select Meteorite Alpha in Recent apps.")
                    .setContentIntent(open).setAutoCancel(!pending).build());
            return "posted";
        } catch(Exception unavailable) { return stage+" failed"; }
    }

    // The package and session broadcasts sometimes leave no record. Give both
    // first chance. A main process started for an activity must not redirect it.
    static boolean armRecovery(Context context) {
        try {
            SharedPreferences prefs=state(context);
            if (prefs.getInt("session",-1)<0 || prefs.getBoolean("tap_recovery",false)) return false;
            PackageInfo info=context.getPackageManager().getPackageInfo(context.getPackageName(),0);
            long build=info.getLongVersionCode();
            if (prefs.getLong("expected",-1)!=build || prefs.getLong("target",-1)!=build
                    || prefs.getLong("control_build",-1)==build) return false;
            long delay=System.currentTimeMillis()-info.lastUpdateTime;
            if (!prefs.contains("process_ms")) {
                SharedPreferences.Editor first=prefs.edit().putLong("process_ms",delay);
                sampleTasks(context,first,"process_task");
                first.commit();
            }
            // A late process start may restore the shortcut but must not launch UI.
            return delay>=0 && delay<=60000 && !prefs.contains("boot_ms")
                    && prefs.getLong("attempted",-1)!=build;
        } catch(Exception unavailable) { return false; }
    }

    static boolean verifiedReturnPolicy(long version) {
        return version>=1376 && Build.VERSION.SDK_INT==37
                && "samsung".equalsIgnoreCase(Build.MANUFACTURER) && "SM-S948U".equalsIgnoreCase(Build.MODEL);
    }

    static void recoverPending(Context context) {
        try {
            SharedPreferences prefs=state(context);
            int session=prefs.getInt("session",-1);
            if (session<0 || prefs.contains("boot_ms") || boot.get()!=null
                    || !"Android approval requested".equals(prefs.getString("progress",""))) return;
            reopen(context,session,false,true);
        } catch(RuntimeException unavailable) {
            android.util.Log.w("NextUpdate","Update recovery unavailable",unavailable);
        }
    }

    // Snapshot before later callbacks can change the recorded order.
    private static String stageAtBoot(SharedPreferences p,long build) {
        if(p.getLong("control_build",-1)==build) return "explicit launch withheld";
        if(p.contains("request_ms")) return "launch already requested";
        if(p.contains("fresh_post")) return "shortcut check started, no request recorded";
        if(p.contains("entry_package") || p.contains("entry_success")) return "callback entered, no request recorded";
        return "no callback entry or launch request recorded";
    }

    // Only the two receiver routes use this overload. Record entry before
    // eligibility checks, including after Portal has retired the session.
    private static void recordEntry(Context c,int session,boolean replaced) {
        long at=System.currentTimeMillis();
        try {
            SharedPreferences p=state(c);
            PackageInfo info=c.getPackageManager().getPackageInfo(c.getPackageName(),0);
            long age=at-info.lastUpdateTime;
            if(age<0 || age>120000 || p.getLong("target",-1)!=info.getLongVersionCode()) return;
            if(!replaced && (session<0 || session!=p.getInt("session",p.getInt("v70_session",-1)))) return;
            String key=replaced?"entry_package":"entry_success";
            if(!p.contains(key)) p.edit().putLong(key,age).apply();
        } catch(Exception ignored) { }
    }

    private static void reopen(Context context, int session, boolean replaced) {
        recordEntry(context,session,replaced);
        reopen(context,session,replaced,false);
    }

    // Receiver and recovery callbacks are serialized on the main thread.
    private static int checkingSession=-1;
    private static void reopen(Context context, int session, boolean replaced, boolean recovery) {
        reopen(context,session,replaced,recovery,false);
    }

    private static void reopen(Context context, int session, boolean replaced, boolean recovery,boolean verify) {
        try {
            String name=context.getPackageName();
            PackageManager manager=context.getPackageManager();
            PackageInfo info=manager.getPackageInfo(name,0);
            long installed=info.getLongVersionCode();
            long now=System.currentTimeMillis();
            SharedPreferences prefs=state(context);
            if(now-info.lastUpdateTime<0 || now-info.lastUpdateTime>120000) return;
            int pending=prefs.getInt("session",-1);
            if(verify && (pending<0 || pending!=session || !verifiedReturnPolicy(installed))) return;
            if (recovery) {
                if (pending<0 || prefs.getLong("target",-1)!=installed || now-info.lastUpdateTime>65000
                        || prefs.getLong("attempted",-1)==installed || prefs.getLong("opened",-1)==installed
                        || prefs.getLong("received",-1)==installed) return;
                String source=Build.VERSION.SDK_INT>=30
                        ? manager.getInstallSourceInfo(name).getInstallingPackageName()
                        : manager.getInstallerPackageName(name);
                if (!name.equals(source)) return;
            }
            int saved=prefs.getLong("target",-1)==installed ? prefs.getInt("v70_session",-1) : -1;
            if (pending<0 && saved>=0 && !replaced && session!=saved) return;
            if(pending>=0) {
                long age=now-prefs.getLong("started",0);
                if(prefs.getLong("expected",-1)!=installed || age<0 || age>1800000
                        || (!replaced && pending!=session)) return;
            } else if (saved<0) {
                // Older builds supplied session_id but did not persist the target version.
                if(replaced) {
                    String installer=Build.VERSION.SDK_INT>=30
                            ? manager.getInstallSourceInfo(name).getInstallingPackageName()
                            : manager.getInstallerPackageName(name);
                    if(!name.equals(installer)) return;
                } else if(session<0) return;
            }
            String event=recovery ? "recovery_ms" : replaced ? "package_ms" : "success_ms";
            Activity active=boot.get();
            boolean starting=active!=null && !active.isFinishing() && !active.isDestroyed();
            boolean attempted=prefs.getLong("attempted",-1)==installed;
            String reason=skipReason(prefs.getLong("opened",-1)==installed,
                    prefs.getLong("received",-1)==installed,attempted,starting);
            SharedPreferences.Editor trace=prefs.edit();
            if (!prefs.contains(event)) trace.putLong(event,now-info.lastUpdateTime);
            preserveStart(prefs,trace,installed);
            if (pending>=0) trace.putInt("v70_session",pending);
            // Both real callbacks and the process-start fallback converge here.
            // Once enrolled, retain the decision even after a tap, dismissal or restart.
            if(prefs.getLong("control_build",-1)==installed || (pending>=0 && checkingSession==pending)) {
                if(!recovery && !prefs.contains("callback"))
                    trace.putString("callback",replaced ? "package replaced" : "session success");
                trace.apply();
                return;
            }
            if(verify) trace.putString("fresh_check","superseded before verification");
            if (reason!=null) {
                if (prefs.getLong("target",-1)==installed) {
                    if (!recovery && !prefs.contains("callback"))
                        trace.putString("callback",replaced ? "package replaced" : "session success");
                    if (!attempted && !prefs.contains("skip")) {
                        trace.putString("skip",reason).putString("dispatch","skipped: "+reason)
                                .putString("callback",replaced ? "package replaced" : "session success")
                                .putString("notice","not needed");
                    }
                    trace.apply();
                }
                return;
            }
            if (!recovery && prefs.getBoolean("tap_recovery",false))
                trace.putString("assistance","installer callback after notification");
            if (!recovery && !prefs.contains("callback")) trace.putString("callback",replaced ? "package replaced" : "session success");
            if(!CharoiteNextInAppInstaller.phoneDisplay(context,"return")
                    || prefs.getLong("manual_display_return",-1)==installed) {
                boolean posted=postReturn(context,returnIntent(context,installed),false);
                trace.putLong("manual_display_return",installed).putString("dispatch","manual reopen only")
                        .putString("notice",posted?"posted":"unavailable").putString("progress","installed")
                        .putString("assistance","display changed or unavailable").commit();
                return;
            }
            sampleTasks(context,trace,"task0");
            // Phone-only return with verified recovery. Keep expected/session until Portal
            // opens so a real shortcut tap can be attributed without marking attempted.
            if(verifiedReturnPolicy(installed) && pending>=0
                    && prefs.getLong("target",-1)==installed) {
                String outcome;
                if(!verify) {
                    String posted=publishShortcut(context,returnIntent(context,installed),false,true);
                    trace.putString("fresh_post",posted);
                    if("posted".equals(posted)) {
                        // Allow Android to publish the notification. Re-enter all original
                        // session, visibility, source, and display checks before deciding.
                        Context app=context.getApplicationContext();
                        checkingSession=pending;
                        boolean queued=false;
                        try {
                            queued=scheduleVerification(app,()->{
                                if(checkingSession!=pending) return;
                                checkingSession=-1;
                                reopen(app,pending,replaced,recovery,true);
                            });
                        } catch(RuntimeException ignored) { }
                        if(queued) {
                            trace.putString("fresh_check","waiting for verification")
                                    .putString("notice","posted").apply();
                            return;
                        }
                        checkingSession=-1;
                        outcome="verification scheduling failed";
                    } else outcome="post failed, "+posted;
                } else outcome=shortcutStatus(context,installed);
                trace.putString("fresh_check",outcome);
                if("verified".equals(outcome)) {
                    if(!trace.putLong("control_build",installed)
                            .putLong("control_ms",System.currentTimeMillis()-info.lastUpdateTime)
                            .putString("control_reason",recovery?"process fallback":"installer callback")
                            .putString("dispatch","withheld after recovery verification")
                            .putString("notice","active, matching Open Portal shortcut")
                            .putString("progress","installed").commit()) return;
                    watchReturn(context,installed);
                    return;
                }
                trace.putString("control_reason","fallback, "+outcome);
            }
            // A speculative process-start fallback has no installer callback.
            // On recent Android use a direct tap when available. A real callback
            // can still arrive later and run the normal deduplicated return.
            boolean lateRecovery=recovery && (now-info.lastUpdateTime>20000
                    || prefs.getLong("process_ms",0)>15000);
            if (recovery && (Build.VERSION.SDK_INT>=36 || lateRecovery) && pending>=0) {
                if (prefs.getBoolean("tap_recovery",false)) return;
                if (postReturn(context,returnIntent(context,installed),false)) {
                    trace.putBoolean("tap_recovery",true).putString("dispatch","waiting for Open Portal tap")
                            .putString("notice","posted").putString("progress","installed")
                            .putString("assistance",lateRecovery ? "late start, Open Portal notification" : "Open Portal notification").commit();
                    return;
                }
            }
            if (lateRecovery) {
                trace.putString("dispatch","late start, manual reopen only")
                        .putString("assistance","shortcut unavailable, use Recent apps")
                        .putString("notice","unavailable").commit();
                return;
            }
            // Both broadcasts can arrive. Consume once before requesting the normal launcher.
            if(!trace.putLong("attempted",installed).putLong("target",installed)
                    .putLong("request_ms",System.currentTimeMillis()-info.lastUpdateTime)
                    .putString("progress","installed").remove("expected")
                    .remove("session").remove("started").commit())return;
            Intent launch=returnIntent(context,installed);
            try { watchLaunchPolicy(context,installed); } catch(RuntimeException ignored) { }

            try {
                context.startActivity(launch);
                prefs.edit().putString("dispatch","requested").commit();
            } catch(RuntimeException blocked) {
                prefs.edit().putString("dispatch",blocked.getClass().getSimpleName()).commit();
            }
            boolean notified=prefs.getBoolean("tap_recovery",false)
                    && "active".equals(activeNotice(context,NOTICE));
            if (!notified) notified=postReturn(context,launch,false);
            prefs.edit().putString("notice",notified ? "posted" : "unavailable").apply();
            watchReturn(context,installed);
        } catch(Exception blocked) {
            android.util.Log.w("NextUpdate","Could not reopen Meteorite Alpha",blocked);
        }
    }

    // Only observe a pending update. Never launch a second activity on a timer.
    static boolean checkReturn(Context context,long build,boolean last) {
        SharedPreferences prefs=state(context);
        String key=last ? "check15" : "check4";
        if (prefs.getLong("target",-1)!=build
                || (prefs.getLong("attempted",-1)!=build && prefs.getLong("control_build",-1)!=build)
                || prefs.contains(key)) return false;
        boolean visible=prefs.getLong("opened",-1)==build;
        boolean focused=prefs.contains("focus_ms");
        String stage=visible ? "Portal visible" : focused ? "boot focused"
                : prefs.contains("boot_ms") ? "boot created without focus"
                : prefs.getLong("received",-1)==build ? "intent received" : "no boot observed";
        String shortcut=visible ? "Portal visible" : activeNotice(context,NOTICE);
        String prior=prefs.getString("assistance","");
        boolean active="active".equals(shortcut);
        boolean assist=!visible && (last || !focused)
                && (prior.isEmpty() || (!active && "reopen notification active".equals(prior)));
        SharedPreferences.Editor edit=prefs.edit().putString(key,stage)
                .putString(last ? "shortcut15" : "shortcut4",shortcut);
        sampleTasks(context,edit,last ? "task15" : "task4");
        if (assist) edit.putString("assistance",active
                ? "reopen notification active" : "manual open hint requested");
        edit.apply();
        return assist && !active;
    }

    private static void watchReturn(Context context,long build) {
        Context app=context.getApplicationContext();
        android.os.Handler handler=new android.os.Handler(app.getMainLooper());
        for (int delay : new int[]{4000,15000}) {
            handler.postDelayed(() -> {
                try {
                    if (checkReturn(app,build,delay==15000))
                        Toast.makeText(app,"Meteorite Alpha updated. Open from Recent apps or Apps.",
                                Toast.LENGTH_LONG).show();
                } catch(RuntimeException ignored) { }
            },delay);
        }
    }

    // Only app-owned task records. Never include intent contents, component names or other apps.
    private static void sampleTasks(Context context,SharedPreferences.Editor edit,String key) {
        String result="unavailable";
        if (Build.VERSION.SDK_INT>=29) {
            try {
                ActivityManager manager=context.getSystemService(ActivityManager.class);
                int count=0,running=0,id=-1;
                for (ActivityManager.AppTask task:manager.getAppTasks()) {
                    ActivityManager.RecentTaskInfo info=task.getTaskInfo();
                    if (info==null) continue;
                    count++;
                    if (info.isRunning) running++;
                    id=info.taskId;
                }
                result=count==0 ? "none" : count==1 ? (running==1 ? "running" : "retained")
                        : count+" tasks ("+running+" running)";
                if (count==1 && id>=0) edit.putInt(key+"_id",id);
            } catch(RuntimeException ignored) { }
        }
        edit.putString(key,result);
    }

    // This is a process-level warning, not proof of the cause of any specific missed launch.
    private static void recordLaunchWarning(SharedPreferences prefs,long build,long request,long elapsed,String type) {
        if (elapsed<0 || elapsed>4000 || !"android.os.strictmode.BackgroundActivityLaunchViolation".equals(type)
                || prefs.getLong("target",-1)!=build || prefs.getLong("attempted",-1)!=build
                || prefs.getLong("request_ms",-1)!=request || prefs.contains("bal_ms")) return;
        prefs.edit().putString("bal","background launch warning")
                .putLong("bal_ms",elapsed).apply();
    }

    private static void watchLaunchPolicy(Context context,long build) {
        SharedPreferences prefs=state(context);
        if (Build.VERSION.SDK_INT<36) {
            prefs.edit().putString("bal","unsupported").apply();
            return;
        }
        try {
            // Compile SDK 35. Use the public Android 16 method only where available.
            android.os.StrictMode.VmPolicy prior=android.os.StrictMode.getVmPolicy();
            android.os.StrictMode.VmPolicy.Builder builder=new android.os.StrictMode.VmPolicy.Builder(prior);
            builder.getClass().getMethod("detectBlockedBackgroundActivityLaunch").invoke(builder);
            android.os.Handler handler=new android.os.Handler(context.getMainLooper());
            long request=prefs.getLong("request_ms",-1);
            long start=android.os.SystemClock.elapsedRealtime();
            android.os.StrictMode.VmPolicy observed=builder.penaltyListener(handler::post,
                    violation -> recordLaunchWarning(prefs,build,request,android.os.SystemClock.elapsedRealtime()-start,violation.getClass().getName())).build();
            // Schedule cleanup before changing policy. Do not overwrite a newer policy.
            if (!handler.postDelayed(()->{
                try {
                    boolean ours=android.os.StrictMode.getVmPolicy()==observed;
                    if (ours) android.os.StrictMode.setVmPolicy(prior);
                    if (prefs.getLong("target",-1)==build && prefs.getLong("request_ms",-1)==request
                            && "watching".equals(prefs.getString("bal","")))
                        prefs.edit().putString("bal",ours ? "no warning observed" : "monitor interrupted").apply();
                } catch(RuntimeException ignored) { }
            },4000)) return;
            android.os.StrictMode.setVmPolicy(observed);
            prefs.edit().putString("bal","watching").apply();
        } catch(Exception unavailable) {
            prefs.edit().putString("bal","monitor unavailable").apply();
        }
    }

    // Bound diagnostics to the main process near this package replacement.
    // Wine tests deliberately exit in a separate process and must never be counted.
    // Emit only fixed terms, never the original description or paths.
    private static String exitDetail(String description) {
        if(description==null || description.trim().isEmpty()) return "description unavailable";
        String lower=description.toLowerCase(java.util.Locale.ROOT);
        StringBuilder matches=new StringBuilder();
        for(String term:new String[]{"update","replace","install","force stop","force-stop","stop",
                "remove","package","permission","restart","kill","background","cached","idle",
                "memory","freeze","dependency","task","display","configuration","user request"}) {
            if(!lower.contains(term)) continue;
            if(matches.length()>0) matches.append(", ");
            matches.append(term);
        }
        return matches.length()==0?"description present, no recognized terms":"description mentions "+matches;
    }

    private static String taskEvidence(SharedPreferences p) {
        int approval=p.getInt("approval_task",-1), bootTask=p.getInt("boot_task",-1);
        return "Saved state / task root / approval task match · "
                +(p.contains("boot_saved")?String.valueOf(p.getBoolean("boot_saved",false)):"unknown")
                +" / "+p.getString("boot_root","unknown")+" / "
                +(approval<0 || bootTask<0?"unknown":approval==bootTask?"same":"different");
    }

    private static String taskChain(SharedPreferences p) {
        int approval=p.getInt("approval_task",-1), first=p.getInt("process_task_id",-1);
        int bootTask=p.getInt("boot_task",-1);
        if(approval<0 || first<0 || bootTask<0) return "incomplete";
        if(approval==first && first==bootTask) return "same throughout";
        if(first==bootTask) return "changed before first process sample";
        if(approval==first) return "changed between first process sample and boot";
        return approval==bootTask?"boot matches approval only":"all different";
    }

    // Only inspect startup history when opening the report. Do not collect
    // intents, extras or caller identities. Ignore later launches in this PID.
    private static final class StartHistory {
        private static String distance(long nanos) {
            if(nanos<1000000L) return "<1 ms";
            if(nanos>120000000000L) return ">120 s";
            return nanos/1000000L+" ms";
        }
        static String read(Context c,SharedPreferences p) {
            try {
                int pid=p.getInt("boot_pid",-1);
                long anchor=p.getLong("boot_ns",-1), age=p.getLong("boot_ms",-1);
                if(pid<=0 || anchor<=0 || age<0 || age>120000) return "no recent boot sample";
                if(pid!=android.os.Process.myPid()) return "boot process changed";
                ActivityManager am=c.getSystemService(ActivityManager.class);
                ApplicationStartInfo match=null;
                long gap=0, window=age*1000000L;
                // Compare both clocks for diagnosis only. Keep the original match criteria.
                long elapsed=p.getLong("boot_elapsed_ns",-1);
                int elapsedHits=0;
                int total=0,samePid=0,main=0,missing=0,early=0,late=0,hits=0;
                long nearestEarly=Long.MAX_VALUE,nearestLate=Long.MAX_VALUE;
                for(ApplicationStartInfo row:am.getHistoricalProcessStartReasons(32)) {
                    total++;
                    if(row==null || row.getPid()!=pid) continue;
                    samePid++;
                    if(!c.getPackageName().equals(row.getProcessName())) continue;
                    main++;
                    java.util.Map<Integer,Long> times=row.getStartupTimestamps();
                    Long launch=times==null?null:times.get(ApplicationStartInfo.START_TIMESTAMP_LAUNCH);
                    if(launch==null || launch<=0) { missing++; continue; }
                    if(elapsed>=launch && elapsed-launch<=window) elapsedHits++;
                    if(launch>anchor) {
                        late++;
                        nearestLate=Math.min(nearestLate,launch-anchor);
                        continue;
                    }
                    if(anchor-launch>window) {
                        early++;
                        nearestEarly=Math.min(nearestEarly,anchor-launch-window);
                        continue;
                    }
                    hits++;
                    match=row;
                    gap=(anchor-launch)/1000000L;
                }
                String counts="\nStart records (total / same PID / main process / in window) · "
                        +total+" / "+samePid+" / "+main+" / "+hits
                        +"\nMain process timestamps (missing / before window / after boot) · "
                        +missing+" / "+early+" / "+late;
                if(elapsed>0) counts+="\nElapsed minus uptime at boot / alternate window matches · "
                        +((elapsed-anchor)/1000000L)+" ms / "+elapsedHits;
                if(early>0) counts+="\nClosest early record · "+distance(nearestEarly)+" before window";
                if(late>0) counts+="\nClosest late record · "+distance(nearestLate)+" after boot";
                if(hits>1) return "multiple matching starts"+counts;
                if(match==null) return "no matching start"+counts;
                String reason;
                switch(match.getReason()) {
                    case ApplicationStartInfo.START_REASON_LAUNCHER: reason="launcher"; break;
                    case ApplicationStartInfo.START_REASON_LAUNCHER_RECENTS: reason="Recents"; break;
                    case ApplicationStartInfo.START_REASON_BROADCAST: reason="broadcast"; break;
                    case ApplicationStartInfo.START_REASON_START_ACTIVITY: reason="activity"; break;
                    case ApplicationStartInfo.START_REASON_SERVICE: reason="service"; break;
                    case ApplicationStartInfo.START_REASON_JOB: reason="job"; break;
                    case ApplicationStartInfo.START_REASON_CONTENT_PROVIDER: reason="provider"; break;
                    default: reason="reason "+match.getReason();
                }
                String type;
                switch(match.getStartType()) {
                    case ApplicationStartInfo.START_TYPE_COLD: type="cold"; break;
                    case ApplicationStartInfo.START_TYPE_WARM: type="warm"; break;
                    case ApplicationStartInfo.START_TYPE_HOT: type="hot"; break;
                    default: type="unknown";
                }
                return reason+" / "+type+" / "+gap+" ms before boot"+counts;
            } catch(RuntimeException | LinkageError unavailable) { return "unavailable"; }
        }
    }

    private static String exitSummary(Context context,long update) {
        if(Build.VERSION.SDK_INT<30) return "Unavailable on this Android version";
        String name=context.getPackageName();
        StringBuilder out=new StringBuilder();
        try {
            ActivityManager am=context.getSystemService(ActivityManager.class);
            int count=0;
            for(ApplicationExitInfo exit:am.getHistoricalProcessExitReasons(name,0,32)) {
                long delta=exit.getTimestamp()-update;
                if(!name.equals(exit.getProcessName()) || delta < -120000 || delta > 300000) continue;
                String reason;
                switch(exit.getReason()) {
                    case ApplicationExitInfo.REASON_PACKAGE_UPDATED: reason="Android replaced APK"; break;
                    case ApplicationExitInfo.REASON_CRASH: reason="Java crash"; break;
                    case ApplicationExitInfo.REASON_CRASH_NATIVE: reason="native crash"; break;
                    case ApplicationExitInfo.REASON_ANR: reason="unresponsive"; break;
                    case ApplicationExitInfo.REASON_LOW_MEMORY: reason="low memory"; break;
                    case ApplicationExitInfo.REASON_PERMISSION_CHANGE: reason="Android runtime permission changed"; break;
                    case ApplicationExitInfo.REASON_USER_REQUESTED: reason="Android user-requested termination (10)"; break;
                    case ApplicationExitInfo.REASON_OTHER:
                        reason="Android system termination (13)";
                        reason+=" — "+exitDetail(exit.getDescription());
                        break;
                    default: reason="Android reason "+exit.getReason();
                }
                out.append("\n").append(delta).append(" ms  ").append(reason)
                        .append(" (status ").append(exit.getStatus()).append(")");
                if(++count==4) break;
            }
        } catch(RuntimeException unavailable) { return "History unavailable"; }
        return out.length()==0 ? "No matching exit recorded" : out.toString();
    }

    private static String timing(SharedPreferences prefs,String key) {
        return prefs.contains(key) ? prefs.getLong(key,0)+" ms" : "not observed";
    }

    // Report the last observed boundary only. A request does not prove delivery.
    static String handoffSummary(SharedPreferences prefs,long build) {
        if(prefs.getLong("target",-1)!=build) return "No matching in-app update";
        if(prefs.getLong("received",-1)==build)
            return prefs.getBoolean("notice_tap",false) ? "Open Portal notification received" : "Automatic return intent received";
        if(prefs.getLong("control_build",-1)==build) return "No launch requested, reopen shortcut verified";
        if(prefs.getLong("manual_display_return",-1)==build) return "Automatic return held for display change";
        if(prefs.contains("request_ms")) return "Return requested, delivery unconfirmed";
        if(prefs.contains("skip")) return "Launch skipped, "+prefs.getString("skip","");
        if(prefs.getBoolean("tap_recovery",false)) return "No callback, reopen shortcut offered";
        if(prefs.contains("recovery_ms")) return "Recovery checked, no automatic launch";
        if(!prefs.contains("callback") && prefs.getLong("process_ms",0)>60000)
            return "No callback, first process outside recovery window";
        if(!prefs.contains("callback")) return "Installed, no installer callback recorded";
        return "Installer callback recorded";
    }

    private static String interval(long from,long to) {
        if(from<=0 || to<=0) return "not recorded";
        if(to<from || to-from>1800000L) return "outside timing window";
        return (to-from)+" ms";
    }

    static String installTimeline(SharedPreferences p,long build,long replaced) {
        if(build<=0 || p.getLong("target",-1)!=build) return "";
        long verified=p.getLong("verified_at",p.getLong("started",0));
        long pending=p.getLong("approval_pending_at",0);
        long launch=p.getLong("approval_launch_at",0);
        long loss=p.getLong("approval_loss_at",0);
        String result="\nVerified APK to replacement · "+interval(verified,replaced);
        boolean missing=pending<=0 || launch<=0 || loss<=0 || verified<=0 || replaced<=0;
        boolean ordered=true;
        long first=0,previous=0;
        for(long stamp:new long[]{verified,pending,launch,loss,replaced}) {
            if(stamp<=0) continue;
            if(first==0) first=stamp;
            if(stamp<previous || stamp-first>1800000L) ordered=false;
            previous=stamp;
        }
        if(pending==0 && launch==0 && loss==0) {
            result+="\nApproval timing · no markers recorded";
        } else if(!ordered) {
            result+="\nApproval timing · inconsistent timestamps, intervals withheld";
        } else {
            result+="\nApproval timing · "+(missing?"partial":"all markers recorded")
                    +"\nVerified to approval callback · "+interval(verified,pending)
                    +"\nCallback to approval launch request · "+interval(pending,launch)
                    +"\nApproval request to Portal focus loss · "+interval(launch,loss)
                    +"\nFocus loss to replacement (includes user wait) · "+interval(loss,replaced)
                    +"\nApproval request to replacement (includes user wait) · "+interval(launch,replaced);
        }
        long request=p.getLong("request_ms",-1), delivery=p.getLong("delivery_ms",-1);
        if(request>=0 && delivery>=request && !p.getBoolean("notice_tap",false)
                && p.getLong("received",-1)==build)
            result+="\nAutomatic return request to delivery · "+(delivery-request)+" ms";
        long focus=p.getLong("focus_ms",-1), visible=p.getLong("visible_ms",-1);
        if(focus>=0 && visible>=focus)
            result+="\nBoot focus to Portal visible · "+(visible-focus)+" ms";
        return result;
    }

    // An observation belongs only to the report being copied. It must never
    // mark an intent received, change the launch policy or persist to a new build.
    private static final String[] REOPEN_CHOICES={
        "Boot started on its own", "I tapped Open Portal", "I used Recent apps",
        "I tapped the app icon", "Other or unsure"
    };

    static String observedStartup(int choice) {
        return "\nStartup (user) · "+(choice>=0 && choice<REOPEN_CHOICES.length
                ? REOPEN_CHOICES[choice] : "not provided");
    }

    public static void showReport(Activity activity) {
        if(!"com.charoitx".equals(activity.getPackageName()) || activity.isFinishing() || activity.isDestroyed()) return;
        new AlertDialog.Builder(activity)
                .setTitle("How did Portal reopen after the last update?")
                .setItems(REOPEN_CHOICES,(dialog,choice)->displayReportWithAnswer(activity,choice))
                .setNegativeButton("Skip",(dialog,which)->displayReportWithAnswer(activity,-1))
                .show();
    }

    private static void displayReportWithAnswer(Activity activity,int choice) {
        if(activity.isFinishing() || activity.isDestroyed()) return;
        if(!"com.charoitx".equals(activity.getPackageName())) return;
        String body;
        try {
            PackageInfo info=activity.getPackageManager().getPackageInfo(activity.getPackageName(),0);
            long build=info.getLongVersionCode();
            SharedPreferences prefs=state(activity);
            body="Meteorite Alpha update • build "+build+" • API "+Build.VERSION.SDK_INT
                    +observedStartup(choice)+"\n"+returnReport(activity,build)
                    +"\nRecorded handoff · "+handoffSummary(prefs,build)
                    +installTimeline(prefs,build,info.lastUpdateTime)+displayReport(activity);
            if(prefs.getLong("target",-1)==build) {
                boolean control=prefs.getLong("control_build",-1)==build;
                body+="\nReceiver entry (package / success) · "+timing(prefs,"entry_package")+" / "+timing(prefs,"entry_success")
                        +"\nAt first boot · "+prefs.getString("boot_stage","not sampled");
                body+="\nApproval → first process → boot task · "+taskChain(prefs)
                        +"\nAndroid start · "+(Build.VERSION.SDK_INT>=35?StartHistory.read(activity,prefs):"requires API 35")
                        +"\n"+taskEvidence(prefs);
                if(verifiedReturnPolicy(build)) body+="\nFresh shortcut post / check · "+prefs.getString("fresh_post","not attempted")+" / "+prefs.getString("fresh_check","not checked")+"\nVerified return policy · "+(control?"active at +"+timing(prefs,"control_ms"):"not active")
                        +" · "+prefs.getString("control_reason","no eligible decision");
                body+="\nInstall stage: "+prefs.getString("progress","unknown")
                    +"\nNo-callback notification route: "+(prefs.getBoolean("tap_recovery",false) ? "offered" : "not used")
                    +"\nReturn callback: "+prefs.getString("callback","not recorded")
                    +"\nLaunch: "+prefs.getString("dispatch","not recorded")
                    +"\nReturn delivery: "+prefs.getString("delivery_route","not observed")
                    +(prefs.getLong("received",-1)==build ? (prefs.getBoolean("notice_tap",false) ? " (notification)" : " (automatic intent)") : "")
                    +(control?"\nAfter hold at 4s / 15s: ":"\nAfter request at 4s / 15s: ")+prefs.getString("check4","not sampled")+" / "+prefs.getString("check15","not sampled")
                    +"\nRecovery: "+prefs.getString("assistance","none recorded")
                    +"\nReopen notification before / after: "+prefs.getString("backup","unknown")
                    +" / "+prefs.getString("notice","unknown")
                    +"\nReopen shortcut at first boot: "+prefs.getString("notice_at_boot","not sampled")
                    +"\nReopen shortcut at 4s / 15s: "+prefs.getString("shortcut4","not sampled")+" / "+prefs.getString("shortcut15","not sampled")
                    +"\nAndroid launch monitor (4s): "+prefs.getString("bal","not sampled")
                    +(prefs.contains("bal_ms") ? " at +"+timing(prefs,"bal_ms") : "")
                    +"\nFirst process task / boot match: "+prefs.getString("process_task","not sampled")+" / "
                    +(prefs.getInt("process_task_id",-1)<0 || prefs.getInt("boot_task",-1)<0 ? "unknown"
                        : prefs.getInt("process_task_id",-1)==prefs.getInt("boot_task",-1) ? "same" : "different")
                    +"\nApp tasks before / 4s / 15s: "+prefs.getString("task0","not sampled")+" / "
                    +prefs.getString("task4","not sampled")+" / "+prefs.getString("task15","not sampled")
                    +"\nBoot task match before / 4s / 15s: "+taskMatch(prefs)
                    +"\nFirst boot: "+prefs.getString("boot_route","not observed")
                    +(prefs.contains("history_boot") ? (prefs.getBoolean("history_boot",false)
                        ? " (history flag set)" : " (no history flag)") : "")
                    +(prefs.contains("request_ms") && prefs.getLong("boot_ms",-1)>=prefs.getLong("request_ms",0)
                        ? "\nRequest to first boot: "+(prefs.getLong("boot_ms",0)-prefs.getLong("request_ms",0))+" ms" : "")
                    +"\nTimes relative to APK replacement"
                    +"\nFirst process / fallback check: "+timing(prefs,"process_ms")+" / "+timing(prefs,"recovery_ms")
                    +"\nRequest / delivery / boot focus: "+timing(prefs,"request_ms")+" / "+timing(prefs,"delivery_ms")+" / "+timing(prefs,"focus_ms")
                    +"\nBoot / Portal visible: "+timing(prefs,"boot_ms")+" / "+timing(prefs,"visible_ms")
                    +"\nPackage replaced / session success: "+timing(prefs,"package_ms")+" / "+timing(prefs,"success_ms");
            }
            body+="\nReopen shortcut now: "+notificationState(activity);
            body+="\nPortal exits relative to APK update: "+exitSummary(activity,info.lastUpdateTime);
        } catch(Exception unavailable) { body="Update history unavailable."+observedStartup(choice); }
        final String report=body;
        AlertDialog.Builder reportBuilder=new AlertDialog.Builder(activity).setTitle("Last update").setMessage(report)
                .setNegativeButton("Close",null).setPositiveButton("Copy report",(dialog,which)->
                    activity.getSystemService(android.content.ClipboardManager.class)
                        .setPrimaryClip(android.content.ClipData.newPlainText("Meteorite update",report)));
        if(Build.VERSION.SDK_INT>=26 && !canNotify(activity)) {
            reportBuilder.setNeutralButton("Notifications",(d,w)-> CharoiteNextUpdateChecker.openNotificationSettings(activity));
        }
        reportBuilder.show();
    }

    @Override public void onReceive(Context context,Intent intent) {
        if(intent==null || !"com.charoitx".equals(context.getPackageName()))return;
        if(Intent.ACTION_MY_PACKAGE_REPLACED.equals(intent.getAction())) {
            reopen(context,-1,true);
            return;
        }
        if(!ACTION.equals(intent.getAction()))return;
        int session=intent.getIntExtra("session_id",-1);
        if(session<0 || intent.getIntExtra(PackageInstaller.EXTRA_SESSION_ID,session)!=session)return;
        int status=intent.getIntExtra(PackageInstaller.EXTRA_STATUS,PackageInstaller.STATUS_FAILURE);
        if(status==PackageInstaller.STATUS_PENDING_USER_ACTION){
            Intent confirmation;
            if(Build.VERSION.SDK_INT>=33)
                confirmation=intent.getParcelableExtra(Intent.EXTRA_INTENT,Intent.class);
            else
                confirmation=(Intent)intent.getParcelableExtra(Intent.EXTRA_INTENT);
            if(confirmation==null) { failed(context,session); return; }
            if(state(context).getInt("session",-1)!=session) return;
            prepareReturn(context,session);
            CharoiteNextInAppInstaller.showInstallerConfirmation(context,confirmation,session);
            return;
        }
        if(status==PackageInstaller.STATUS_SUCCESS) {
            reopen(context,session,false);
            return;
        }
        failed(context,session);
        Toast.makeText(context,
                "Android did not install the update (status "+status+"). "
                +"Your existing Charoite Next data was preserved.",
                Toast.LENGTH_LONG).show();
    }
}
