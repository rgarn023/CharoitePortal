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
        String[] labels=new String[Mode.values().length];
        for(Mode mode:Mode.values()) labels[mode.ordinal()]=mode.label;
        AlertDialog.Builder box=new AlertDialog.Builder(a).setTitle("Test DeX to phone")
                .setItems(labels,(d,index)->instructions(a,Mode.values()[index]))
                .setNegativeButton("Close",null);
        if(last!=null) box.setNeutralButton("Last result",(d,w)->show(a));
        box.show();
    }
    private static void instructions(Activity a,Mode mode) {
        new AlertDialog.Builder(a).setTitle(mode.label)
                .setMessage("Start on the monitor with the phone awake and unlocked. "+mode.guide
                        +" Leave both screens alone until Check Portal response appears on the monitor, then click it. No installation.")
                .setNegativeButton("Back",(d,w)->prompt(a))
                .setPositiveButton("Start test",(dialog,which)->{
                    if(active!=null || !ready(a,screen(a))) {
                        Toast.makeText(a,"Use Portal on the monitor with the phone awake and unlocked. Finish any other test first.",Toast.LENGTH_LONG).show();
                        return;
                    }
                    try {
                        active=new Run(a,mode);
                        last=null;
                        main.postDelayed(active.launch,500);
                        main.postDelayed(active.timeout,20500);
                    } catch(RuntimeException unavailable) {
                        Toast.makeText(a,"Test unavailable while another check or update is running.",Toast.LENGTH_LONG).show();
                    }
                }).show();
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
        boolean focused,closed,changed;
        Mode observed;
        boolean completed(Mode planned,Mode event,boolean onPhone,boolean validSignal) {
            if(observed!=null || event==null || event!=planned || !onPhone || !validSignal
                    || !focused || changed || closed || !validTarget(destination,childTask)) return false;
            observed=event;
            return true;
        }
        Evidence(int s,int t){source=s;ownerTask=t;}
        boolean validTarget(int s,int t) {
            return source>0 && ownerTask>=0 && s==0 && t>=0 && t!=ownerTask;
        }
        boolean recovered(int end,int task,long click,boolean available) {
            return routed(end,task) && click>=0 && available;
        }
        boolean routed(int end,int task) {
            return validTarget(destination,childTask) && focused && observed!=null && closed && !changed
                    && end==source && task==ownerTask;
        }
    }

    enum Mode {
        SETTINGS("Android App info","Tap Open App info on the phone. Note which display shows Android Settings. Change nothing. Press Back once, then report the display on the phone."),
        CANCEL("Cancel","Tap Cancel test on the phone."),
        TIMEOUT("Timeout","Leave the test screen untouched for 8 seconds until it closes."),
        INTERRUPT("Interrupt","When the phone test appears, go Home on the phone. Do not use Back."),
        CONFIRM("Confirm","Tap Confirm on phone.");
        final String label,guide;
        Mode(String label,String guide){this.label=label;this.guide=guide;}
    }

    static final class SettingsTrip {
        long requested=-1,paused=-1,resumed=-1;
        boolean stopped;
        int location=-1;
        void pause(long now){if(requested>=0 && paused<0)paused=now;}
        void resume(long now){if(paused>=requested && paused>=0 && resumed<0)resumed=now;}
        boolean returned(){return requested>=0 && paused>=requested && resumed>=paused;}
        boolean phone(){return location==0 && returned();}
        String summary(){
            return "\nAndroid App info (user) · "+(location==0?"phone":location==1?"monitor":location==2?"unsure":"not reported")
                +"\nPhone activity paused / stopped / resumed · "+(paused>=0)+" / "+stopped+" / "+(resumed>=0)
                +(returned()?"\nRequest to pause / away · "+(paused-requested)+" ms / "+(resumed-paused)+" ms":"");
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
                    +"\nFirst loss / regain / Portal input after phone event · "+time(loss)+" / "+time(gain)+" / "+time(input)
                    +"\nMonitor prompt / click · "+time(prompt)+" / "+time(click);
        }
    }

    public static void portalInput(Activity a) {
        Run r=active;
        if(r!=null && a==r.owner && r.eventAt>=0) r.window.interaction(r.elapsed());
    }
    public static void portalFocus(Activity a,boolean focused) {
        Run r=active;
        if(r!=null && a==r.owner && r.eventAt>=0) r.window.sample(r.elapsed(),focused);
    }

    private static final class Run {
        final Activity owner;
        final Evidence proof;
        final Mode mode;
        long phoneFocus=-1;
        long phoneClosed=-1;
        final long start=SystemClock.elapsedRealtime();
        final CharoiteNextInAppInstaller.TransitionDisplays monitor;
        CharoiteNextPhoneRouteActivity child;
        boolean sent,ending;
        String outcome;
        final SettingsTrip trip=new SettingsTrip();
        final StringBuilder checks=new StringBuilder();
        boolean sampledReturn;
        void checkBlock(Activity host,String phase){
            StringBuilder details=new StringBuilder();
            boolean allowed=CharoiteNextInAppInstaller.inspect(host,null,details);
            checks.append("\nUpdate guard · ").append(phase).append(allowed?" · WOULD ALLOW · ":" · BLOCKED · ").append(details);
        }
        final Focus window=new Focus();
        long eventAt=-1;
        Button response;
        final Runnable ask=this::ask;
        final Runnable done=this::report;
        long elapsed(){return SystemClock.elapsedRealtime()-eventAt;}
        boolean original(){
            return live(owner) && screen(owner)==proof.source && owner.getTaskId()==proof.ownerTask;
        }
        final Runnable launch=this::open;
        final Runnable timeout=()->end("Timed out");
        final Runnable expire=()->{
            if(active!=this || ending) return;
            complete(Mode.TIMEOUT, live(child) && child.hasWindowFocus()
                    && phoneFocus>=0 && SystemClock.elapsedRealtime()-phoneFocus>=8000);
        };
        Run(Activity a,Mode mode) {
            this.mode=mode;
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
        void complete(Mode event,boolean validSignal) {
            if(active!=this || ending) return;
            boolean target=live(child) && screen(child)==Display.DEFAULT_DISPLAY
                    && child.getTaskId()==proof.childTask && original() && ready(owner,proof.source);
            boolean accepted=proof.completed(mode,event,target,validSignal);
            end(accepted?"Check screen closure and original task":"Unexpected action or interrupted route");
        }
        void end(String reason) {
            if(active!=this || ending) return;
            ending=true;
            outcome=reason;
            main.removeCallbacks(launch);
            main.removeCallbacks(timeout);
            main.removeCallbacks(expire);
            if(proof.observed!=null) {
                eventAt=SystemClock.elapsedRealtime();
                window.begin(live(owner) && owner.hasWindowFocus());
            }
            if(live(child)) child.finish();
            if(proof.observed!=null) {
                if(mode==Mode.CONFIRM) main.postDelayed(ask,10000);
                else main.postDelayed(ask,3000);
                main.postDelayed(done,mode==Mode.CONFIRM?25000:18000);
            } else main.postDelayed(done,1500);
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
            boolean pass=proof.routed(end,task) && (mode!=Mode.SETTINGS || trip.phone());
            boolean recovered=pass && proof.recovered(end,task,window.click,available);
            String result= !pass?outcome:window.click<0?"No monitor click recorded": "Display unavailable";
            if(mode==Mode.SETTINGS && trip.location>=0 && !trip.phone()){
                outcome="Android App info on phone unconfirmed";result=outcome;
            }
            if(eventAt>=0) window.sample(elapsed(),focus);
            if(mode==Mode.SETTINGS && live(owner))checkBlock(owner,"monitor at finish");
            last="Meteorite Alpha · DeX to phone · API "+Build.VERSION.SDK_INT
                    +"\nScenario · "+mode.label+(mode==Mode.SETTINGS?trip.summary():"")+checks
                    +"\nRecovery · "+(recovered?"PASS · original Portal received the monitor click":"INCOMPLETE · "+result)
                    +"\nRouting · "+(pass?"PASS · phone closed, original Portal task and display":"INCOMPLETE · "+outcome)
                    +"\nObserved · "+(proof.observed==null?"none":proof.observed==Mode.INTERRUPT?"phone activity stopped":proof.observed.label)
                    +"\nPhone focus to event / event to close · "
                    +(eventAt>=0 && phoneFocus>=0?(eventAt-phoneFocus)+" ms":"unknown")+" / "
                    +(eventAt>=0 && phoneClosed>=eventAt?(phoneClosed-eventAt)+" ms":"unknown")
                    +(eventAt>=0?window.summary():"")
                    +"\nPortal response · "+(window.click>=0?"click received":window.prompt>=0?"no click observed":"not tested")
                    +"\nDisplay (Portal / test / final) · "+proof.source+" / "+proof.destination+" / "+end
                    +"\nTask (Portal / test / final) · "+proof.ownerTask+" / "+proof.childTask+" / "+task
                    +"\nPhone focused / closed · "+proof.focused+" / "+proof.closed
                    +"\nPortal focused / displays ready · "+focus+" / "+available
                    +"\n"+events+"\nNo installation requested. Real updates remain paused in DeX.";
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
        title.setText("Charoite Portal\nDeX test · "+r.mode.label+"\n\n"+r.mode.guide
                +"\n\nNo update will be installed. Wait for the monitor button.\n");
        view.addView(title);
        if(r.mode==Mode.SETTINGS) {
            Button open=new Button(this);
            open.setText("Open App info");
            open.setOnClickListener(v->{
                if(active!=r || r.ending || r.trip.requested>=0 || !hasWindowFocus())return;
                if(!ready(r.owner,r.proof.source) || !r.original() || screen(this)!=Display.DEFAULT_DISPLAY
                        || getTaskId()!=r.proof.childTask){r.end("Route changed");return;}
                open.setEnabled(false);
                r.checkBlock(r.owner,"monitor before Settings");
                r.checkBlock(this,"phone before Settings");
                r.trip.requested=SystemClock.elapsedRealtime();
                main.removeCallbacks(r.timeout);
                main.postDelayed(r.timeout,60000);
                try {
                    Intent info=new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            android.net.Uri.fromParts("package","com.charoitx",null));
                    startActivity(info,ActivityOptions.makeBasic().setLaunchDisplayId(Display.DEFAULT_DISPLAY).toBundle());
                } catch(RuntimeException denied){r.end("Android App info unavailable");}
            });
            view.addView(open);
            answers=new LinearLayout(this);
            answers.setOrientation(LinearLayout.VERTICAL);
            answers.setVisibility(android.view.View.GONE);
            String[] options={"App info appeared on phone","App info appeared on monitor","Unsure"};
            for(int i=0;i<options.length;i++){
                final int location=i;
                Button answer=new Button(this);
                answer.setText(options[i]);
                answer.setOnClickListener(v->{
                    if(active!=r || r.ending || !r.trip.returned() || !hasWindowFocus())return;
                    r.trip.location=location;
                    r.complete(Mode.SETTINGS,true);
                });
                answers.addView(answer);
            }
            view.addView(answers);
            settingsTitle=title;
            settingsButton=open;
        }
        if(r.mode==Mode.CANCEL || r.mode==Mode.CONFIRM) {
            Button action=new Button(this);
            action.setText(r.mode==Mode.CANCEL?"Cancel test":"Confirm on phone");
            action.setOnClickListener(v->r.complete(r.mode,hasWindowFocus()));
            view.addView(action);
        }
        setContentView(view);
    }
    @Override public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        Run r=active;
        if(r!=null && r.child==this && !r.ending && !focused && r.proof.focused && r.mode==Mode.TIMEOUT)
            r.end("Phone focus lost before timeout");
        if(r!=null && r.child==this && focused) {
            if(screen(this)!=Display.DEFAULT_DISPLAY) {
                r.proof.changed=true;
                r.end("Test moved off phone");
            } else if(!r.proof.focused && !r.ending) {
                r.proof.focused=true;
                r.phoneFocus=SystemClock.elapsedRealtime();
                if(r.mode==Mode.TIMEOUT) {
                    main.removeCallbacks(r.timeout);
                    main.postDelayed(r.expire,8000);
                }
            }
        }
    }
    private LinearLayout answers;
    private TextView settingsTitle;
    private Button settingsButton;
    @Override protected void onPause() {
        Run r=active;
        if(r!=null && r.child==this && !r.ending && r.mode==Mode.SETTINGS)
            r.trip.pause(SystemClock.elapsedRealtime());
        super.onPause();
    }
    @Override protected void onResume() {
        super.onResume();
        Run r=active;
        if(r==null || r.child!=this || r.ending || r.mode!=Mode.SETTINGS)return;
        r.trip.resume(SystemClock.elapsedRealtime());
        if(r.trip.returned() && answers!=null) {
            if(!r.sampledReturn){
                r.sampledReturn=true;
                r.checkBlock(this,"phone after Settings");
                if(live(r.owner))r.checkBlock(r.owner,"monitor after Settings");
            }
            settingsTitle.setText("Where did Android App info appear?");
            settingsButton.setVisibility(android.view.View.GONE);
            answers.setVisibility(android.view.View.VISIBLE);
        }
    }
    @Override protected void onStop() {
        super.onStop();
        Run r=active;
        if(r!=null && r.child==this && !r.ending) {
            if(r.mode==Mode.SETTINGS && r.trip.paused>=0 && !isFinishing() && !isChangingConfigurations()){
                r.trip.stopped=true;
                return;
            }
            if(r.mode==Mode.INTERRUPT && !isFinishing() && !isChangingConfigurations()) {
                // A stop is evidence of backgrounding, not proof of a specific system gesture.
                main.post(()->r.complete(Mode.INTERRUPT,!isFinishing() && !isDestroyed()));
            } else r.end("Phone test stopped before the requested action");
        }
    }
    @Override protected void onDestroy() {
        Run r=active;
        if(r!=null && r.child==this) {
            r.phoneClosed=SystemClock.elapsedRealtime();
            r.proof.closed=true;
            r.end("Phone screen closed before the requested action");
        }
        super.onDestroy();
    }
}
