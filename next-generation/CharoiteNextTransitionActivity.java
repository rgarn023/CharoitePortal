package com.charoitegames.core;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Application;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.ViewTreeObserver;
import android.widget.TextView;
import android.widget.Toast;

/** Explicit same-task round trip, isolated from Android installation. */
public final class CharoiteNextTransitionActivity extends Activity {
    private static Run active;
    private static String last;
    private static final Handler main=new Handler(Looper.getMainLooper());
    private final Runnable closeScreen=()->{if(!isFinishing() && !isDestroyed()) finish();};

    private static long now(){return SystemClock.elapsedRealtime();}
    private static boolean live(Activity a){return !a.isFinishing() && !a.isDestroyed();}
    private static int display(Activity a) {
        try {
            android.view.Display d=Build.VERSION.SDK_INT>=30?a.getDisplay():a.getWindowManager().getDefaultDisplay();
            return d!=null && d.isValid()?d.getDisplayId():-1;
        } catch(RuntimeException unavailable){return -1;}
    }

    public static void prompt(Activity owner) {
        if(!live(owner) || !"com.charoitx".equals(owner.getPackageName())) return;
        AlertDialog.Builder box=new AlertDialog.Builder(owner).setTitle("Test activity switch")
                .setMessage("A separate Portal screen will open and close automatically. Leave both screens untouched for six seconds. No download or installation. If interrupted, return here for Last result.")
                .setNegativeButton("Cancel",null)
                .setPositiveButton("Start check",(d,w)->{
                    if(!live(owner) || active!=null) return;
                    try {
                        active=new Run(owner);
                        active.start();
                    } catch(RuntimeException unavailable) {
                        if(active!=null) active.end("Setup interrupted");
                        Toast.makeText(owner,"Check unavailable. Finish any current test or download.",Toast.LENGTH_LONG).show();
                    }
                });
        if(last!=null) box.setNeutralButton("Last result",(d,w)->show(owner));
        box.show();
    }

    private static void show(Activity owner) {
        String report=last;
        new AlertDialog.Builder(owner).setTitle("Activity switch result").setMessage(report)
                .setPositiveButton("Close",null)
                .setNeutralButton("Copy",(d,w)->{
                    ClipboardManager clip=owner.getSystemService(ClipboardManager.class);
                    if(clip!=null) clip.setPrimaryClip(ClipData.newPlainText("Activity switch",report));
                }).show();
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        Run r=active;
        if(state!=null || r==null || !r.sent || r.child!=null ||
                getIntent().getLongExtra("run",-1)!=r.origin) { finish(); return; }
        r.child=this;
        r.log("Test created",this);
        TextView message=new TextView(this);
        message.setGravity(Gravity.CENTER);
        message.setPadding(48,48,48,48);
        message.setBackgroundColor(0xff191127);
        message.setTextColor(0xfff2eaff);
        message.setTextSize(21);
        message.setText("Portal activity test\n\nReturning automatically…\nNo installation in progress.");
        setContentView(message);
        main.postDelayed(closeScreen,2000);
    }

    @Override public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        Run r=active;
        if(r!=null && r.child==this && focused) {
            r.path.childFocus=true;
            r.log("Test focused",this);
        }
    }
    @Override protected void onDestroy() {
        main.removeCallbacks(closeScreen);
        super.onDestroy();
    }

    static final class Path {
        boolean ownerPaused,childResumed,childFocus,childPaused,ownerResumed;
        boolean sameTask=true,sameDisplay=true;
        final int task,screen;
        Path(int t,int s){task=t;screen=s;}
        void sample(int t,int s) {
            sameTask &= task>=0 && t==task;
            sameDisplay &= screen>=0 && s==screen;
        }
        void pause(boolean portal) {
            if(portal) ownerPaused=true;
            else if(childResumed) childPaused=true;
        }
        void resume(boolean portal) {
            if(portal) ownerResumed=childPaused;
            else if(ownerPaused) childResumed=true;
        }
        boolean passed(boolean focused) {
            return ownerPaused && childResumed && childFocus && childPaused && ownerResumed
                    && focused && sameTask && sameDisplay;
        }
    }

    private static final class Run implements Application.ActivityLifecycleCallbacks {
        final Activity owner;
        final long origin=now();
        final Path path;
        final StringBuilder events=new StringBuilder();
        final CharoiteNextInAppInstaller.TransitionDisplays displays;
        final Runnable launch=this::open;
        final Runnable timeout=()->end("Observation finished");
        final ViewTreeObserver.OnWindowFocusChangeListener focus;
        ViewTreeObserver tree;
        CharoiteNextTransitionActivity child;
        boolean sent;
        int atLaunch=-1,atResume=-1;
        final StringBuilder before=new StringBuilder();

        Run(Activity a) {
            owner=a;
            path=new Path(a.getTaskId(),display(a));
            focus=f->{if(sent && active==this) log(f?"Portal focused":"Portal lost focus",owner);};
            displays=new CharoiteNextInAppInstaller.TransitionDisplays(owner,origin);
        }
        void start() {
            CharoiteNextInAppInstaller.inspect(owner,null,before);
            owner.getApplication().registerActivityLifecycleCallbacks(this);
            tree=owner.getWindow().getDecorView().getViewTreeObserver();
            tree.addOnWindowFocusChangeListener(focus);
            main.postDelayed(launch,1500);
            main.postDelayed(timeout,6000);
        }
        void log(String label,Activity a) {
            int task=a.getTaskId(),screen=display(a);
            path.sample(task,screen);
            if(events.length()<1400) events.append("\n+").append(now()-origin).append(" ms · ").append(label)
                    .append(" · task ").append(task).append(", display ").append(screen);
        }
        void open() {
            if(active!=this) return;
            if(!live(owner) || !owner.hasWindowFocus()) {end("Portal unavailable before switch");return;}
            log("Portal launching test",owner);
            atLaunch=displays.count();
            sent=true;
            try {owner.startActivity(new Intent(owner,CharoiteNextTransitionActivity.class).putExtra("run",origin));}
            catch(RuntimeException blocked){end("Test launch blocked");}
        }
        public void onActivityPaused(Activity a) {
            if(!sent || (a!=owner && a!=child)) return;
            path.pause(a==owner);
            log(a==owner?"Portal paused":"Test paused",a);
        }
        public void onActivityResumed(Activity a) {
            if(!sent || (a!=owner && a!=child)) return;
            path.resume(a==owner);
            if(a==owner && atResume<0) atResume=displays.count();
            log(a==owner?"Portal resumed":"Test resumed",a);
        }
        public void onActivityStopped(Activity a){if(a==owner) log("Portal stopped",a);}
        public void onActivityStarted(Activity a){if(a==owner) log("Portal started",a);}
        public void onActivityDestroyed(Activity a){if(a==owner) end("Original Portal activity destroyed");}
        public void onActivityCreated(Activity a,Bundle b){}
        public void onActivitySaveInstanceState(Activity a,Bundle b){}

        void end(String reason) {
            if(active!=this) return;
            active=null;
            main.removeCallbacks(launch);
            main.removeCallbacks(timeout);
            owner.getApplication().unregisterActivityLifecycleCallbacks(this);
            if(tree!=null && tree.isAlive()) tree.removeOnWindowFocusChangeListener(focus);
            int total=displays.count();
            String timeline=displays.stop(now());
            if(child!=null && live(child)) child.finish();
            boolean focused=live(owner) && owner.hasWindowFocus();
            StringBuilder after=new StringBuilder();
            if(live(owner)) {
                CharoiteNextInAppInstaller.inspect(owner,null,after);
                log("Portal final",owner);
            } else after.append("Original window closed");
            last="Meteorite Alpha · activity switch · API "+Build.VERSION.SDK_INT
                    +"\n"+(path.passed(focused)?"PASS · returned to same task and display":"INCOMPLETE · "+reason)
                    +"\nStart · "+before+events+"\nEnd · "+after+"\nPortal focused="+focused
                    +(atLaunch>=0 && atResume>=atLaunch?"\nDisplay callbacks before / away / after · "
                    +atLaunch+" / "+(atResume-atLaunch)+" / "+(total-atResume):"")
                    +"\n"+timeline+"\nPortal screens only. No Android installer session.";
            if(focused) show(owner);
        }
    }
}
