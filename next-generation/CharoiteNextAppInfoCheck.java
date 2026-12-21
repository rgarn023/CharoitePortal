package com.charoitegames.core;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Application;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.ViewTreeObserver;
import android.widget.Toast;

/** Observe only Portal's own lifecycle. Settings' location must be confirmed by the user. */
public final class CharoiteNextAppInfoCheck {
    private static final String PACKAGE="com.charoitx";
    private static final Handler MAIN=new Handler(Looper.getMainLooper());
    private static Run active;
    private static Result last;
    private static final String[] LOCATIONS={"Phone","External monitor","Did not open","Unsure"};
    private static long now(){return SystemClock.elapsedRealtime();}
    private static boolean live(Activity a){return !a.isFinishing() && !a.isDestroyed();}
    private static int screen(Activity a) {
        try {
            android.view.Display d=Build.VERSION.SDK_INT>=30?a.getDisplay():a.getWindowManager().getDefaultDisplay();
            return d!=null && d.isValid()?d.getDisplayId():-1;
        } catch(RuntimeException unavailable){return -1;}
    }

    public static void prompt(Activity owner) {
        if(!live(owner) || !PACKAGE.equals(owner.getPackageName())) return;
        if(active!=null) {
            if(active.owner==owner && active.sent) active.end("Manual finish");
            else Toast.makeText(owner,"A check is already running.",Toast.LENGTH_SHORT).show();
            return;
        }
        AlertDialog.Builder box=new AlertDialog.Builder(owner)
                .setTitle("Test App info return")
                .setMessage("This opens Android App info for Meteorite Alpha. Note which screen it opens on. Leave all settings unchanged and press Back once after three seconds. If no report appears, return here within one minute.")
                .setNegativeButton("Cancel",null)
                .setPositiveButton("Open App info",(d,w)->{
                    if(active!=null || !live(owner)) return;
                    try {
                        active=new Run(owner);
                        active.start();
                    } catch(RuntimeException unavailable) {
                        if(active!=null) active.end("Setup failed");
                        else Toast.makeText(owner,"Check unavailable. Finish any test or download first.",Toast.LENGTH_LONG).show();
                    }
                });
        if(last!=null) box.setNeutralButton("Last result",(d,w)->review(owner,last));
        box.show();
    }

    private static final class Result {
        final String details;
        final boolean returned;
        int location=-1;
        Result(String details,boolean returned){this.details=details;this.returned=returned;}
    }

    private static void review(Activity owner,Result result) {
        if(!live(owner)) return;
        if(result.location<0) {
            new AlertDialog.Builder(owner).setTitle("Where did App info open?")
                    .setItems(LOCATIONS,(d,w)->{result.location=w; review(owner,result);})
                    .setNegativeButton("Later",null).show();
            return;
        }
        String report="Meteorite Alpha · App info return · API "+Build.VERSION.SDK_INT
                +"\n"+Evidence.verdict(result.returned,result.location)
                +"\nApp info screen (user) · "+LOCATIONS[result.location]+result.details;
        new AlertDialog.Builder(owner).setTitle("App info return").setMessage(report)
                .setNegativeButton("Close",null)
                .setNeutralButton("Change answer",(d,w)->{result.location=-1;review(owner,result);})
                .setPositiveButton("Copy",(d,w)->{
                    ClipboardManager clipboard=owner.getSystemService(ClipboardManager.class);
                    if(clipboard!=null) clipboard.setPrimaryClip(ClipData.newPlainText("Portal App info",report));
                }).show();
    }

    static final class Evidence {
        final int task,display;
        boolean same=true, paused, resumed, lost, regained;
        Evidence(int t,int d){task=t;display=d;same=t>=0 && d>=0;}
        void sample(int t,int d){same &= t==task && d==display;}
        void pause(){paused=true;resumed=false;}
        void resume(){if(paused) resumed=true;}
        void focus(boolean value){
            if(!value){lost=true;regained=false;}
            else if(lost) regained=true;
        }
        boolean back(){return regained && (!paused || resumed);}
        boolean complete(boolean focused){return same && paused && resumed && lost && regained && focused;}
        static String verdict(boolean complete,int choice) {
            return complete && (choice==0 || choice==1)
                    ?"PASS · Portal resumed on the same task and display"
                    :"INCOMPLETE · check screen, focus and lifecycle";
        }
    }

    private static final class Run implements Application.ActivityLifecycleCallbacks {
        final Activity owner;
        final long origin=now();
        final Evidence state;
        final CharoiteNextInAppInstaller.TransitionDisplays displays;
        final StringBuilder events=new StringBuilder();
        final StringBuilder before=new StringBuilder();
        final Runnable launch=this::open;
        final Runnable timeout=()->end("Time limit");
        final Runnable settled=()->{
            if(active==this && stateReady()) end("Focus restored");
        };
        final ViewTreeObserver.OnWindowFocusChangeListener listener=this::onFocus;
        ViewTreeObserver tree;
        boolean sent;
        int atLaunch=-1,atReturn=-1;
        Run(Activity a){
            owner=a;
            state=new Evidence(a.getTaskId(),screen(a));
            displays=new CharoiteNextInAppInstaller.TransitionDisplays(a,origin);
        }
        void start(){
            CharoiteNextInAppInstaller.inspect(owner,null,before);
            owner.getApplication().registerActivityLifecycleCallbacks(this);
            tree=owner.getWindow().getDecorView().getViewTreeObserver();
            tree.addOnWindowFocusChangeListener(listener);
            MAIN.postDelayed(launch,1000);
            MAIN.postDelayed(timeout,60000);
        }
        boolean stateReady(){return state.back() && live(owner) && owner.hasWindowFocus();}
        void log(String label){
            int t=owner.getTaskId(),d=screen(owner);
            state.sample(t,d);
            if(events.length()<1400) events.append("\n+").append(now()-origin).append(" ms · ")
                    .append(label).append(" · task ").append(t).append(", display ").append(d);
        }
        void open(){
            if(active!=this) return;
            if(!live(owner) || !owner.hasWindowFocus()){end("Portal not focused before launch");return;}
            log("App info requested");
            atLaunch=displays.count();
            sent=true;
            try {
                owner.startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.fromParts("package",PACKAGE,null)));
            } catch(RuntimeException unavailable){sent=false;end("App info unavailable");}
        }
        void settle(){
            MAIN.removeCallbacks(settled);
            if(state.back()){
                atReturn=displays.count();
                MAIN.postDelayed(settled,1200);
            } else atReturn=-1;
        }
        void onFocus(boolean focused){
            if(!sent || active!=this) return;
            state.focus(focused);
            log(focused?"Portal focused":"Portal lost focus");
            settle();
        }
        public void onActivityPaused(Activity a){
            if(a==owner && sent){state.pause();log("Portal paused");settle();}
        }
        public void onActivityResumed(Activity a){
            if(a==owner && sent){state.resume();log("Portal resumed");settle();}
        }
        public void onActivityStarted(Activity a){if(a==owner && sent) log("Portal started");}
        public void onActivityStopped(Activity a){if(a==owner && sent) log("Portal stopped");}
        public void onActivityDestroyed(Activity a){if(a==owner) end("Original Portal closed");}
        public void onActivityCreated(Activity a,Bundle b){}
        public void onActivitySaveInstanceState(Activity a,Bundle b){}
        void end(String reason){
            if(active!=this) return;
            active=null;
            MAIN.removeCallbacks(launch);
            MAIN.removeCallbacks(timeout);
            MAIN.removeCallbacks(settled);
            owner.getApplication().unregisterActivityLifecycleCallbacks(this);
            if(tree!=null && tree.isAlive())tree.removeOnWindowFocusChangeListener(listener);
            int total=displays.count();
            String timeline=displays.stop(now());
            boolean focused=live(owner) && owner.hasWindowFocus();
            StringBuilder after=new StringBuilder();
            if(live(owner)){
                CharoiteNextInAppInstaller.inspect(owner,null,after);
                log("Portal final");
            } else after.append("Original Portal closed");
            String details="\n"+reason+"\nStart · "+before+events+"\nEnd · "+after
                    +"\nPaused / resumed / lost focus / regained / final focus · "
                    +state.paused+" / "+state.resumed+" / "+state.lost+" / "+state.regained+" / "+focused
                    +(atLaunch>=0 && atReturn>=atLaunch?"\nDisplay callbacks before / away / after · "
                    +atLaunch+" / "+(atReturn-atLaunch)+" / "+(total-atReturn):"")
                    +"\n"+timeline+"\nNo installer session.";
            last=new Result(details,sent && state.complete(focused));
            if(!sent) last.location=2;
            if(focused) review(owner,last);
        }
    }
}
