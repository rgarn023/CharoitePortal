package com.charoitegames.core;

import android.app.Activity;
import android.app.ActivityOptions;
import android.app.AlertDialog;
import android.app.KeyguardManager;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.hardware.display.DisplayManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Display;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

/** A private, temporary phone task. No update payload or system confirmation. */
public final class CharoiteNextPhoneRouteActivity extends Activity {
    private static final Handler main=new Handler(Looper.getMainLooper());
    private static Run active;
    private static String last;

    private static boolean live(Activity a) {
        return a!=null && !a.isFinishing() && !a.isDestroyed();
    }
    private static int screen(Activity a) {
        try {
            Display d=Build.VERSION.SDK_INT>=30?a.getDisplay():a.getWindowManager().getDefaultDisplay();
            return d!=null && d.isValid()?d.getDisplayId():-1;
        } catch(RuntimeException unavailable) { return -1; }
    }
    private static boolean ready(Activity a,int source) {
        try {
            if(Build.VERSION.SDK_INT<30 || source<=0 || !live(a) || screen(a)!=source) return false;
            KeyguardManager key=a.getSystemService(KeyguardManager.class);
            DisplayManager dm=a.getSystemService(DisplayManager.class);
            Display phone=dm.getDisplay(Display.DEFAULT_DISPLAY);
            return key!=null && !key.isKeyguardLocked() && phone!=null && phone.isValid()
                    && phone.getState()==Display.STATE_ON && dm.getDisplay(source)!=null;
        } catch(RuntimeException unavailable) { return false; }
    }
    public static void prompt(Activity a) {
        if(!live(a) || !"com.charoitx".equals(a.getPackageName())) return;
        if(active!=null) {
            Toast.makeText(a,"Test running. Wait for the monitor button or the result.",Toast.LENGTH_SHORT).show();
            return;
        }
        AlertDialog.Builder box=new AlertDialog.Builder(a).setTitle("Test DeX to phone")
                .setMessage("Start on the external monitor. Keep the phone awake and unlocked. Tap Confirm on phone within 20 seconds. Then leave both screens alone for 10 seconds. Click Check Portal response on the monitor when it appears. No installation. If the result does not appear, return here for Last result.")
                .setNegativeButton("Cancel",null)
                .setPositiveButton("Start test",(dialog,which)->{
                    if(active!=null || !ready(a,screen(a))) {
                        Toast.makeText(a,"Use Portal on the monitor with the phone awake and unlocked. Finish any other test first.",Toast.LENGTH_LONG).show();
                        return;
                    }
                    try {
                        active=new Run(a);
                        last=null;
                        main.postDelayed(active.launch,500);
                        main.postDelayed(active.timeout,20500);
                    } catch(RuntimeException unavailable) {
                        Toast.makeText(a,"Test unavailable while another check or update is running.",Toast.LENGTH_LONG).show();
                    }
                });
        if(last!=null) box.setNeutralButton("Last result",(d,w)->show(a));
        box.show();
    }
    private static void show(Activity a) {
        String report=last;
        new AlertDialog.Builder(a).setTitle("DeX to phone result").setMessage(report)
                .setPositiveButton("Close",null)
                .setNeutralButton("Copy",(d,w)->{
                    ClipboardManager clip=a.getSystemService(ClipboardManager.class);
                    if(clip!=null) clip.setPrimaryClip(ClipData.newPlainText("Phone route",report));
                }).show();
    }

    static final class Evidence {
        final int source,ownerTask;
        int destination=-1,childTask=-1;
        boolean focused,tapped,closed,changed;
        Evidence(int s,int t){source=s;ownerTask=t;}
        boolean validTarget(int s,int t) {
            return source>0 && ownerTask>=0 && s==0 && t>=0 && t!=ownerTask;
        }
        boolean routed(int end,int task) {
            return validTarget(destination,childTask) && focused && tapped && closed && !changed
                    && end==source && task==ownerTask;
        }
    }

    // Relative times only. No event contents, input device IDs or coordinates.
    static final class Focus {
        long loss=-1,gain=-1,input=-1,prompt=-1,click=-1;
        boolean initial,passiveEnd,earlyInput;
        String before;
        void begin(boolean hasFocus) {
            initial=hasFocus;
            sample(0,hasFocus);
        }
        void sample(long ms,boolean hasFocus) {
            if(!hasFocus && loss<0) loss=ms;
            if(hasFocus && loss>=0 && gain<0) gain=ms;
        }
        void interaction(long ms) {
            if(input<0) input=ms;
            if(prompt<0) earlyInput=true;
        }
        void finishWait(long ms,boolean hasFocus) {
            sample(ms,hasFocus);
            passiveEnd=hasFocus;
            prompt=ms;
            before=passive();
        }
        String passive() {
            if(before!=null) return before;
            if(prompt<0) return "observation interrupted";
            if(earlyInput) return "Portal input during wait, cause uncertain";
            if(!passiveEnd) return gain>=0 && gain<=prompt?"focus returned briefly":"unfocused at end of wait";
            if(initial && loss<0) return "focus retained during wait";
            return "focus observed before prompt, no Portal input recorded";
        }
        static String time(long ms) {return ms<0?"none":"+"+ms+" ms";}
        String summary() {
            return "\nFocus before prompt · "+passive()
                    +"\nFocused at confirmation / end of wait · "+initial+" / "+(prompt<0?"unknown":String.valueOf(passiveEnd))
                    +"\nFirst loss / regain / Portal input after confirmation · "+time(loss)+" / "+time(gain)+" / "+time(input)
                    +"\nMonitor prompt / click · "+time(prompt)+" / "+time(click);
        }
    }

    public static void portalInput(Activity a) {
        Run r=active;
        if(r!=null && a==r.owner && r.confirmed>=0) r.window.interaction(r.elapsed());
    }
    public static void portalFocus(Activity a,boolean focused) {
        Run r=active;
        if(r!=null && a==r.owner && r.confirmed>=0) r.window.sample(r.elapsed(),focused);
    }

    private static final class Run {
        final Activity owner;
        final Evidence proof;
        final long start=SystemClock.elapsedRealtime();
        final CharoiteNextInAppInstaller.TransitionDisplays monitor;
        CharoiteNextPhoneRouteActivity child;
        boolean sent,ending;
        String outcome;
        final Focus window=new Focus();
        long confirmed=-1;
        Button response;
        final Runnable ask=this::ask;
        final Runnable done=this::report;
        long elapsed(){return SystemClock.elapsedRealtime()-confirmed;}
        boolean original(){
            return live(owner) && screen(owner)==proof.source && owner.getTaskId()==proof.ownerTask;
        }
        final Runnable launch=this::open;
        final Runnable timeout=()->end("Timed out");
        Run(Activity a) {
            owner=a;
            proof=new Evidence(screen(a),a.getTaskId());
            monitor=new CharoiteNextInAppInstaller.TransitionDisplays(a,start);
        }
        void open() {
            if(active!=this || ending) return;
            if(!ready(owner,proof.source) || !owner.hasWindowFocus() || owner.getTaskId()!=proof.ownerTask) {
                end("Source changed or phone unavailable"); return;
            }
            try {
                Intent test=new Intent(owner,CharoiteNextPhoneRouteActivity.class)
                        .putExtra("run",start)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_MULTIPLE_TASK);
                ActivityOptions options=ActivityOptions.makeBasic().setLaunchDisplayId(Display.DEFAULT_DISPLAY);
                sent=true;
                owner.startActivity(test,options.toBundle());
            } catch(RuntimeException denied) { end("Display launch denied"); }
        }
        void end(String reason) {
            if(active!=this || ending) return;
            ending=true;
            outcome=reason;
            main.removeCallbacks(launch);
            main.removeCallbacks(timeout);
            if(proof.tapped) {
                confirmed=SystemClock.elapsedRealtime();
                window.begin(live(owner) && owner.hasWindowFocus());
            }
            if(live(child)) child.finish();
            if(proof.tapped) main.postDelayed(ask,10000);
            main.postDelayed(done,proof.tapped?25000:1500);
        }
        void ask() {
            if(active!=this) return;
            if(!original() || !proof.closed) {
                outcome="Portal changed or phone screen did not close";
                report();
                return;
            }
            window.finishWait(elapsed(),owner.hasWindowFocus());
            try {
                FrameLayout decor=(FrameLayout)owner.getWindow().getDecorView();
                response=new Button(owner);
                response.setAllCaps(false);
                response.setText("Check Portal response");
                response.setFocusable(false);
                response.setOnClickListener(v->{
                    if(active!=this || window.click>=0 || !original()) return;
                    long ms=elapsed();
                    window.interaction(ms);
                    window.click=ms;
                    response.setEnabled(false);
                    main.removeCallbacks(done);
                    main.postDelayed(done,600);
                });
                FrameLayout.LayoutParams params=new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,ViewGroup.LayoutParams.WRAP_CONTENT,Gravity.CENTER);
                decor.addView(response,params);
            } catch(RuntimeException unavailable) {
                window.prompt=-1;
                outcome="Monitor prompt unavailable";
                report();
            }
        }
        void report() {
            if(active!=this) return;
            active=null;
            main.removeCallbacks(ask);
            main.removeCallbacks(done);
            if(response!=null && response.getParent() instanceof ViewGroup)
                ((ViewGroup)response.getParent()).removeView(response);
            long now=SystemClock.elapsedRealtime();
            String events=monitor.stop(now);
            int end=live(owner)?screen(owner):-1;
            int task=live(owner)?owner.getTaskId():-1;
            boolean focus=live(owner) && owner.hasWindowFocus();
            boolean available=ready(owner,proof.source);
            boolean pass=proof.routed(end,task);
            if(confirmed>=0) window.sample(elapsed(),focus);
            last="Meteorite Alpha · DeX to phone · API "+Build.VERSION.SDK_INT
                    +"\nRouting · "+(pass?"PASS · phone confirmed and closed, original Portal task and display":"INCOMPLETE · "+outcome)
                    +(confirmed>=0?window.summary():"")
                    +"\nPortal response · "+(window.click>=0?"click received":window.prompt>=0?"no click observed":"not tested")
                    +"\nDisplay (Portal / test / final) · "+proof.source+" / "+proof.destination+" / "+end
                    +"\nTask (Portal / test / final) · "+proof.ownerTask+" / "+proof.childTask+" / "+task
                    +"\nPhone focused / confirmed / closed · "+proof.focused+" / "+proof.tapped+" / "+proof.closed
                    +"\nPortal focused / displays ready · "+focus+" / "+available
                    +"\n"+events+"\nPortal screens only. Real updates remain paused in DeX.";
            if(focus) show(owner);
        }
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        Run r=active;
        if(state!=null || r==null || !r.sent || r.ending || r.child!=null
                || getIntent().getLongExtra("run",-1)!=r.start) { finish(); return; }
        r.child=this;
        r.proof.destination=screen(this);
        r.proof.childTask=getTaskId();
        if(!r.proof.validTarget(r.proof.destination,r.proof.childTask)) {
            r.end("Test did not reach a separate phone task"); return;
        }
        LinearLayout view=new LinearLayout(this);
        view.setOrientation(LinearLayout.VERTICAL);
        view.setGravity(Gravity.CENTER);
        view.setPadding(48,48,48,48);
        view.setBackgroundColor(0xff191127);
        TextView title=new TextView(this);
        title.setTextColor(0xfff2eaff);
        title.setGravity(Gravity.CENTER);
        title.setTextSize(22);
        title.setText("Charoite Portal\nDeX to phone test\n\nNo update will be installed. After confirming, wait for the monitor button.\n");
        view.addView(title);
        Button confirm=new Button(this);
        confirm.setText("Confirm on phone");
        confirm.setOnClickListener(v->{
            if(active!=r || r.ending) return;
            if(!hasWindowFocus() || screen(this)!=Display.DEFAULT_DISPLAY || getTaskId()!=r.proof.childTask
                    || !ready(r.owner,r.proof.source)) { r.end("Display or focus changed"); return; }
            r.proof.tapped=true;
            r.end("Check phone closure and original Portal task and display");
        });
        view.addView(confirm);
        setContentView(view);
    }
    @Override public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        Run r=active;
        if(r!=null && r.child==this && focused) {
            if(screen(this)!=Display.DEFAULT_DISPLAY) {
                r.proof.changed=true;
                r.end("Test moved off phone");
            } else r.proof.focused=true;
        }
    }
    @Override protected void onDestroy() {
        Run r=active;
        if(r!=null && r.child==this) {
            r.proof.closed=true;
            r.end("Phone screen closed without confirmation");
        }
        super.onDestroy();
    }
}
