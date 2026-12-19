package com.charoitegames.core;

import android.app.Activity;
import android.app.ActivityManager;
import android.app.AlertDialog;
import android.app.ApplicationExitInfo;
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
    private static final String CHANNEL="next_update_complete";
    private static final int NOTICE=27412;

    private static SharedPreferences state(Context context) {
        return context.getSharedPreferences("next_update_return", Context.MODE_PRIVATE);
    }

    static void expect(Context context, int session, long version) {
        if(!state(context).edit().putInt("session",session).putLong("expected",version)
                .putLong("started",System.currentTimeMillis()).putLong("target",version)
                .putString("progress","verified APK").remove("callback").remove("notice")
                .remove("dispatch").remove("backup").commit())
            throw new IllegalStateException("Could not save update session");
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
    static void noteLauncher(Context context, Intent intent) {
        try {
            if(intent==null || !intent.hasExtra(RETURN_BUILD))return;
            long build=intent.getLongExtra(RETURN_BUILD,-1);
            SharedPreferences prefs=state(context);
            if(build<1 || (prefs.getLong("attempted",-1)!=build &&
                    !(intent.getBooleanExtra(NOTICE_TAP,false) && prefs.getLong("expected",-1)==build))
                    || prefs.getLong("opened",-1)==build || prefs.getLong("received",-1)==build) return;
            if(context.getPackageManager().getPackageInfo(context.getPackageName(),0).getLongVersionCode()!=build) return;
            prefs.edit().putLong("received",build)
                    .putBoolean("notice_tap",intent.getBooleanExtra(NOTICE_TAP,false)).apply();
        } catch(Exception ignored) { }
    }

    public static String returnReport(Context context,long build) {
        SharedPreferences prefs=state(context);
        String label="Update return: ";
        if(prefs.getLong("opened",-1)==build && prefs.getLong("received",-1)==build)
            return label+(prefs.getBoolean("notice_tap",false) ? "notification tap" : "automatic launch")
                    +" reached Portal";
        if(prefs.getLong("attempted",-1)==build)
            return label+(prefs.getLong("opened",-1)==build ? "Portal opened, route unconfirmed" : "requested, Portal not yet visible");
        if(prefs.getLong("opened",-1)==build)
            return label+"Portal opened without a recorded return request";
        return label+"no request recorded for this build";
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
            cancelNotice(context);
            if(prefs.getLong("opened",-1)!=installed) {
                SharedPreferences.Editor edit=prefs.edit().putLong("opened",installed);
                if(prefs.getLong("expected",-1)==installed)
                    edit.remove("session").remove("expected").remove("started")
                            .putString("progress","Portal visible before return callback");
                edit.apply();
            }
        } catch(Exception ignored) { }
    }

    private static Intent returnIntent(Context context,long build) {
        // A distinct explicit action starts boot instead of resuming a stale launcher task.
        return new Intent(context,CharoiteNextBootActivity.class)
                .setAction("com.charoitx.action.RETURN_AFTER_UPDATE")
                .putExtra(RETURN_BUILD,build)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP);
    }

    private static void prepareReturn(Context context,int session) {
        SharedPreferences prefs=state(context);
        long target=prefs.getLong("expected",-1);
        if(target<1 || prefs.getInt("session",-1)!=session) return;
        Intent backup=returnIntent(context,target);
        // An early tap during approval should not clear the active Portal.
        backup.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        boolean posted=postReturn(context,backup,true);
        prefs.edit().putString("progress","Android approval requested")
                .putString("backup",posted ? "posted" : "unavailable").commit();
    }

    static boolean canNotify(Context context) {
        try {
            NotificationManager nm=context.getSystemService(NotificationManager.class);
            if(!nm.areNotificationsEnabled()) return false;
            if(Build.VERSION.SDK_INT<26) return true;
            NotificationChannel channel=nm.getNotificationChannel(CHANNEL);
            return channel==null || channel.getImportance()!=NotificationManager.IMPORTANCE_NONE;
        } catch(RuntimeException unavailable) { return false; }
    }

    private static boolean postReturn(Context context, Intent launch, boolean pending) {
        try {
            NotificationManager notifications=context.getSystemService(NotificationManager.class);
            if(!canNotify(context))return false;
            if(Build.VERSION.SDK_INT>=26) {
                notifications.createNotificationChannel(new NotificationChannel(CHANNEL,
                        "Update complete",NotificationManager.IMPORTANCE_DEFAULT));
                if(notifications.getNotificationChannel(CHANNEL).getImportance()==NotificationManager.IMPORTANCE_NONE)
                    return false;
            }
            PendingIntent open=PendingIntent.getActivity(context,NOTICE,new Intent(launch).putExtra(NOTICE_TAP,true),
                    PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
            Notification.Builder builder=Build.VERSION.SDK_INT>=26
                    ? new Notification.Builder(context,CHANNEL) : new Notification.Builder(context);
            if(Build.VERSION.SDK_INT>=26) builder.setTimeoutAfter(pending ? 1800000L : 600000L);
            notifications.notify(NOTICE,builder.setSmallIcon(android.R.drawable.stat_sys_download_done)
                    .setContentTitle(pending ? "Meteorite Alpha update" : "Meteorite Alpha updated")
                    .setOnlyAlertOnce(true)
                    .setContentText(pending ? "After installation, tap to reopen Charoite Portal." : "Tap to reopen Charoite Portal.")
                    .setContentIntent(open).setAutoCancel(true).build());
            return true;
        } catch(Exception unavailable) { return false; }
    }

    private static void reopen(Context context, int session, boolean replaced) {
        try {
            String name=context.getPackageName();
            PackageManager manager=context.getPackageManager();
            PackageInfo info=manager.getPackageInfo(name,0);
            long installed=info.getLongVersionCode();
            long now=System.currentTimeMillis();
            SharedPreferences prefs=state(context);
            if(prefs.getLong("opened",-1)==installed || prefs.getLong("received",-1)==installed
                    || prefs.getLong("attempted",-1)==installed
                    || now-info.lastUpdateTime<0 || now-info.lastUpdateTime>120000) return;
            int pending=prefs.getInt("session",-1);
            if(pending>=0) {
                long age=now-prefs.getLong("started",0);
                if(prefs.getLong("expected",-1)!=installed || age<0 || age>1800000
                        || (!replaced && pending!=session)) return;
            } else {
                // Older builds supplied session_id but did not persist the target version.
                if(replaced) {
                    String installer=Build.VERSION.SDK_INT>=30
                            ? manager.getInstallSourceInfo(name).getInstallingPackageName()
                            : manager.getInstallerPackageName(name);
                    if(!name.equals(installer)) return;
                } else if(session<0) return;
            }
            // Both broadcasts can arrive. Consume once before requesting the normal launcher.
            if(!prefs.edit().putLong("attempted",installed).putLong("target",installed)
                    .putString("callback",replaced ? "package replaced" : "session success")
                    .putString("progress","installed").remove("expected")
                    .remove("session").remove("started").commit())return;
            Intent launch=returnIntent(context,installed);
            boolean notified=postReturn(context,launch,false);
            prefs.edit().putString("notice",notified ? "posted" : "unavailable").apply();
            try {
                context.startActivity(launch);
                prefs.edit().putString("dispatch","requested").apply();
            } catch(RuntimeException blocked) {
                prefs.edit().putString("dispatch",blocked.getClass().getSimpleName()).apply();
            }
        } catch(Exception blocked) {
            android.util.Log.w("NextUpdate","Could not reopen Meteorite Alpha",blocked);
        }
    }

    // Bound diagnostics to the main process near this package replacement.
    // Wine tests deliberately exit in a separate process and must never be counted.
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
                    default: reason="Android reason "+exit.getReason();
                }
                out.append("\n").append(delta).append(" ms  ").append(reason)
                        .append(" (status ").append(exit.getStatus()).append(")");
                if(++count==4) break;
            }
        } catch(RuntimeException unavailable) { return "History unavailable"; }
        return out.length()==0 ? "No matching exit recorded" : out.toString();
    }

    public static void showReport(Activity activity) {
        if(!"com.charoitx".equals(activity.getPackageName())) return;
        String body;
        try {
            PackageInfo info=activity.getPackageManager().getPackageInfo(activity.getPackageName(),0);
            long build=info.getLongVersionCode();
            SharedPreferences prefs=state(activity);
            body="Meteorite Alpha update • build "+build+" • API "+Build.VERSION.SDK_INT
                    +"\n"+returnReport(activity,build);
            if(prefs.getLong("target",-1)==build) {
                body+="\nInstall stage: "+prefs.getString("progress","unknown")
                    +"\nReturn callback: "+prefs.getString("callback","not recorded")
                    +"\nLaunch: "+prefs.getString("dispatch","not recorded")
                    +"\nReopen notification before / after: "+prefs.getString("backup","unknown")
                    +" / "+prefs.getString("notice","unknown");
            }
            body+="\nPortal exits relative to APK update: "+exitSummary(activity,info.lastUpdateTime);
        } catch(Exception unavailable) { body="Update history unavailable."; }
        final String report=body;
        new AlertDialog.Builder(activity).setTitle("Last update").setMessage(report)
                .setNegativeButton("Close",null).setPositiveButton("Copy report",(dialog,which)->
                    activity.getSystemService(android.content.ClipboardManager.class)
                        .setPrimaryClip(android.content.ClipData.newPlainText("Meteorite update",report))).show();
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
            prepareReturn(context,session);
            CharoiteNextInAppInstaller.showInstallerConfirmation(context,confirmation);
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
