package com.charoitegames.core;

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
        state(context).edit().putInt("session",session).putLong("expected",version)
                .putLong("started",System.currentTimeMillis()).commit();
    }

    static void failed(Context context, int session) {
        SharedPreferences prefs=state(context);
        if(session>=0 && prefs.getInt("session",-1)==session)
            prefs.edit().remove("session").remove("expected").remove("started").apply();
    }

    // Diagnostic only. Never use launcher extras to authorize a return or installation.
    private static final String RETURN_BUILD="com.charoitx.return_build";
    private static final String NOTICE_TAP="com.charoitx.notice_tap";
    static void noteLauncher(Context context, Intent intent) {
        try {
            if(intent==null || !intent.hasExtra(RETURN_BUILD))return;
            long build=intent.getLongExtra(RETURN_BUILD,-1);
            SharedPreferences prefs=state(context);
            if(build<1 || prefs.getLong("attempted",-1)!=build
                    || prefs.getLong("opened",-1)==build || prefs.getLong("received",-1)==build) return;
            prefs.edit().putLong("received",build)
                    .putBoolean("notice_tap",intent.getBooleanExtra(NOTICE_TAP,false)).apply();
        } catch(RuntimeException ignored) { }
    }

    public static String returnReport(Context context,long build) {
        SharedPreferences prefs=state(context);
        String label="Update return: ";
        if(prefs.getLong("attempted",-1)!=build) return label+"no request recorded for this build";
        if(prefs.getLong("received",-1)!=build || prefs.getLong("opened",-1)!=build)
            return label+"requested, launch route unconfirmed";
        return label+(prefs.getBoolean("notice_tap",false) ? "notification tap" : "automatic launch")
                +" reached Portal";
    }

    public static void portalVisible(Context context) {
        try {
            context.getSystemService(NotificationManager.class).cancel(NOTICE);
            long installed=context.getPackageManager().getPackageInfo(context.getPackageName(),0).getLongVersionCode();
            SharedPreferences prefs=state(context);
            if(prefs.getLong("opened",-1)!=installed)
                prefs.edit().putLong("opened",installed).apply();
        } catch(Exception ignored) { }
    }

    private static boolean postReturn(Context context, Intent launch) {
        try {
            NotificationManager notifications=context.getSystemService(NotificationManager.class);
            if(!notifications.areNotificationsEnabled())return false;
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
            notifications.notify(NOTICE,builder.setSmallIcon(android.R.drawable.stat_sys_download_done)
                    .setContentTitle("Meteorite Alpha updated")
                    .setContentText("Tap to reopen Charoite Portal.")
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
            if(prefs.getLong("opened",-1)==installed || prefs.getLong("attempted",-1)==installed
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
            if(!prefs.edit().putLong("attempted",installed).remove("expected")
                    .remove("session").remove("started").commit())return;
            Intent launch=Intent.makeMainActivity(new android.content.ComponentName(
                    context,CharoiteNextBootActivity.class));
            launch.putExtra(RETURN_BUILD,installed);
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
            // A restricted background launch may silently return without showing an activity.
            boolean notified=postReturn(context,launch);
            if(!notified)Toast.makeText(context,"Update installed. If Meteorite Alpha stays closed, open it from Apps.",
                    Toast.LENGTH_LONG).show();
            context.startActivity(launch);
        } catch(Exception blocked) {
            android.util.Log.w("NextUpdate","Could not reopen Meteorite Alpha",blocked);
        }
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
