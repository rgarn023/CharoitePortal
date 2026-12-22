package com.charoitegames.core;

import android.app.Activity;
import android.content.Intent;
import android.app.AlertDialog;
import android.content.pm.PackageInfo;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Experimental Next-only startup release check. Downloads only after explicit
 * Update-in-app approval and delegates staged installation to Android.
 * No Wine or prefix access. Never silently install or delete user data.
 */
public final class CharoiteNextUpdateChecker {
    private static final String PACKAGE = "com.charoitx";
    private static final String RELEASE_API =
            "https://api.github.com/repos/rgarn023/CharoitePortal/releases?per_page=30";
    private static final String RELEASE_BASE =
            "https://github.com/rgarn023/CharoitePortal/releases/download/";
    private static final String TAG_PREFIX = "charoite-next-vc";
    private static final String APK_NAME = "Charoite-Next-Android.apk";
    private static final AtomicBoolean CHECKING = new AtomicBoolean(false);
    private CharoiteNextUpdateChecker() {}

    private static final class Available {
        final long versionCode, expectedSize;
        final String versionLabel, downloadUrl, sha256;
        Available(long code, String label, String url, String digest, long size) {
            versionCode=code;versionLabel=label;downloadUrl=url;sha256=digest;
            expectedSize=size;
        }
    }

    private static long installedVersionCode(Activity activity) {
        try {
            PackageInfo p=activity.getPackageManager().getPackageInfo(
                    activity.getPackageName(),0);
            return p.getLongVersionCode();
        } catch (Exception ignored) { return -1L; }
    }

    /** No authentication, no redirects, bounded 256 KiB and 10 seconds. */
    private static JSONArray fetchPublicReleases() throws Exception {
        URL url=new URL(RELEASE_API);
        if (!"https".equals(url.getProtocol())
                || !"api.github.com".equals(url.getHost()))
            throw new SecurityException("Untrusted update endpoint");
        HttpURLConnection c=(HttpURLConnection)url.openConnection();
        try {
            c.setRequestMethod("GET");
            c.setInstanceFollowRedirects(false);
            c.setConnectTimeout(8000);
            c.setReadTimeout(10000);
            c.setRequestProperty("Accept","application/vnd.github+json");
            c.setRequestProperty("X-GitHub-Api-Version","2022-11-28");
            if (c.getResponseCode()!=200)
                throw new IllegalStateException("GitHub releases unavailable");
            ByteArrayOutputStream raw=new ByteArrayOutputStream();
            try(InputStream input=c.getInputStream()) {
                byte[] bytes=new byte[8192]; int n;
                while((n=input.read(bytes))!=-1) {
                    if(raw.size()+n>256*1024)
                        throw new SecurityException("Update metadata over size cap");
                    raw.write(bytes,0,n);
                }
            }
            return new JSONArray(raw.toString(StandardCharsets.UTF_8.name()));
        } finally {c.disconnect();}
    }

    private static Available newestNextRelease(JSONArray releases) {
        Available newest=null;
        for(int i=0;i<releases.length() && i<30;i++) {
            JSONObject r=releases.optJSONObject(i);
            if(r==null || r.optBoolean("draft",true) || r.optBoolean("prerelease",true))
                continue;
            String tag=r.optString("tag_name","");
            if(!tag.matches("charoite-next-vc[1-9][0-9]{0,8}"))continue;
            long code;
            try{code=Long.parseLong(tag.substring(TAG_PREFIX.length()));}
            catch(NumberFormatException e){continue;}
            JSONArray assets=r.optJSONArray("assets");
            if(assets==null)continue;
            for(int k=0;k<assets.length() && k<16;k++){
                JSONObject asset=assets.optJSONObject(k);
                if(asset==null || !APK_NAME.equals(asset.optString("name"))
                        || !"uploaded".equals(asset.optString("state"))
                        || asset.optLong("size",0)<1024*1024
                        || asset.optLong("size",0)>1024L*1024L*1024L)
                    continue;
                String expected=RELEASE_BASE+tag+"/"+APK_NAME;
                if(!expected.equals(asset.optString("browser_download_url","")))continue;
                String digest=asset.optString("digest","");
                if(!digest.matches("sha256:[a-f0-9]{64}"))continue;
                if(newest==null || code>newest.versionCode) {
                    String label=r.optString("name","");
                    if(label.length()>90 || !label.matches("[A-Za-z0-9 ._\\-]+"))
                        label="Charoite Portal (Meteorite Alpha) build "+code;
                    newest=new Available(code,label,expected,digest,asset.optLong("size",0));
                }
            }
        }
        return newest;
    }

    private static android.view.View showStartupProgress(Activity activity) {
        android.widget.FrameLayout content = activity.findViewById(android.R.id.content);
        android.widget.LinearLayout status = new android.widget.LinearLayout(activity);
        status.setOrientation(android.widget.LinearLayout.VERTICAL);
        float density = activity.getResources().getDisplayMetrics().density;
        int padding = Math.round(12 * density);
        status.setPadding(padding, padding, padding, padding);
        status.setBackgroundColor(0xff291c3a);
        status.setElevation(6 * density);
        android.widget.TextView label = new android.widget.TextView(activity);
        label.setText("Checking for updates…");
        label.setTextColor(android.graphics.Color.WHITE);
        label.setAccessibilityLiveRegion(android.view.View.ACCESSIBILITY_LIVE_REGION_POLITE);
        status.addView(label);
        android.widget.ProgressBar progress = new android.widget.ProgressBar(activity, null,
                android.R.attr.progressBarStyleHorizontal);
        progress.setIndeterminate(true);
        progress.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(0xffcfadff));
        status.addView(progress, new android.widget.LinearLayout.LayoutParams(
                android.view.ViewGroup.LayoutParams.MATCH_PARENT, Math.round(8 * density)));
        content.addView(status, new android.widget.FrameLayout.LayoutParams(
                android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                android.view.ViewGroup.LayoutParams.WRAP_CONTENT, android.view.Gravity.TOP));
        return status;
    }

    private static void check(Activity activity, boolean manual) {
        if(!PACKAGE.equals(activity.getPackageName()) || !CHECKING.compareAndSet(false,true))
            return;
        long installed=installedVersionCode(activity);
        if(installed<1){CHECKING.set(false);return;}
        android.view.View progress = manual ? null : showStartupProgress(activity);
        new Thread(() -> {
            Available newest=null;
            boolean failed=false;
            try {newest=newestNextRelease(fetchPublicReleases());}
            catch(Exception ignored) {failed=true;}
            final Available result=newest;
            final boolean error=failed;
            new Handler(Looper.getMainLooper()).post(() -> {
                CHECKING.set(false);
                if (progress != null && progress.getParent() instanceof android.view.ViewGroup)
                    ((android.view.ViewGroup) progress.getParent()).removeView(progress);
                if(activity.isFinishing() || activity.isDestroyed())return;
                if(result!=null && result.versionCode>installed) {
                    if(!CharoiteNextInAppInstaller.inspect(activity,null,null)) {
                        if(manual) showDisplayCheck(activity);
                        else Toast.makeText(activity,"Update available. Exit DeX and disconnect displays before updating on the phone.",Toast.LENGTH_LONG).show();
                        return;
                    }
                    boolean notifications=CharoiteNextInstallStatusReceiver.canNotify(activity);
                    AlertDialog.Builder prompt=new AlertDialog.Builder(activity)
                        .setTitle("Charoite Portal (Meteorite Alpha) update available")
                        .setMessage(result.versionLabel+" (build "+result.versionCode+")\n"
                            +"Installed build: "+installed+"\n\n"
                            +"Keep DeX off and external displays disconnected until installation finishes. "
                            +"Download the APK inside Charoite Portal (Meteorite Alpha) and ask Android to install "
                            +"the verified update? No browser or file manager is needed. "
                            +"Android will ask for approval and close the old build. Meteorite Alpha will try to reopen. "
                            +(notifications ? "If it stays closed, tap the update notification or select Meteorite Alpha in Recent apps. "
                                : "Notifications are off. You can enable them for a reopen shortcut or open from Recent apps or Apps. ")
                            +"Install OVER the existing com.charoitx app; never uninstall, "
                            +"clear storage or touch stable Portal or Wine prefixes.\n\n"
                            +"Release checksum: "+result.sha256)
                        .setNegativeButton("Later",null)
                        .setPositiveButton("Update in app",null);
                    if(!notifications && android.os.Build.VERSION.SDK_INT>=26)
                        prompt.setNeutralButton("Notifications",(d,w)-> showShortcut(activity));
                    CharoiteNextInAppInstaller.UpdateWindow ui=
                            new CharoiteNextInAppInstaller.UpdateWindow(activity,prompt);
                    ui.show(()->CharoiteNextInAppInstaller.updateWithConsent(
                            activity,result.downloadUrl,result.expectedSize,result.sha256,result.versionCode,ui));
                } else if(manual) {
                    String message=error ? "Could not check GitHub releases. Try again later."
                        : result==null ? "No signed Charoite Portal (Meteorite Alpha) APK releases available yet."
                        : "Up to date. Installed build "+installed
                            +" is at least as recent as published build "+result.versionCode+".";
                    new AlertDialog.Builder(activity)
                        .setTitle("Charoite Portal (Meteorite Alpha) updates")
                        .setMessage(message)
                        .setPositiveButton("Close",null).show();
                }
            });
        },"CharoiteNextPublicGitHubUpdateCheck").start();
    }

    private static String displaySnapshot(Activity activity) {
        StringBuilder details=new StringBuilder();
        boolean phone=CharoiteNextInAppInstaller.inspect(activity,null,details);
        return "Meteorite Alpha "+installedVersionCode(activity)+" · API "+android.os.Build.VERSION.SDK_INT
                +"\n"+(phone?"Phone display detected":"Updates paused")
                +"\n"+details
                +"\n\nThis check does not start an update. Keep DeX off, disconnect external displays "
                +"and use Portal full screen on the phone for installation. If DeX is active despite a phone result, do not update.";
    }

    public static void showDisplayCheck(Activity activity) {
        if(!PACKAGE.equals(activity.getPackageName()) || activity.isFinishing() || activity.isDestroyed()) return;
        final String[] snapshot={displaySnapshot(activity)};
        AlertDialog dialog=new AlertDialog.Builder(activity)
                .setTitle("DeX display check")
                .setMessage(snapshot[0])
                .setPositiveButton("Close",null)
                .setNegativeButton("Refresh",null)
                .setNeutralButton("Copy",(d,w)->{
                    android.content.ClipboardManager clip=activity.getSystemService(android.content.ClipboardManager.class);
                    if(clip!=null) clip.setPrimaryClip(android.content.ClipData.newPlainText("Portal display check",snapshot[0]));
                }).show();
        dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setOnClickListener(v->{
            snapshot[0]=displaySnapshot(activity);
            dialog.setMessage(snapshot[0]);
        });
    }

    static void openNotificationSettings(Activity activity) {
        try {
            Intent settings=new Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE,activity.getPackageName());
            if ("update channel off".equals(CharoiteNextInstallStatusReceiver.notificationState(activity)))
                settings.setAction(android.provider.Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                        .putExtra(android.provider.Settings.EXTRA_CHANNEL_ID,CharoiteNextInstallStatusReceiver.CHANNEL);
            activity.startActivity(settings);
        } catch(RuntimeException unavailable) {
            Toast.makeText(activity,"Open Settings → Apps → Meteorite Alpha → Notifications.",Toast.LENGTH_LONG).show();
        }
    }

    public static void showShortcut(Activity activity) {
        if(!PACKAGE.equals(activity.getPackageName())) return;
        String state=CharoiteNextInstallStatusReceiver.notificationState(activity);
        AlertDialog.Builder dialog=new AlertDialog.Builder(activity)
                .setTitle("Update reopen shortcut")
                .setMessage("Notifications: "+state+".\n\nIf Android leaves you on Home after installation, "
                        +"tap the update notification or select Meteorite Alpha in Recent apps or Apps. "
                        +"Notifications are optional. Enabling them does not guarantee automatic launch.")
                .setNegativeButton("Close",null)
                .setNeutralButton("Settings",(d,w)->
                        openNotificationSettings(activity));
        if(android.os.Build.VERSION.SDK_INT>=33 && "notifications not allowed".equals(state)) {
            dialog.setPositiveButton("Allow notifications",(d,w)-> {
                try {
                    activity.requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"},27414);
                } catch(RuntimeException unavailable) {
                    Toast.makeText(activity,"Use Settings to allow notifications.",Toast.LENGTH_LONG).show();
                }
            });
        } else if(android.os.Build.VERSION.SDK_INT>=26 && "available".equals(state)) {
            dialog.setPositiveButton("Send test",(d,w)-> CharoiteNextInstallStatusReceiver.testShortcut(activity));
        }
        dialog.show();
    }

    /** Called once when Portal Activity is created, not on tab switch or resume. */
    public static void checkOnLaunch(Activity activity){check(activity,false);}
    public static void checkNow(Activity activity){check(activity,true);}
}
