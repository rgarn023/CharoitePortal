package org.winehq.wine;

import android.app.Activity;
import android.app.ActivityManager;
import android.app.ApplicationExitInfo;
import android.os.Build;
import android.os.Bundle;
import android.content.Context;
import android.content.Intent;
import android.app.AlertDialog;
import android.util.AtomicFile;
import android.widget.LinearLayout;
import android.widget.FrameLayout;
import android.graphics.Bitmap;
import android.graphics.SurfaceTexture;
import android.view.Surface;
import android.view.TextureView;
import android.util.SparseArray;
import android.widget.Button;
import android.widget.TextView;

import androidx.annotation.Keep;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.File;
import java.io.IOException;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.io.InputStream;
import java.nio.file.Files;

// Wine looks up the class and method by their original JNI names.
@Keep
public final class WineActivity extends Activity {
    // ntdll registers this exact method during JNI_OnLoad.
    @Keep
    private native String wine_init(String[] command, String[] environment);

    private native void wine_desktop_changed(int width, int height);
    private native void wine_config_changed(int dpi);
    private native void wine_surface_changed(int hwnd, Surface surface, boolean opengl);
    private native boolean wine_motion_event(int hwnd, int action, int x, int y, int state, int vscroll);
    private native boolean wine_keyboard_event(int hwnd, int action, int keycode, int state);

    private static final int WS_VISIBLE = 0x10000000;
    private final SparseArray<TextureView> windows = new SparseArray<>();
    private FrameLayout desktop;
    private int desktopHwnd;
    // Only a posted Android frame (not a Win32 screen-DC readback) can prove presentation.
    private boolean presentedPurpleWindow;
    private boolean presentedTeal;
    private boolean presentedResize;
    private static final int ANIMATION_FRAMES = 6;
    private int animationFrames;
    private boolean reportedResponseSample;
    private int inputWindow;
    private boolean inputHeld;
    private boolean inputReleased;
    private int releaseCount;
    private static final int REQUIRED_POPUP_CYCLES = 2;
    private int popupWindow, completedPopupCycles;
    private boolean popupShown, popupReleased, popupClosed, ownerReleased;
    private long popupReadAt;
    private boolean sampledWindowFrame;
    private long lastFrameReadbackAt;
    private boolean recordedDrawableWindow;
    private final java.util.ArrayDeque<String> windowStageHistory = new java.util.ArrayDeque<>();

    // Called by Wine's Android driver. Keep all Android view changes on the UI thread.
    public void createDesktopWindow(int hwnd) {
        runOnUiThread(() -> {
            if (isFinishing() || isDestroyed() || desktop != null) return;
            recordWindowStage("Interrupted after Wine requested an Android desktop.");
            desktopHwnd = hwnd;
            desktop = new FrameLayout(this);
            desktop.addOnLayoutChangeListener((view, left, top, right, bottom,
                    oldLeft, oldTop, oldRight, oldBottom) -> {
                int width = right - left;
                int height = bottom - top;
                if (width > 0 && height > 0
                        && (width != oldRight - oldLeft || height != oldBottom - oldTop)) {
                    wine_desktop_changed(width, height);
                    if(gui93!=0) desktop.post(this::fit93);
                    recordWindowStage("Wine received Android desktop dimensions " + width + "×" + height + ".");
                }
            });
            if(gui93!=0) {
                LinearLayout screen=new LinearLayout(this);
                screen.setOrientation(LinearLayout.VERTICAL);
                screen.setFitsSystemWindows(true);
                screen.setBackgroundColor(0xff171124);
                screen.addView(desktop,new LinearLayout.LayoutParams(-1,0,1));
                controls93();
                screen.addView(status93);
                screen.addView(bar93);
                setContentView(screen);
            } else setContentView(desktop);
            addWindow(hwnd, false, FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT);

            wine_config_changed(getResources().getDisplayMetrics().densityDpi);
        });
    }

    // V93 is confined to the private display process. Portal reads only its
    // two independent checkpoints, never the V48 fixture's history.
    private int gui93, main93, dialog93;
    private boolean mainFrame93, dialogFrame93, requested93;
    private final android.util.SparseIntArray owners93 = new android.util.SparseIntArray();
    private LinearLayout bar93;
    private TextView status93;
    private boolean dismiss93;
    private int sampledDialog93, clientWidth93, clientHeight93, clientX93, clientY93;
    private int regionSamples93;
    // Resource.rc uses a 147 by 67 dialog-unit client. Sample its two
    // static label regions independently, excluding caption, icon and OK.
    // Local contrast is diagnostic only. It cannot establish readability.
    private static int edges93(int[] pixels,int width,int height,int x,int y,int cw,int ch,int top) {
        if(width<1 || height<1 || pixels.length!=width*height || x<0 || y<0
                || cw<90 || ch<40 || x+cw>width || y+ch>height) return -1;
        int changes=0;
        for(int row=y+top*ch/67;row<y+(top+8)*ch/67;row++) {
            for(int col=x+34*cw/147+1;col<x+120*cw/147;col++) {
                int i=row*width+col;
                int a=pixels[i-1],b=pixels[i];
                if((a>>>24)<200 || (b>>>24)<200) continue;
                int l=((a>>16)&255)+((a>>8)&255)+(a&255);
                int r=((b>>16)&255)+((b>>8)&255)+(b&255);
                if(Math.abs(l-r)>180) changes++;
            }
        }
        return changes;
    }
    private void measure93(TextureView v,int hwnd) {
        if(hwnd==0 || hwnd!=dialog93 || windows.get(hwnd)!=v || !v.isAvailable()
                || !v.isShown() || regionSamples93>=3 || v.getWidth()>2048 || v.getHeight()>2048
                || !readableSize93(v.getWidth(),v.getHeight(),clientWidth93,clientHeight93)) return;
        Bitmap raw=v.getBitmap();
        if(raw==null) return;
        try {
            int w=raw.getWidth(),h=raw.getHeight();
            int[] pixels=new int[w*h];
            raw.getPixels(pixels,0,w,0,0,w,h);
            int first=edges93(pixels,w,h,clientX93,clientY93,clientWidth93,clientHeight93,7);
            int second=edges93(pixels,w,h,clientX93,clientY93,clientWidth93,clientHeight93,17);
            android.graphics.Rect visible=new android.graphics.Rect();
            v.getGlobalVisibleRect(visible);
            note93("Label sample "+(++regionSamples93),"app/copyright edges "+first+"/"+second+
                    ", client offset "+clientX93+","+clientY93+", visible "+visible.width()+"x"+visible.height());
        } finally { raw.recycle(); }
    }
    private static boolean readableSize93(int width,int height,int clientWidth,int clientHeight) {
        return width>=100 && height>=64 && clientWidth>=90 && clientHeight>=40;
    }
    // Win32App uses WS_OVERLAPPEDWINDOW. Wine can negotiate its minimum
    // tracking size (220 x 110) instead of the requested 640 x 480.
    private static boolean mainCandidate93(int style,int owner,int width,int height) {
        return owner==0 && (style & 0xc0000000)==0 && (style & 0x10cf0000)==0x10cf0000
                && width>=220 && height>=110;
    }
    private static boolean dialogCandidate93(int style,int owner,int main) {
        return main!=0 && owner==main && (style & 0x40c00000)==0x00c00000;
    }
    // Zoom the Android presentation only. Texture buffers and input stay
    // in Wine coordinates. Include detached menus when fitting the scene.
    private void fit93() {
        if(desktop==null || main93==0 || desktop.getWidth()==0 || desktop.getHeight()==0) return;
        TextureView modal=windows.get(dialog93);
        if(dialog93!=0 && modal!=null && modal.isShown() && modal.getWidth()>0 && modal.getHeight()>0) {
            // A modal at the center of the virtual desktop may be far away from
            // the owner. Fit only the dialog while the owner is disabled.
            desktop.setScaleX(1f); desktop.setScaleY(1f);
            desktop.setTranslationX(0f); desktop.setTranslationY(0f);
            float factor=Math.min(8f,0.92f*Math.min((float)desktop.getWidth()/modal.getWidth(),
                    (float)desktop.getHeight()/modal.getHeight()));
            modal.setPivotX(0f); modal.setPivotY(0f);
            modal.setScaleX(factor); modal.setScaleY(factor);
            modal.setTranslationX((desktop.getWidth()-modal.getWidth()*factor)/2f-modal.getLeft());
            modal.setTranslationY((desktop.getHeight()-modal.getHeight()*factor)/2f-modal.getTop());
            if(desktop.indexOfChild(modal)!=desktop.getChildCount()-1) modal.bringToFront();
            return;
        }
        android.graphics.Rect area=new android.graphics.Rect();
        for(int i=0;i<windows.size();i++) {
            TextureView v=windows.valueAt(i);
            if(windows.keyAt(i)==desktopHwnd || !v.isShown()) continue;
            area.union(v.getLeft(),v.getTop(),v.getRight(),v.getBottom());
        }
        if(area.isEmpty()) return;
        float scale=Math.min(5f,0.92f*Math.min((float)desktop.getWidth()/area.width(),
                (float)desktop.getHeight()/area.height()));
        desktop.setPivotX(0); desktop.setPivotY(0);
        desktop.setScaleX(scale); desktop.setScaleY(scale);
        desktop.setTranslationX(desktop.getWidth()/2f-area.exactCenterX()*scale);
        desktop.setTranslationY(desktop.getHeight()/2f-area.exactCenterY()*scale);
    }
    private void guidance93(String msg) {
        status93.setText(msg);
        bar93.getChildAt(0).setEnabled(main93!=0 && dialog93==0);
        bar93.getChildAt(1).setEnabled(dialog93!=0);
        bar93.getChildAt(2).setEnabled(main93!=0);
    }
    private final org.json.JSONObject evidence93 = new org.json.JSONObject();

    private static AtomicFile checkpoint93(Activity a,int n) {
        return new AtomicFile(new File(a.getNoBackupFilesDir(),"gui93-"+n+".json"));
    }
    private synchronized void note93(String key,Object value) {
        AtomicFile file=checkpoint93(this,gui93);
        FileOutputStream out=null;
        try {
            evidence93.put(key,value);
            out=file.startWrite();
            out.write(evidence93.toString().getBytes(StandardCharsets.UTF_8));
            file.finishWrite(out);
        } catch(Exception e) {
            if(out!=null) file.failWrite(out);
            android.util.Log.e("Gui93","Checkpoint unavailable",e);
        }
    }
    // Classify module events without exposing unredacted paths or entire logs.
    private static String themeEvidence93(File log) throws IOException {
        if(!log.isFile() || !log.getCanonicalFile().equals(log.getAbsoluteFile())) return "no trace";
        boolean loaded=false,failed=false;
        try(java.io.RandomAccessFile input=new java.io.RandomAccessFile(log,"r")) {
            int n=(int)Math.min(input.length(),524288L);
            input.seek(input.length()-n);
            byte[] data=new byte[n];
            input.readFully(data);
            for(String line:new String(data,StandardCharsets.UTF_8).toLowerCase(java.util.Locale.ROOT).split("\n")) {
                if(!line.contains("uxtheme.dll")) continue;
                if(line.contains("loaddll:") && line.contains("loaded ")) loaded=true;
                if(line.contains("failed to load") || line.contains("failed to delay load")
                        || line.contains("unimplemented function")) failed=true;
            }
        }
        return failed?"load or API failure":loaded?"loaded":"not observed";
    }
    private static String report93(Activity a,int n) {
        StringBuilder b=new StringBuilder("\nLaunch "+((n-1)%2+1)+"\n");
        try {
            org.json.JSONObject row=new org.json.JSONObject(new String(checkpoint93(a,n).readFully(),StandardCharsets.UTF_8));
            b.append(row.toString(1)).append('\n');
            boolean ok=false;
            if(Build.VERSION.SDK_INT>=30) {
                for(ApplicationExitInfo x:a.getSystemService(ActivityManager.class)
                        .getHistoricalProcessExitReasons(a.getPackageName(),row.getInt("pid"),20)) {
                    if(x.getPid()!=row.getInt("pid") || x.getTimestamp()<row.getLong("start")
                            || !(a.getPackageName()+":wine29_display").equals(x.getProcessName())) continue;
                    b.append("Android reason/status ").append(x.getReason()).append('/').append(x.getStatus()).append('\n');
                    ok=x.getReason()==ApplicationExitInfo.REASON_EXIT_SELF && x.getStatus()==0;
                    break;
                }
            }
            File log=new File(a.getNoBackupFilesDir(),"charoite-next-gui-v93-"+n+"/x64-window-native.log");
            String tail=boundedLog93(log);
            boolean marker=tail.contains(V49_MARKER);
            b.append("JNI exit marker ").append(marker).append('\n');
            boolean verified=ok && marker && "running".equals(row.optString("phase"))
                    && row.has("main frame") && row.has("owned dialog after input") && row.has("dialog closed");
            if(n>=9) {
                String theme=themeEvidence93(log);
                b.append("uxtheme trace: ").append(theme).append('\n');
                if(theme.equals("load or API failure")) verified=false;
            }
            String seen=a.getSharedPreferences("gui93-reading",MODE_PRIVATE).getString("seen"+n,"not confirmed");
            b.append("About text readable: ").append(seen).append('\n');
            b.append(verified && n>=5 && "yes".equals(seen)
                    ? "PASS — visible text confirmed, dialog dismissed and clean exit.\n"
                    : "INCOMPLETE — require readable text, dialog frames, dismissal and clean exit.\n");
            if(!verified || (n>=7 && !"yes".equals(seen)))
                b.append(tail.substring(Math.max(0,tail.length()-1400)));
        } catch(Exception e) { b.append("Incomplete checkpoint: ").append(e.getClass().getSimpleName()); }
        return b.toString();
    }
    public static void offer93(Activity a) {
        if(!"com.charoitx".equals(a.getPackageName()) || a.isFinishing() || a.isDestroyed()) return;
        int n=checkpoint93(a,12).getBaseFile().exists()?13:checkpoint93(a,11).getBaseFile().exists()?12:11;
        android.content.SharedPreferences reading=a.getSharedPreferences("gui93-reading",MODE_PRIVATE);
        String key="seen"+(n-1);
        if(n>11 && !reading.contains(key)) {
            new AlertDialog.Builder(a).setTitle("About text · run "+(n-11))
                    .setMessage("Could you read Transmission Zero inside the Windows About dialog? The Android instructions do not count.")
                    .setCancelable(false)
                    .setPositiveButton("Yes",(d,w)->{ reading.edit().putString(key,"yes").apply(); offer93(a); })
                    .setNegativeButton("No",(d,w)->{ reading.edit().putString(key,"no").apply(); offer93(a); })
                    .setNeutralButton("Unsure",(d,w)->{ reading.edit().putString(key,"unsure").apply(); offer93(a); }).show();
            return;
        }
        String report="V93 dialog · Transmission Zero Win32App · x64 Wine/FEX · API "+Build.VERSION.SDK_INT
                +"\n"+(n>11?report93(a,11):"")+(n>12?report93(a,12):"");
        AlertDialog.Builder d=new AlertDialog.Builder(a).setTitle("V93 · Windows GUI")
                .setMessage((n<=12?"Tap About, check for Transmission Zero, tap OK, then Exit. Each launch uses a fresh private drive.\n":"")+report)
                .setNegativeButton("Close",null);
        if(n>11) d.setNeutralButton("Copy report",(dialog,w)->a.getSystemService(android.content.ClipboardManager.class)
                .setPrimaryClip(android.content.ClipData.newPlainText("V93",report)));
        if(n<=12) d.setPositiveButton(n==11?"Run once":"Run again",(dialog,w)->{
            if(checkpoint93(a,n).getBaseFile().exists()) return;
            a.getSharedPreferences("gui93-return",MODE_PRIVATE).edit().putBoolean("pending",true).apply();
            a.startActivity(new Intent(a,WineActivity.class).putExtra("gui93",n));
        });
        d.show();
    }
    private void start93() {
        note93("pid",android.os.Process.myPid());
        note93("start",System.currentTimeMillis());
        try { note93("build",getPackageManager().getPackageInfo(getPackageName(),0).versionCode); }
        catch(Exception ignored) {}
        note93("phase","preparing");
        LinearLayout loading=new LinearLayout(this);
        loading.setOrientation(LinearLayout.VERTICAL);
        TextView text=new TextView(this);
        text.setText("Preparing Windows GUI test "+(gui93-10)+" of 2…");
        loading.addView(text);
        loading.addView(new android.widget.ProgressBar(this));
        setContentView(loading);
        new Thread(()->{
            String result;
            try {
                result=com.charoitegames.core.CharoiteWine29V28FocusedInfProbe.runGui93(this,gui93,(host,args,env)->{
                    for(String lib:new String[]{"ntdll.so","libfreetype.so","win32u.so","wineandroid.so"}) {
                        note93("loading",lib);
                        System.load(new File(host,"aarch64-unix/"+lib).getAbsolutePath());
                    }
                    note93("loading","FreeType and child redraw loaded, theme and fonts staged");
                    note93("phase","running");
                    new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(()->{
                        note93("phase","timeout");
                        android.os.Process.killProcess(android.os.Process.myPid());
                    },120000);
                    wine_init(args,env);
                    throw new IOException("Wine returned");
                });
            } catch(Throwable failure) { result=failure.getClass().getSimpleName(); }
            note93("phase","setup or launch failed");
            note93("detail",result.substring(Math.max(0,result.length()-900)).replaceAll("/\\S+","[path]"));
            runOnUiThread(()->{finish(); android.os.Process.killProcess(android.os.Process.myPid());});
        },"Win32App93").start();
    }
    private void controls93() {
        status93=new TextView(this);
        status93.setTextColor(0xffffffff);
        status93.setPadding(24,14,24,14);
        bar93=new LinearLayout(this);
        bar93.setBackgroundColor(0xff271a40);
        for(String label:new String[]{"About","OK","Exit"}) {
            Button button=new Button(this);
            button.setText(label);
            button.setOnClickListener(v->{
                int target=dialog93!=0?dialog93:main93;
                if(target==0 || windows.get(target)==null) return;
                boolean alt=!"OK".equals(label);
                int key="About".equals(label)?android.view.KeyEvent.KEYCODE_A:
                        alt?android.view.KeyEvent.KEYCODE_F4:android.view.KeyEvent.KEYCODE_ENTER;
                if("About".equals(label)) {
                    requested93=true;
                    guidance93("Opening About… If needed, use Help → About in the window.");
                }
                if(dialog93!=0) {
                    measure93(windows.get(target),target);
                    dismiss93=true;
                }
                int mod=alt?android.view.KeyEvent.META_ALT_ON|android.view.KeyEvent.META_ALT_LEFT_ON:0;
                boolean sent=true;
                if(alt) sent=wine_keyboard_event(target,0,android.view.KeyEvent.KEYCODE_ALT_LEFT,0);
                sent &= wine_keyboard_event(target,0,key,mod);
                sent &= wine_keyboard_event(target,1,key,mod);
                if(alt) sent &= wine_keyboard_event(target,1,android.view.KeyEvent.KEYCODE_ALT_LEFT,0);
                note93(label+" keys forwarded",sent);
            });
            bar93.addView(button,new LinearLayout.LayoutParams(0,-2,1));
        }
        Button stop=new Button(this);
        stop.setText("Stop");
        stop.setOnClickListener(v->new AlertDialog.Builder(this).setTitle("Stop this test?")
                .setMessage("This records an incomplete launch. Use Exit for a clean Windows shutdown.")
                .setNegativeButton("Cancel",null).setPositiveButton("Stop",(d,w)->{
                    note93("phase","stopped by user");
                    android.os.Process.killProcess(android.os.Process.myPid());
                }).show());
        bar93.addView(stop,new LinearLayout.LayoutParams(0,-2,1));
        guidance93("Waiting for Win32App…");
    }
    private void sample93(TextureView v,int hwnd) {
        if(hwnd==desktopHwnd || !v.isShown() || !v.isAvailable() || windows.get(hwnd)!=v
                || !v.getGlobalVisibleRect(new android.graphics.Rect())) return;
        boolean main=hwnd==main93;
        if(main?mainFrame93:(!mainFrame93 || dialogFrame93 || !requested93 || owners93.get(hwnd)!=main93)) return;
        if(!main && (hwnd!=dialog93 || !readableSize93(v.getWidth(),v.getHeight(),clientWidth93,clientHeight93))) return;
        Bitmap b=v.getBitmap(160,120);
        if(b==null) return;
        int dark=0,light=0;
        try {
            for(int y=0;y<120;y++) for(int x=0;x<160;x++){
                int pixel=b.getPixel(x,y);
                if((pixel>>>24)<200) continue;
                int sum=((pixel>>16)&255)+((pixel>>8)&255)+(pixel&255);
                if(sum<420) dark++;
                if(sum>570) light++;
            }
        } finally { b.recycle(); }
        if(light<100 || dark<5) {
            String key=main?"first main sample":"first dialog sample";
            if(!evidence93.has(key)) note93(key,"dark/light "+dark+"/"+light);
            return;
        }
        String frame=Integer.toHexString(hwnd)+" "+v.getWidth()+"x"+v.getHeight()+" dark/light "+dark+"/"+light;
        if(main) { mainFrame93=true; note93("main frame",frame); }
        else { dialogFrame93=true; sampledDialog93=hwnd; note93("owned dialog after input",frame); }
    }

    private static String boundedLog93(File log) throws IOException {
        if (!log.isFile() || !log.getCanonicalFile().equals(log.getAbsoluteFile())) return "";
        try (java.io.RandomAccessFile input = new java.io.RandomAccessFile(log, "r")) {
            long size = input.length();
            byte[] tail = new byte[(int)Math.min(size, 16384L)];
            input.seek(size - tail.length);
            input.readFully(tail);
            String value = new String(tail, StandardCharsets.UTF_8);
            if (size > tail.length && value.indexOf('\n') >= 0)
                value = value.substring(value.indexOf('\n') + 1);
            return value.replaceAll("[\\p{Cntrl}&&[^\\n\\t]]+", " ")
                    .replaceAll("/[^\\s'\"]+", "[path]");
        }
    }

    private boolean directDrawV49;
    private boolean directDrawV50;
    private int v50Frames, v50Hwnd;
    private TextureView v50View;
    private boolean directDrawV55;
    private int v55Frames, v55Hwnd;
    private TextureView v55View;
    private boolean directDrawV51;
    private boolean directDrawV52;
    private boolean directDrawV54;
    private boolean directDrawV53;
    private int v51Frames, v51Hwnd;
    private TextureView v51View;
    private volatile boolean waveOutV68;
    private synchronized void recordWindowStage(String stage) {
        // WinMM also creates an Android desktop. Its result belongs only to the audio report.
        if(gui93!=0) return;
        if (waveOutV68) return;
        // V49 is offscreen CPU readback, not a v48 Android-frame test.
        if (directDrawV49) return;
        if (directDrawV50) return;
        if (timedDrift() || directDrawV65 || directDrawV64 || directDrawV63) return;
        if (directDrawV62) return;
        if (directDrawV58) return;
        if (directDrawV56) return;
        if (directDrawV55) return;
        if (directDrawV51) return;
        if (directDrawV52) return;
        if (directDrawV54 || directDrawV53) return;
        try {
            // Persist a bounded event history, not just the last checkpoint.
            // This survives a normal Wine ExitProcess and contains no screenshot
            // pixels, file paths, user content, or game state.
            if (windowStageHistory.size() == 64) windowStageHistory.removeFirst();
            windowStageHistory.addLast(stage);
            StringBuilder history = new StringBuilder(
                    "Interrupted during Wine29 x64 window test; Android frame checkpoints:\n");
            history.append("Window test v48, recorded build ");
            try {
                history.append(getPackageManager().getPackageInfo(getPackageName(), 0).getLongVersionCode());
            } catch (android.content.pm.PackageManager.NameNotFoundException | RuntimeException failure) {
                history.append("unavailable");
            }
            history.append('\n');
            for (String event : windowStageHistory) history.append(event).append('\n');
            record(this, history.toString());
        } catch (IOException failure) {
            android.util.Log.w("Wine29Display", "Could not save display checkpoint", failure);
        }
    }

    public void createWindow(int hwnd, boolean opengl, int parent, float scale, int pid) {
        runOnUiThread(() -> addWindow(hwnd, opengl, 1, 1));
    }

    private void addWindow(int hwnd, boolean opengl, int width, int height) {
        if (desktop == null || isFinishing() || isDestroyed() || windows.get(hwnd) != null) return;
        TextureView view = new TextureView(this);
        // Only verified Wine textures receive input. The active popup blocks its owner.
        view.setOnTouchListener((target, event) -> {
            if(gui93!=0) {
                if(hwnd==desktopHwnd || windows.get(hwnd)!=view) return false;
                if(dialog93!=0 && hwnd!=dialog93) return true;
                int action93=event.getActionMasked();
                if(action93==0 && hwnd==main93) requested93=true;
                if(action93==0 && hwnd==dialog93) dismiss93=true;
                boolean sent93=wine_motion_event(hwnd,action93,target.getLeft()+(int)event.getX(),
                        target.getTop()+(int)event.getY(),action93==0||action93==2?1:0,0);
                if(action93==1) note93("pointer release",sent93);
                return sent93;
            }
            if (timedDrift() || directDrawV65 || directDrawV64 || directDrawV63) return false;
            if (directDrawV62) return forwardDrag(view, hwnd, event);
            if (directDrawV58) return forwardTap(view, hwnd, event);
            if (windows.get(hwnd) != view || (popupWindow != 0 ? hwnd != popupWindow || !popupShown : hwnd != inputWindow)
                    || hwnd == desktopHwnd || !presentedPurpleWindow ||
                    presentedTeal || isFinishing() || isDestroyed()) return false;
            int action = event.getActionMasked();
            int x = target.getLeft() + (int) event.getX();
            int y = target.getTop() + (int) event.getY();
            if (action == android.view.MotionEvent.ACTION_DOWN) {
                if (event.getButtonState() != 0 && (event.getButtonState() & 1) == 0) return false;
                inputHeld = wine_motion_event(hwnd, action, x, y, 1, 0);
                if (!inputReleased) recordWindowStage(inputHeld ?
                        "Pointer down forwarded to Wine." : "Wine rejected pointer down.");
                return inputHeld;
            }
            if (!inputHeld) return false;
            if (action == android.view.MotionEvent.ACTION_MOVE && event.getPointerCount() == 1) {
                wine_motion_event(hwnd, action, x, y, 1, 0);
                return true;
            }
            inputHeld = false;
            boolean up = action == android.view.MotionEvent.ACTION_UP;
            // Wine maps CANCEL to left-up. Release outside the target to avoid a click.
            lastFrameReadbackAt = 0;
            boolean sent = wine_motion_event(hwnd, up ? action : android.view.MotionEvent.ACTION_CANCEL,
                    up ? x : 0, up ? y : 0, 0, 0);
            if (!inputReleased) recordWindowStage(!up ? "Pointer gesture cancelled." :
                    sent ? "Pointer up forwarded to Wine." : "Wine rejected pointer up.");
            if (sent && up && ++releaseCount <= 8) recordWindowStage("Forwarded pointer release " + releaseCount + ".");
            if (sent && up && hwnd == popupWindow) {
                popupReleased = true;
                recordWindowStage("Popup release forwarded to Wine.");
            } else if (sent && up && hwnd == inputWindow && popupClosed) {
                ownerReleased = completedPopupCycles == REQUIRED_POPUP_CYCLES;
                recordWindowStage("Popup return verified by release on original window after cycle "
                        + completedPopupCycles + ".");
            }
            inputReleased |= sent && up;
            if (sent && up && releaseCount <= 8) {
                // A single early callback can still show the old buffer.
                for (int delay : new int[]{320, 680, 1080, 1520, 1960}) {
                    view.postDelayed(() -> samplePostedFrame(view, hwnd), delay);
                }
            }
            return true;
        });
        view.setSurfaceTextureListener(new TextureView.SurfaceTextureListener() {
            private Surface surface;

            @Override
            public void onSurfaceTextureAvailable(SurfaceTexture texture, int width, int height) {
                if (windows.get(hwnd) != view || !view.isShown()) return;
                surface = new Surface(texture);
                recordWindowStage("Android texture available hwnd "
                        + Integer.toHexString(hwnd) + " size " + width + "x" + height + ".");
                recordWindowStage("Interrupted while handing a window surface to Wine.");
                wine_surface_changed(hwnd, surface, opengl);
                signalRetry87(hwnd,width,height);
                recordWindowStage("Interrupted after handing a window surface to Wine.");
                if (directDrawV76 && view==keysView && cycle.requested>=0 && !keysCancelled && !driftDone) {
                    if (!cycle.bind(android.os.SystemClock.uptimeMillis(),texture!=originalTexture
                            && width==640 && height==410 && hwnd==keysHwnd)) {
                        cancelDrift("Unexpected game texture on return"); return;
                    }
                    replacementTexture=texture;
                    if (markCycle("v76-return")) saveDrift();
                }

            }

            @Override
            public void onSurfaceTextureSizeChanged(SurfaceTexture texture, int width, int height) {
                if (surface == null || windows.get(hwnd) != view || !view.isShown()) return;
                wine_surface_changed(hwnd, surface, opengl);
                signalRetry87(hwnd,width,height);
                if (hwnd != desktopHwnd) recordWindowStage("Android child texture size "
                        + width + "x" + height + ".");
            }

            @Override
            public boolean onSurfaceTextureDestroyed(SurfaceTexture texture) {
                if (directDrawV76 && view==keysView && cycle.requested>=0 && !keysCancelled && !driftDone
                        && !cycle.unbind(android.os.SystemClock.uptimeMillis(),texture==originalTexture
                            && hwnd==keysHwnd && windows.get(hwnd)==view && surface!=null))
                    cancelDrift("Unexpected game surface loss");

                if (surface != null) {
                    try {
                        // Native destroyWindow already retired this handle. Only
                        // notify Wine of independent Android surface loss.
                        if (windows.get(hwnd) == view && !isFinishing() && !isDestroyed())
                            wine_surface_changed(hwnd, null, opengl);
                    } finally {
                        surface.release();
                        surface = null;
                    }
                }
                return true;
            }

            @Override
            public void onSurfaceTextureUpdated(SurfaceTexture texture) {
                if(gui93!=0) {sample93(view,hwnd);return;}
                if (directDrawV76 && view==keysView && cycle.stopped>=0 && texture!=replacementTexture) return;
                if (timedDrift() || directDrawV65) sampleDrift(view, hwnd);
                else if (directDrawV64 || directDrawV63) sampleV63Frame(view, hwnd);
                else if (directDrawV62) sampleV62Frame(view, hwnd);
                else if (directDrawV58) sampleV58Frame(view, hwnd);
                else if (directDrawV56) sampleV56Frame(view, hwnd);
                else if (directDrawV55) sampleV55Frame(view, hwnd);
                else if (directDrawV51) sampleV51Frame(view, hwnd);
                else if (directDrawV50) sampleV50Frame(view, hwnd);
                else if (directDrawV54) { /* Offscreen fixture: no presentation claim. */ }
                else if (directDrawV53) { /* Offscreen fixture: no presentation claim. */ }
                else if (!directDrawV49 && !directDrawV52) samplePostedFrame(view, hwnd);
            }
        });
        windows.put(hwnd, view);
        // Do not attach a provisional 1x1 view. A TextureView can become
        // available before Wine sends the first style and position callback.
        if (hwnd == desktopHwnd)
            desktop.addView(view, new FrameLayout.LayoutParams(width, height));
    }

    // Only the isolated form can receive edits. The Windows EDIT and BUTTON
    // decide the result independently of this Android input adapter.
    private void showFormKeyboard(TextureView view, int hwnd) {
        if (isFinishing() || isDestroyed() || windows.get(hwnd) != view || presentedTeal) return;
        getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING);
        android.widget.EditText input = new android.widget.EditText(this);
        input.setSaveEnabled(false);
        input.setSingleLine(true);
        input.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        input.setKeyListener(android.text.method.DigitsKeyListener.getInstance("0123456789"));
        input.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(2)});
        input.setImeOptions(android.view.inputmethod.EditorInfo.IME_FLAG_NO_EXTRACT_UI |
                android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING |
                android.view.inputmethod.EditorInfo.IME_ACTION_DONE);
        if (Build.VERSION.SDK_INT >= 26)
            input.setImportantForAutofill(android.view.View.IMPORTANT_FOR_AUTOFILL_NO);
        input.setHint("42 → 1 → OK → 2");
        input.setHintTextColor(0xff625570);
        input.setTextColor(0xff28133e);
        input.setBackgroundColor(0xfff1eaff);
        input.setPadding(24, 20, 24, 20);
        input.addTextChangedListener(new android.text.TextWatcher() {
            private String previous = "";
            private boolean reported, failed;
            private void forward(int code) {
                boolean down = wine_keyboard_event(hwnd, android.view.KeyEvent.ACTION_DOWN, code, 0);
                boolean up = wine_keyboard_event(hwnd, android.view.KeyEvent.ACTION_UP, code, 0);
                if ((!down || !up) && !failed) {
                    failed = true;
                    recordWindowStage("Wine keyboard bridge rejected a key event.");
                } else if (down && up && !reported) {
                    reported = true;
                    recordWindowStage("Keyboard press and release forwarded to Wine.");
                }
            }
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            public void onTextChanged(CharSequence s, int start, int before, int count) {}
            public void afterTextChanged(android.text.Editable value) {
                if (isFinishing() || isDestroyed() || presentedTeal || hwnd != inputWindow ||
                        windows.get(hwnd) != view || !view.isShown()) return;
                String next = value.toString();
                int common = 0;
                while (common < previous.length() && common < next.length() &&
                        previous.charAt(common) == next.charAt(common)) common++;
                for (int i = common; i < previous.length(); i++) forward(android.view.KeyEvent.KEYCODE_DEL);
                for (int i = common; i < next.length(); i++)
                    forward(android.view.KeyEvent.KEYCODE_0 + (next.charAt(i) - '0'));
                previous = next;
            }
        });
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(
                Math.min(640, Math.max(1, desktop.getWidth() - 80)), FrameLayout.LayoutParams.WRAP_CONTENT);
        params.leftMargin = 40;
        params.topMargin = view.getBottom() + 24;
        desktop.addView(input, params);
        input.requestFocus();
        input.post(() -> {
            if (input.hasFocus() && windows.get(hwnd) == view && !presentedTeal) {
                android.view.inputmethod.InputMethodManager ime =
                        (android.view.inputmethod.InputMethodManager)getSystemService(INPUT_METHOD_SERVICE);
                if (ime != null) ime.showSoftInput(input, 0);
            }
        });
    }

    private static boolean frameColor(int rgb, int red, int green, int blue) {
        return Math.abs(android.graphics.Color.red(rgb) - red) <= 8 &&
                Math.abs(android.graphics.Color.green(rgb) - green) <= 8 &&
                Math.abs(android.graphics.Color.blue(rgb) - blue) <= 8;
    }

    // V50 evidence is only collected on an actual Android texture update, never
    // from a posted timer, and never from the desktop or another HWND.
    private void sampleV50Frame(TextureView view, int hwnd) {
        if (v50Frames >= 2 || hwnd == 0 || hwnd == desktopHwnd || windows.get(hwnd) != view
                || !view.isShown() || !view.isAvailable() || isFinishing() || isDestroyed()
                || view.getLeft() != 40 || view.getTop() != 40
                || view.getWidth() != 640 || view.getHeight() != 410
                || (v50Frames != 0 && (v50Hwnd != hwnd || v50View != view))) return;
        Bitmap sample = null;
        try {
            sample = view.getBitmap(64, 64);
            if (sample == null) return;
            int first = sample.getPixel(2, 2);
            int middle = sample.getPixel(44, 43);
            int last = sample.getPixel(62, 60);
            boolean match = v50Frames == 0
                ? frameColor(first,124,64,192) && frameColor(middle,239,139,50) && frameColor(last,124,64,192)
                : frameColor(first,26,175,160) && frameColor(middle,124,64,192) && frameColor(last,26,175,160);
            if (!match) return;
            org.json.JSONObject row = readV50(this);
            if (!"fixture".equals(row.getString("phase")) || row.getInt("pid") != android.os.Process.myPid()
                    || row.getInt("frames") != v50Frames) return;
            row.put("frames", v50Frames + 1);
            row.put("hwnd", hwnd);
            writeV50(this, row);
            v50Hwnd = hwnd;
            v50View = view;
            v50Frames++;
        } catch (Exception failure) {
            android.util.Log.w("Wine29Display", "V50 Android frame evidence unavailable", failure);
        } finally {
            if (sample != null) sample.recycle();
        }
    }

    private boolean directDrawV67, directDrawV69, directDrawV76;
    private boolean shortDrift() { return directDrawV67 || directDrawV69 || directDrawV76; }
    private CrystalDriftAudio driftAudio;
    private boolean timedDrift() { return directDrawV66 || shortDrift(); }
    private boolean directDrawV66, pauseSeen, pauseNeutral, resumedFire, resumedMove, needFreshTouch;
    private int endurancePhase=2, playSeconds, pauseShots, pauseHits, pauseX, pauseY, releasedMask;
    private long pauseStart, neutralAt, longestGap, nextPss, firstPss, lastPss, peakPss;
    private final RateWindow earlyRate=new RateWindow(), lateRate=new RateWindow();

    private static final class RateWindow {
        int count;
        long first, last;
        void sample(long now) {
            if (count++==0) first=now;
            last=now;
        }
        double fps() { return last>first ? (count-1)*1000.0/(last-first) : 0; }
    }

    // Both binary strips use palette index 2 for zero. V87 changed that
    // entry from #7353c7 to #4940ad. Keep the same per-channel tolerance.
    private boolean driftZero(int rgb) {
        return session86>=3 ? frameColor(rgb,73,64,173) : frameColor(rgb,115,83,199);
    }

    private int enduranceSeconds(Bitmap image) {
        int seconds=0;
        for (int i=0;i<7;i++) {
            int rgb=image.getPixel(281+5*i,17);
            if (frameColor(rgb,85,245,236)) seconds |= 1<<i;
            else if (!driftZero(rgb)) return -1;
        }
        return seconds;
    }

    private boolean releaseDriftKeys() {
        directionId=actionId=-1;
        for (int i=0;i<DRIFT_CODES.length;i++) {
            int bit=1<<i;
            if ((driftMask&bit)==0) continue;
            if (!wine_keyboard_event(keysHwnd,android.view.KeyEvent.ACTION_UP,DRIFT_CODES[i],0)) {
                cancelDrift("Pause release failed");
                return false;
            }
            releasedMask |= bit;
            driftMask &= ~bit;
            keysSent++;
        }
        return true;
    }

    // Drop held keys and discard
    // the original gesture until a new down, even if a thumb stays on FIRE.
    private void sampleEndurance(int phase,int seconds,int echo,int x,int y,int hits,int shots,long now) {
        if (driftLast!=0) longestGap=Math.max(longestGap,now-driftLast);
        if (phase==1) {
            if (!pauseSeen) {
                pauseSeen=true;
                pauseStart=now;
                pauseShots=shots;
                pauseHits=hits;
                pauseX=x;
                pauseY=y;
                needFreshTouch=true;
                if (!releaseDriftKeys()) return;
            }
            if (shots!=pauseShots || hits!=pauseHits || x!=pauseX || y!=pauseY || (seconds!=playSeconds && endurancePhase==1)) {
                cancelDrift("Simulation moved while paused");
                return;
            }
            if (echo==0) {
                if (neutralAt==0) neutralAt=now;
                if (now-neutralAt>=500) pauseNeutral=true;
            } else if (neutralAt!=0) {
                cancelDrift("Key returned during pause");
                return;
            }
        } else if (phase==3 && pauseSeen && !needFreshTouch && (echo&16)!=0) {
            if (shots>pauseShots) resumedFire=true;
            if ((echo&15)!=0 && (x!=driftX || y!=driftY)) resumedMove=true;
        }
        if (seconds>=5 && seconds<(shortDrift() ? 10 : 20) && phase==2) earlyRate.sample(now);
        if (seconds>=(shortDrift() ? 30 : 75) && seconds<(shortDrift() ? 40 : 90) && phase==3) lateRate.sample(now);
        if (now>=nextPss) {
            long pss=android.os.Debug.getPss();
            if (pss>0) {
                if (firstPss==0) firstPss=pss;
                lastPss=pss;
                peakPss=Math.max(peakPss,pss);
            }
            nextPss=now+10000;
        }
        endurancePhase=phase;
        playSeconds=seconds;
    }

    private String enduranceHint() {
        if (keysCancelled) return keysReason;
        if (driftDone) return "Reporting…";
        if (directDrawV76 && cycle.requested>=0 && endurancePhase!=3)
            return "Restoring · Wait for Resume";
        if (endurancePhase==1) return "PAUSED  ·  Lift both thumbs";
        if (driftReady) return "Finished  ·  Lift both thumbs";
        if (endurancePhase==3 && needFreshTouch) return "Resume  ·  Lift, then touch again";
        if (endurancePhase==3 && (!resumedFire || !resumedMove)) return "Resume  ·  FIRE + move again";
        if (driftHits==0 || (pauseSeen && driftHits==pauseHits)) return "Fire below an orange target";
        return "Hold FIRE and steer";
    }

    private boolean directDrawV65, driftReady, driftDone, driftOverlap, driftMoved;
    private int driftMask, driftSerial, driftFirstSerial, driftShots, driftHits, driftDirections;
    private int driftX, driftY, driftLastEcho;
    private long driftStart, driftLast, driftFireAt, driftResponse = -1;
    private final TextView[] driftCells = new TextView[9];
    private static final int[] DRIFT_CODES = {android.view.KeyEvent.KEYCODE_A, android.view.KeyEvent.KEYCODE_D,
            android.view.KeyEvent.KEYCODE_W, android.view.KeyEvent.KEYCODE_S, android.view.KeyEvent.KEYCODE_Z};
    private static final int[] DRIFT_PAD = {5,4,6,1,0,2,9,8,10};

    // Decode only the Wine texture. The control overlay is a sibling view.
    private long driftData(Bitmap image) {
        long data = 0;
        for (int i=0; i<64; i++) {
            int rgb = image.getPixel(i*5+2,3);
            if (frameColor(rgb,85,245,236)) data |= 1L << i;
            else if (!driftZero(rgb)) return 0;
        }
        if (timedDrift()) {
            if ((data & 63)!=(directDrawV76 ? 53 : directDrawV69 ? 49 : directDrawV67 ? 47 : 46) || (data>>>62)==0) return 0;
        } else if ((data & 63) != 45 || (data >>> 62) != 2) return 0;
        int x = (int)(data >>> 23 & 1023), y = (int)(data >>> 33 & 511);
        if (x<26 || x>613 || y<174 || y>376 || !frameColor(image.getPixel(x/2,y/2),255,255,255)) return 0;
        boolean ready = (data & (1L<<60)) != 0;
        if (ready && !frameColor(image.getPixel(308,202),35,204,150)) return 0;
        return data;
    }

    private int sampled87, strip87, timer87;
    private TextView exitButton91;
    private boolean exitRequested91,manual91;
    private String exitError91;

    // Extend the unsigned fields from the texture across wraps during free play.
    static int unwrap91(int prior,int raw,int modulus) {
        if (raw<0 || raw>=modulus) return -1;
        int delta=(raw-prior)&(modulus-1);
        return delta>modulus/2 ? -1 : prior+delta;
    }

    private void requestExit91(boolean manual) {
        if (session86!=9 || exitRequested91 || driftDone) return;
        if (manual && (driftMask!=0 || driftLastEcho!=0 || keysCancelled)) return;
        try {
            File signal=new File(retryDrive87(this,9),"exit91.req");
            if (!signal.equals(signal.getCanonicalFile()) || !signal.createNewFile())
                throw new IOException("Exit signal unavailable");
            manual91=manual;
            exitRequested91=true;
            exitError91=null;
        } catch (IOException failure) {
            exitError91="Exit failed · tap to retry";
        }
        updateDrift();
        saveDrift();
    }

    static boolean verified91(boolean requested,boolean manual,boolean released,boolean complete,
            boolean cancelled,int frames,int shots,int hits,int exit) {
        return requested && manual && released && complete && !cancelled && frames>=2 &&
                hits>=0 && hits<=255 && shots>=hits && exit==(hits==0 ? 227 : 253);
    }

    private boolean pad87;
    private void sampleDrift(TextureView view, int hwnd) {
        if (keysCancelled || driftDone || !validTapWindow(view,hwnd)
                || (keysView!=null && (view!=keysView || hwnd!=keysHwnd))) return;
        Bitmap image = view.getBitmap(320,205);
        if (image==null) return;
        long data;
        int seconds;
        try {
            data=driftData(image);
            seconds=timedDrift() ? enduranceSeconds(image) : 0;
        } finally { image.recycle(); }
        if (session86>=6) {
            sampled87++;
            if (data!=0) strip87++;
            if (seconds>=0 && (session86==9 || seconds<=40)) timer87++;
            if (keysFrames==0 && (sampled87==10 || sampled87%100==0)) saveDrift();
        }
        if (session86==9) {
            if (data==0) return;
            seconds=unwrap91(playSeconds,seconds,128);
            if (seconds<0) return;
        } else if (seconds<playSeconds || seconds>(shortDrift() ? 40 : 90)) return;
        int serial=(int)(data>>>6 & 4095), echo=(int)(data>>>18 & 31);
        int shots=(int)(data>>>50 & 1023), hits=(int)(data>>>42 & 255);
        if (session86==9) {
            serial=unwrap91(driftSerial,serial,4096);
            shots=unwrap91(driftShots,shots,1024);
        }
        if (serial<=driftSerial || shots<driftShots || hits<driftHits || hits>shots) return;
        int x=(int)(data>>>23 & 1023), y=(int)(data>>>33 & 511);
        long now=android.os.SystemClock.uptimeMillis();
        if (keysFrames==0) {
            keysView=view;
            keysHwnd=hwnd;
            driftStart=now;
            driftFirstSerial=serial;
            desktop.post(this::installDriftPad);
        } else if (x!=driftX || y!=driftY) {
            driftMoved=true;
            if ((echo & 16)!=0 && (echo & 15)!=0) driftOverlap=true;
        }
        if ((echo & 16)!=0 && driftFireAt>0 && driftResponse<0) driftResponse=now-driftFireAt;
        for (int i=0;i<9;i++) if (i!=4 && DRIFT_PAD[i]==(echo & 15)) driftDirections |= 1<<i;
        if (timedDrift()) {
            if (directDrawV67) {
                if (driftAudio==null) {
                    driftAudio=new CrystalDriftAudio(new File(getNoBackupFilesDir(),V67_SCRATCH));
                    driftAudio.start();
                }
                driftAudio.pause((data>>>62)==1);
            }
            sampleEndurance((int)(data>>>62),seconds,echo,x,y,hits,shots,now);
            if (keysCancelled) return;
            if (directDrawV76) {
                boolean firing=hasWindowFocus() && (echo & driftMask & 16)!=0;
                if (endurancePhase==3 && cycle.running && firstRecovery==null) {
                    if ((echo & 16)!=0) travelAfterReturn+=Math.abs(x-driftX)+Math.abs(y-driftY);
                    if (firing && cycle.canRepeat(seconds,hits-pauseHits,shots-pauseShots,travelAfterReturn,
                            resumedFire,resumedMove,pauseNeutral)) {
                        saveDrift();
                        try {
                            firstRecovery=readV76(this);
                            if (!firstRecovery.optBoolean("running") || !firstRecovery.optBoolean("freshMove")
                                    || firstRecovery.optInt("hits")<=pauseHits) {
                                firstRecovery=null;
                                return;
                            }
                        } catch(Exception failure) { cancelDrift("Cannot checkpoint first return"); return; }
                        cycle=new ReturnCycle();
                        cycle.armed=true;
                        pauseSeen=pauseNeutral=resumedFire=resumedMove=false;
                        releasedMask=0;
                        neutralAt=pauseStart=0;
                        replacementTexture=null;
                    }
                }
                cycle.observe(endurancePhase,seconds,hits,driftOverlap,echo);
                if ((endurancePhase==2 || (endurancePhase==3 && firstRecovery!=null)) && firing && cycle.request(now)) {
                    cycle.heldMask=driftMask;
                    // Do not synthesize a release here. Let Android cancel the gesture or pause us.
                    if (!moveTaskToBack(true)) { cancelDrift("Could not background task"); return; }
                    saveDrift();
                    final ReturnCycle pending=cycle;
                    new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(() -> {
                        if (pending==cycle && !pending.running && !keysCancelled && !driftDone && !isDestroyed() && !isFinishing())
                            cancelDrift("Timed out waiting for return from Recents");
                    },45000);
                }
            }

            if (directDrawV76 && endurancePhase==1 && cycle.ready(now,serial,hasWindowFocus(),pauseNeutral && echo==0)) {
                if (!markCycle("v76-ready")) return;
                cycle.signalSent=true;
            }
            if (directDrawV76 && endurancePhase==3 && cycle.signalSent) cycle.running=true;
        }
        driftX=x;
        driftY=y;
        driftLastEcho=echo;
        driftSerial=serial;
        driftLast=now;
        driftShots=shots;
        driftHits=hits;
        driftReady=(data & (1L<<60))!=0;
        driftDone=(data & (1L<<61))!=0;
        keysFrames++;
        updateDrift();
        if (keysFrames==1 || keysFrames%20==0 || driftDone) saveDrift();
    }

    private void saveDrift() {
        try {
            org.json.JSONObject row=directDrawV76 ? readV76(this) : directDrawV69 ? readV69(this) : directDrawV67 ? readV67(this) : directDrawV66 ? readV66(this) : readV65(this);
            if (!"fixture".equals(row.getString("phase")) || row.getInt("pid")!=android.os.Process.myPid()) return;
            if (session86==9) row.put("exit91",exitRequested91).put("manual91",manual91);
            if (session86>=6) row.put("samples87",sampled87).put("strip87",strip87)
                    .put("timer87",timer87).put("pad87",pad87);
            row.put("frames",keysFrames).put("hwnd",keysHwnd).put("sent",keysSent)
                    .put("cancelled",keysCancelled).put("reason",keysReason)
                    .put("intervals",driftSerial-driftFirstSerial).put("elapsed",driftLast-driftStart)
                    .put("shots",driftShots).put("hits",driftHits).put("response",driftResponse)
                    .put("directions",Integer.bitCount(driftDirections)).put("overlap",driftOverlap)
                    .put("moved",driftMoved).put("released",driftMask==0 && driftLastEcho==0)
                    .put("complete",driftReady && driftDone);
            if (timedDrift()) {
                row.put("seconds",playSeconds).put("pause",pauseSeen).put("neutral",pauseNeutral)
                        .put("pauseRelease",releasedMask).put("pauseHits",pauseHits)
                        .put("neutralMs",neutralAt>0 ? neutralAt-pauseStart : -1)
                        .put("freshFire",resumedFire).put("freshMove",resumedMove)
                        .put("early",earlyRate.fps()).put("late",lateRate.fps()).put("gap",longestGap)
                        .put("firstPss",firstPss).put("lastPss",lastPss).put("peakPss",peakPss);
                if (directDrawV76) {
                    row.put("newTexture",replacementTexture!=null && replacementTexture!=originalTexture)
                        .put("lostAt",cycle.lostAt).put("boundAt",cycle.boundAt)
                        .put("heldMask",cycle.heldMask).put("releaseRoute",cycle.releaseRoute)
                        .put("releasedAt",cycle.releasedAt).put("pausedAt",cycle.pausedAt)
                        .put("lastSerial",cycle.lastSerial).put("freshSerial",cycle.freshSerial)
                        .put("requestedAt",cycle.requested).put("stopped",cycle.stopped).put("resumedAt",cycle.resumed)
                        .put("freshAt",cycle.fresh).put("signal",cycle.signalSent)
                        .put("running",cycle.running).put("lost",cycle.texturesLost)
                        .put("restored",cycle.texturesRestored);
                    if (firstRecovery!=null) row.put("firstRecovery",firstRecovery);
                    writeV76(this,row);
                } else if (directDrawV69) writeV69(this,row);
                else if (directDrawV67) {
                    if (driftAudio!=null) driftAudio.checkpoint(row);
                    writeV67(this,row);
                } else writeV66(this,row);
            } else writeV65(this,row);
        } catch (Exception e) { android.util.Log.w("Wine29Display","Drift checkpoint failed",e); }
    }

    private void installDriftPad() {
        if (!validTapWindow(keysView,keysHwnd) || keysPrompt!=null) return;
        int width=Math.min(1280,desktop.getWidth()-80);
        int height=Math.min(594, Math.min(width/2,Math.max(138,(desktop.getHeight()-176)/3)));
        float scale=Math.min(width/640f,(desktop.getHeight()-height-186)/410f);
        if (scale<=0 || width<300) { cancelDrift("Window too small"); return; }
        keysView.setPivotX(0);
        keysView.setPivotY(0);
        keysView.setScaleX(scale);
        keysView.setScaleY(scale);
        keysView.setTranslationX((width-640*scale)/2);
        int top=50+Math.round(410*scale);
        int promptWidth=session86==9 ? width*3/5 : width;
        keysPrompt=keyLabel("",promptWidth,104,40,top,desktop);
        if (session86==9) {
            exitButton91=keyLabel("Save & Exit",width-promptWidth-8,104,48+promptWidth,top,desktop);
            exitButton91.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,Math.min(38,width/23));
            exitButton91.setOnClickListener(v->requestExit91(true));
        }
        keysPrompt.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,Math.min(36,width/23));
        FrameLayout pad=new FrameLayout(this);
        pad.setMotionEventSplittingEnabled(false);
        FrameLayout.LayoutParams params=new FrameLayout.LayoutParams(width,height);
        params.leftMargin=40;
        params.topMargin=top+112;
        desktop.addView(pad,params);
        String[] labels={"↖","↑","↗","←","•","→","↙","↓","↘"};
        for (int i=0;i<9;i++) {
            driftCells[i]=keyLabel(labels[i],width/6-5,height/3-5,(i%3)*width/6,(i/3)*height/3,pad);
            driftCells[i].setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,Math.min(70,height/6));
        }
        actionPad=keyLabel("FIRE",width/2-14,height,width/2+14,0,pad);
        actionPad.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,Math.min(64,width/12));
        pad.setOnTouchListener((v,e)->handleDrift(e,v.getWidth(),v.getHeight()));
        if (session86>=6) {
            pad.post(() -> {
                pad87=pad.isShown() && pad.getWidth()>0 && pad.getHeight()>0 && actionPad.isShown();
                saveDrift();
            });
        }
        updateDrift();
    }

    private void updateDrift() {
        if (keysPrompt==null) return;
        for (int i=0;i<9;i++) driftCells[i].setBackgroundColor(DRIFT_PAD[i]==(driftMask&15) ? 0xff7248be : 0xff30204e);
        actionPad.setBackgroundColor((driftMask&16)!=0 ? 0xffb64263 : 0xff582653);
        keysPrompt.setBackgroundColor(driftReady && driftOverlap ? 0xff116349 : 0xff201632);
        if (session86==9 && exitButton91!=null) {
            boolean idle=driftMask==0 && driftLastEcho==0;
            boolean enabled=idle && !keysCancelled && !exitRequested91 && !driftDone;
            exitButton91.setEnabled(enabled);
            exitButton91.setBackgroundColor(enabled ? 0xff116349 : 0xff423552);
            exitButton91.setText(exitRequested91 ? "Closing…" : "Save & Exit");
            String hint=keysCancelled ? keysReason : exitError91!=null ? exitError91 :
                    exitRequested91 ? "Finishing…" : !idle ? "Lift to exit" :
                    driftHits==255 ? "Limit reached" : driftHits==0 ? "FIRE to score" : "Ready to save";
            keysPrompt.setText(playSeconds+" s  ·  "+driftHits+"/255\n"+hint);
            return;
        }
        if (timedDrift()) {
            if (directDrawV76 && cycle.requested>=0 && !cycle.running && !keysCancelled) {
                keysPrompt.setBackgroundColor(0xff924216);
                keysPrompt.setText("LIFT BOTH THUMBS\nReturn "+(firstRecovery==null ? "1" : "2")+"/2 · Wait for Resume");
                return;
            }
            keysPrompt.setBackgroundColor(driftReady ? 0xff116349 : endurancePhase==1 ? 0xff924216 : 0xff201632);
            keysPrompt.setText("Drift   ·   "+playSeconds+(shortDrift() ? " / 40 s" : " / 90 s")+"   ·   Hits "+driftHits+"\n"+enduranceHint());
            return;
        }
        String cue=keysCancelled ? keysReason : driftDone ? "Reporting…" :
                !driftOverlap ? "Hold FIRE + slide on arrows" : driftReady ? "Lift both thumbs now" :
                driftHits==0 ? "Aim below an orange target" : "Keep moving and firing";
        keysPrompt.setText("Crystal Drift   ·   Hits "+driftHits+"   ·   Shots "+driftShots+"\n"+cue);
    }

    private void cancelDrift(String reason) {
        if (driftAudio!=null) driftAudio.close();
        keysCancelled=true;
        keysReason=reason;
        for (int i=0;i<DRIFT_CODES.length;i++) if ((driftMask & (1<<i))!=0)
            wine_keyboard_event(keysHwnd,android.view.KeyEvent.ACTION_UP,DRIFT_CODES[i],0);
        directionId=actionId=-1;
        if (session86==9) requestExit91(false);
        updateDrift();
        saveDrift();
    }

    private boolean handleDrift(android.view.MotionEvent event,int width,int height) {
        if (keysCancelled || driftDone || exitRequested91) return true;
        if (directDrawV76 && cycle.requested>=0 && cycle.releasedAt<0) {
            int eventType=event.getActionMasked();
            if (eventType==android.view.MotionEvent.ACTION_CANCEL) releaseForBackground("touch cancel");
            else if (eventType==android.view.MotionEvent.ACTION_UP ||
                    (eventType==android.view.MotionEvent.ACTION_POINTER_UP && event.getPointerId(event.getActionIndex())==actionId))
                cancelDrift("FIRE lifted before Android interrupted the gesture");
            return true;
        }
        if (timedDrift() && needFreshTouch) {
            if ((directDrawV76 && !cycle.running) || endurancePhase!=3 || event.getActionMasked()!=android.view.MotionEvent.ACTION_DOWN) return true;
            needFreshTouch=false;
        }
        int action=event.getActionMasked(), index=event.getActionIndex();
        if (action==android.view.MotionEvent.ACTION_CANCEL || !validTapWindow(keysView,keysHwnd)) {
            cancelDrift("Gesture or window cancelled"); return true;
        }
        int id=event.getPointerId(index);
        if (action==android.view.MotionEvent.ACTION_DOWN || action==android.view.MotionEvent.ACTION_POINTER_DOWN) {
            if (event.getX(index)<width/2f) {
                if (directionId<0) directionId=id;
            } else if (actionId<0) {
                actionId=id;
                driftFireAt=event.getEventTime();
            }
        } else if (action==android.view.MotionEvent.ACTION_UP || action==android.view.MotionEvent.ACTION_POINTER_UP) {
            if (id==directionId) directionId=-1;
            if (id==actionId) actionId=-1;
        }
        int desired=actionId<0 ? 0 : 16;
        if (actionId>=0 && event.findPointerIndex(actionId)<0) { cancelDrift("Fire pointer lost"); return true; }
        if (directionId>=0) {
            int p=event.findPointerIndex(directionId);
            if (p<0) { cancelDrift("Direction pointer lost"); return true; }
            int col=Math.max(0,Math.min(2,(int)(event.getX(p)*6/width)));
            int row=Math.max(0,Math.min(2,(int)(event.getY(p)*3/height)));
            desired |= DRIFT_PAD[row*3+col];
        }
        if (desired==driftMask) return true;
        // Release old axes first so a direction change cannot assert opposites.
        for (int pass=0;pass<2;pass++) for (int i=0;i<DRIFT_CODES.length;i++) {
            int bit=1<<i;
            boolean down=(desired & bit)!=0;
            if (((desired^driftMask)&bit)==0 || down!=(pass==1)) continue;
            if (!wine_keyboard_event(keysHwnd,down ? android.view.KeyEvent.ACTION_DOWN :
                    android.view.KeyEvent.ACTION_UP,DRIFT_CODES[i],0)) {
                cancelDrift("Key dispatch failed"); return true;
            }
            driftMask ^= bit;
            keysSent++;
        }
        updateDrift();
        if (driftMask==0) saveDrift();
        return true;
    }

    private boolean directDrawV64;
    private TextView leftPad;
    private static final int LEFT_CODE = android.view.KeyEvent.KEYCODE_A;
    private int directionCode = RIGHT_CODE;
    private long directionStart, rightMs = -1, leftMs = -1;

    private static boolean switchScene(Bitmap image, int step) {
        if (step < 0 || step > 6 || !v51Sample(image,8,8,0) || !v51Sample(image,310,195,0)) return false;
        int x = step < 2 ? 160 : step < 4 ? 235 : 85;
        if (!v51Sample(image,x-12,102,1) || !v51Sample(image,x+12,102,2)
                || !frameColor(image.getPixel(x,102),255,255,255)) return false;
        if (step == 6 ? !v51Sample(image,x,24,2) : !frameColor(image.getPixel(x,24),255,255,255)) return false;
        int shot = step > 0 && step < 6 ? 1 : 0;
        return v51Sample(image,60,176,step == 4 ? 2 : 0)
                && v51Sample(image,160,176,step == 2 ? 2 : 0)
                && v51Sample(image,260,176,shot) && v51Sample(image,x,52,shot);
    }

    private void updateSwitch() {
        leftPad.setBackgroundColor(directionId >= 0 && directionCode == LEFT_CODE ? 0xff087362 : 0xff59349a);
        directionPad.setBackgroundColor(directionId >= 0 && directionCode == RIGHT_CODE ? 0xff087362 : 0xff59349a);
        actionPad.setBackgroundColor(actionId >= 0 ? 0xff087362 : 0xff93421b);
        String[] prompts = {"Hold ACTION and keep it down", "Keep ACTION held • Hold RIGHT",
                "Lift RIGHT only • Keep ACTION held", "Keep ACTION held • Hold LEFT",
                "Lift LEFT only • Keep ACTION held", "Now lift ACTION", "Checking all keys released…"};
        keysPrompt.setText(keysCancelled ? keysReason : keysFrames <= keysSent ? "Waiting for Windows…" : prompts[keysFrames-1]);
    }

    private boolean handleSwitch(android.view.MotionEvent event, int width) {
        if (keysCancelled || keysSent == 6) return true;
        int action = event.getActionMasked();
        if (!validTapWindow(keysView,keysHwnd) || action == android.view.MotionEvent.ACTION_CANCEL
                || event.getPointerCount() > 2) {
            cancelKeys("Touch cancelled, extra finger or window lost");
            return true;
        }
        if (action == android.view.MotionEvent.ACTION_MOVE) return true;
        int index = event.getActionIndex(), id = event.getPointerId(index);
        float x = event.getX(index);
        int third = width/3;
        boolean down = keysSent == 0 || keysSent == 1 || keysSent == 3;
        boolean actionKey = keysSent == 0 || keysSent == 5;
        if (keysSent == 0 && (action != android.view.MotionEvent.ACTION_DOWN || x < 2*third+8)) return false;
        if (keysSent > 0 && event.findPointerIndex(actionId) < 0) {
            cancelKeys("Lost ACTION finger");
            return true;
        }
        // Ignore an early or misplaced second finger and its matching lift.
        if (directionId < 0 && action == android.view.MotionEvent.ACTION_POINTER_UP && id != actionId) return true;
        if (action == android.view.MotionEvent.ACTION_POINTER_DOWN) {
            boolean onRight = x >= third+8 && x < 2*third-8;
            boolean onLeft = x >= 0 && x < third-8;
            if (keysFrames <= keysSent || !(keysSent == 1 && onRight || keysSent == 3 && onLeft)) return true;
        }
        boolean valid = keysSent == 0 || (down && action == android.view.MotionEvent.ACTION_POINTER_DOWN
                && id != actionId && directionId < 0)
                || (!down && !actionKey && action == android.view.MotionEvent.ACTION_POINTER_UP && id == directionId)
                || (keysSent == 5 && action == android.view.MotionEvent.ACTION_UP && id == actionId);
        if (!valid) { cancelKeys("Unexpected release order"); return true; }
        int code = actionKey ? ACTION_CODE : keysSent <= 2 ? RIGHT_CODE : LEFT_CODE;
        if (!wine_keyboard_event(keysHwnd,down ? android.view.KeyEvent.ACTION_DOWN : android.view.KeyEvent.ACTION_UP,code,0)) {
            cancelKeys("Wine rejected transition " + (keysSent+1));
            return true;
        }
        long now = event.getEventTime();
        if (keysSent == 0) { actionId = id; overlapStart = now; }
        else if (keysSent == 5) { actionId = -1; overlapMs = now-overlapStart; }
        else if (down) { directionId = id; directionCode = code; directionStart = now; }
        else {
            directionId = -1;
            if (code == RIGHT_CODE) rightMs = now-directionStart;
            else leftMs = now-directionStart;
        }
        keysSent++;
        saveKeys();
        updateKeys();
        return true;
    }

    private boolean directDrawV63, keysCancelled;
    private TextureView keysView;
    private int keysHwnd, keysFrames, keysSent, directionId = -1, actionId = -1;
    private long overlapStart, overlapMs = -1;
    private String keysReason = "";
    private TextView keysPrompt, directionPad, actionPad;
    private static final int RIGHT_CODE = android.view.KeyEvent.KEYCODE_D;
    private static final int ACTION_CODE = android.view.KeyEvent.KEYCODE_Z;

    private static boolean keysScene(Bitmap image, int step) {
        if (step < 0 || step > 4 || !v51Sample(image,8,8,0) || !v51Sample(image,310,195,0)) return false;
        int x = 50 + 55*step;
        if (!v51Sample(image,x-12,102,1) || !v51Sample(image,x+12,102,2)
                || !frameColor(image.getPixel(x,102),255,255,255)) return false;
        if (step == 4 ? !v51Sample(image,x,24,2) : !frameColor(image.getPixel(x,24),255,255,255)) return false;
        return v51Sample(image,80,176,step >= 1 && step <= 3 ? 2 : 0)
                && v51Sample(image,240,176,step == 2 ? 1 : 0)
                && v51Sample(image,step == 3 ? 180 : 240,102,step == 2 ? 1 : 0);
    }

    private void saveKeys() {
        try {
            org.json.JSONObject row = directDrawV64 ? readV64(this) : readV63(this);
            if (!"fixture".equals(row.getString("phase")) || row.getInt("pid") != android.os.Process.myPid()
                    || (row.getInt("hwnd") != 0 && row.getInt("hwnd") != keysHwnd)) return;
            row.put("hwnd",keysHwnd).put("frames",keysFrames).put("sent",keysSent)
                    .put("cancelled",keysCancelled).put("reason",keysReason).put("overlap",overlapMs);
            if (directDrawV64) {
                row.put("rightMs", rightMs).put("leftMs", leftMs);
                writeV64(this,row);
            } else writeV63(this,row);
        } catch (Exception e) {
            android.util.Log.w("Wine29Display","Key checkpoint failed",e);
        }
    }

    private void sampleV63Frame(TextureView view, int hwnd) {
        if (keysCancelled || keysFrames >= (directDrawV64 ? 7 : 5) || keysFrames > keysSent || !validTapWindow(view,hwnd)
                || (keysView != null && (keysView != view || keysHwnd != hwnd))) return;
        Bitmap image = null;
        try {
            image = view.getBitmap(320,205);
            if (image == null || !(directDrawV64 ? switchScene(image,keysFrames) : keysScene(image,keysFrames))) return;
            keysView = view;
            keysHwnd = hwnd;
            keysFrames++;
            saveKeys();
            desktop.post(this::updateKeys);
        } finally {
            if (image != null) image.recycle();
        }
    }

    private TextView keyLabel(String label, int width, int height, int left, int top, FrameLayout parent) {
        TextView text = new TextView(this);
        text.setText(label);
        text.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, 38);
        text.setGravity(android.view.Gravity.CENTER);
        text.setTextColor(0xffffffff);
        text.setBackgroundColor(0xff31244b);
        FrameLayout.LayoutParams box = new FrameLayout.LayoutParams(width,height);
        box.leftMargin = left;
        box.topMargin = top;
        parent.addView(text,box);
        return text;
    }

    private void updateKeys() {
        if (keysView == null || isDestroyed() || isFinishing()) return;
        if (keysPrompt == null) {
            int width = Math.min(1280,desktop.getWidth()-80);
            float scale = Math.max(1f, Math.min(width/640f,(desktop.getHeight()-438)/410f));
            keysView.setPivotX(0);
            keysView.setPivotY(0);
            keysView.setScaleX(scale);
            keysView.setScaleY(scale);
            int top = 50 + Math.round(410*scale);
            keysPrompt = keyLabel("",width,118,40,top,desktop);
            FrameLayout pad = new FrameLayout(this);
            pad.setMotionEventSplittingEnabled(false);
            int height = Math.min(320,Math.max(130,desktop.getHeight()-top-166));
            FrameLayout.LayoutParams box = new FrameLayout.LayoutParams(width,height);
            box.leftMargin = 40;
            box.topMargin = top+132;
            desktop.addView(pad,box);
            if (directDrawV64) {
                int third = width/3;
                leftPad = keyLabel("← LEFT",third-8,height,0,0,pad);
                directionPad = keyLabel("RIGHT →",third-16,height,third+8,0,pad);
                actionPad = keyLabel("ACTION",width-2*third-8,height,2*third+8,0,pad);
                pad.setOnTouchListener((v,e) -> handleSwitch(e,v.getWidth()));
            } else {
                directionPad = keyLabel("RIGHT  →",width/2-10,height,0,0,pad);
                actionPad = keyLabel("ACTION",width/2-10,height,width/2+10,0,pad);
                pad.setOnTouchListener((v,e) -> handleKeys(e,v.getWidth()));
            }
        }
        if (directDrawV64) { updateSwitch(); return; }
        directionPad.setBackgroundColor(directionId >= 0 ? 0xff087362 : 0xff59349a);
        actionPad.setBackgroundColor(actionId >= 0 ? 0xff087362 : 0xff93421b);
        String[] prompts = {"Hold RIGHT with your first finger", "Keep RIGHT held and hold ACTION with a second finger",
                "Lift ACTION only. Keep holding RIGHT", "Now lift RIGHT", "Both released • Checking Windows"};
        keysPrompt.setText(keysCancelled ? keysReason : keysFrames <= keysSent ? "Waiting for Windows…" : prompts[keysFrames-1]);
    }

    private void cancelKeys(String reason) {
        if (keysCancelled || keysSent == (directDrawV64 ? 6 : 4) || keysHwnd == 0) return;
        keysCancelled = true;
        keysReason = reason;
        if (actionId >= 0) wine_keyboard_event(keysHwnd,android.view.KeyEvent.ACTION_UP,ACTION_CODE,0);
        if (directionId >= 0) wine_keyboard_event(keysHwnd,android.view.KeyEvent.ACTION_UP,directionCode,0);
        directionId = actionId = -1;
        saveKeys();
        if (keysPrompt != null) updateKeys();
    }

    // One foreground -> stopped -> foreground cycle in the same display process.
    private static final class ReturnCycle {
        boolean armed, hidden;
        int lastSerial, freshSerial, heldMask;
        long releasedAt=-1, pausedAt=-1;
        String releaseRoute="none";
        static boolean verified(int held,int released,long request,long release,long pause,long stop,
                                long resume,int before,int after,String route) {
            return (held&16)!=0 && (released&held)==held && request>=0 && release>=request
                    && pause>=release && stop>=pause && resume-stop>=1000 && before>0 && after>before
                    && ("touch cancel".equals(route) || "onPause".equals(route));
        }

        long requested=-1;
        void observe(int phase,int seconds,int hits,boolean overlap,int echo) {
            if (phase==2 && seconds>=12 && hits>0 && overlap && (echo&16)!=0) armed=true;
        }
        boolean canRepeat(int seconds,int hits,int shots,int travel,boolean fire,boolean move,boolean neutral) {
            return running && signalSent && fresh>=0 && seconds>=24 && hits>0 && shots>=3
                    && travel>=48 && fire && move && neutral;
        }
        boolean request(long now) {
            if (!armed || requested>=0 || stopped>=0) return false;
            requested=now;
            return true;
        }
        long stopped=-1, resumed=-1, fresh=-1;
        int serial, texturesLost, texturesRestored;
        long lostAt=-1, boundAt=-1;
        boolean unbind(long now,boolean original) {
            if (!hidden || !original || stopped<0 || now<stopped || resumed>=0 || texturesLost!=0) return false;
            texturesLost++;
            lostAt=now;
            return true;
        }
        boolean bind(long now,boolean distinct) {
            if (!distinct || texturesLost!=1 || texturesRestored!=0 || resumed<lostAt || now<resumed) return false;
            texturesRestored++;
            boundAt=now;
            return true;
        }
        static boolean replacementVerified(boolean distinct,int losses,int restores,long stop,long lost,
                                           long resume,long bound,long fresh) {
            return distinct && losses==1 && restores==1 && stop>=0 && lost>=stop
                    && resume>=lost && bound>=resume && fresh>=bound;
        }
        boolean signalSent, running;
        boolean stop(long now,int frame) {
            if(stopped>=0 || signalSent) return false;
            stopped=now;
            serial=frame;
            return true;
        }
        boolean resume(long now) {
            if(stopped<0 || resumed>=0 || now<stopped) return false;
            resumed=now;
            return true;
        }
        boolean ready(long now,int frame,boolean focus,boolean neutral) {
            if(boundAt<0 || now<boundAt || !focus || !neutral || frame<=serial || signalSent) return false;
            if(fresh<0) {
                fresh=now;
                freshSerial=frame;
                serial=frame;
                return false;
            }
            return now-fresh>=500;
        }
    }
    private ReturnCycle cycle=new ReturnCycle();
    private org.json.JSONObject firstRecovery;
    private int travelAfterReturn;

    private boolean markCycle(String name) {
        if (firstRecovery!=null) name+="-2";
        try {
            File root=new File(getNoBackupFilesDir(),V76_SCRATCH);
            File drive=new File(root,"prefix/drive_c");
            if(!drive.isDirectory() || !drive.getAbsoluteFile().equals(drive.getCanonicalFile()))
                throw new IOException("Invalid private drive");
            if(!new File(drive,name).createNewFile()) throw new IOException("Duplicate signal");
            return true;
        } catch(IOException | SecurityException error) {
            cancelDrift("Lifecycle signal failed: "+name);
            return false;
        }
    }

    private SurfaceTexture originalTexture, replacementTexture;
    private int gameIndex;
    private android.view.ViewGroup.LayoutParams gameLayout;

    private void detachStoppedGame() {
        if (keysView==null || windows.get(keysHwnd)!=keysView || keysView.getParent()!=desktop
                || driftMask!=0 || (originalTexture=keysView.getSurfaceTexture())==null) {
            cancelDrift("Missing original game surface at stop"); return;
        }
        gameIndex=desktop.indexOfChild(keysView);
        gameLayout=keysView.getLayoutParams();
        desktop.removeView(keysView);
        if (!keysCancelled && cycle.texturesLost!=1) cancelDrift("Game surface did not detach at stop");
    }

    private void attachResumedGame() {
        if (cycle.texturesLost!=1 || windows.get(keysHwnd)!=keysView || keysView.getParent()!=null
                || gameIndex<0 || gameLayout==null) {
            cancelDrift("Game window changed while away"); return;
        }
        // The fixture stays paused until the replacement surface reaches Wine.
        desktop.addView(keysView,Math.min(gameIndex,desktop.getChildCount()),gameLayout);
    }

    private void releaseForBackground(String route) {
        if (keysCancelled || driftDone || cycle.releasedAt>=0) return;
        if ((driftMask & 16)==0) { cancelDrift("Missing held FIRE"); return; }
        needFreshTouch=true;
        if (!releaseDriftKeys() || !markCycle("v76-pause")) return;
        cycle.releasedAt=android.os.SystemClock.uptimeMillis();
        cycle.releaseRoute=route;
        saveDrift();
    }

    @Override protected void onStop() {
        if (directDrawV76 && !keysCancelled && !driftDone && cycle.requested>=0) {
            if (cycle.pausedAt<0 || !cycle.stop(android.os.SystemClock.uptimeMillis(),driftSerial)) {
                cancelDrift("Unexpected background stop");
            } else {
                cycle.lastSerial=driftSerial;
                if (markCycle("v76-hidden")) {
                    cycle.hidden=true;
                    detachStoppedGame();
                }
                saveDrift();
            }
        }
        super.onStop();
    }

    @Override protected void onResume() {
        super.onResume();
        if (directDrawV76 && !keysCancelled && !driftDone && cycle.pausedAt>=0) {
            long now=android.os.SystemClock.uptimeMillis();
            if (!cycle.hidden || !cycle.resume(now) || now-cycle.stopped<1000)
                cancelDrift("Return after at least one second fully stopped");
            else attachResumedGame();
        }
    }

    @Override protected void onPause() {
        if (session86==9 && keysFrames>0 && !driftDone && !exitRequested91) {
            releaseDriftKeys();
            requestExit91(false);
        }
        if (directDrawV76 && !keysCancelled && !driftDone && keysFrames>0) {
            if (cycle.requested<0 || cycle.pausedAt>=0) cancelDrift("Unexpected pause outside the test transition");
            else {
                releaseForBackground("onPause");
                cycle.pausedAt=android.os.SystemClock.uptimeMillis();
                saveDrift();
            }
        }

        if (driftAudio!=null) {
            driftAudio.close();
            if (!driftDone && !keysCancelled) cancelDrift("Audio interrupted by leaving the test");
        }
        if ((timedDrift() || directDrawV65) && driftMask!=0 && !keysCancelled) cancelDrift("Paused with held input");
        if ((directDrawV64 || directDrawV63) && (directionId >= 0 || actionId >= 0)) cancelKeys("Paused while a key was held");
        super.onPause();
    }

    private boolean handleKeys(android.view.MotionEvent event, int width) {
        if (keysCancelled || keysSent == 4) return true;
        int action = event.getActionMasked();
        if (!validTapWindow(keysView,keysHwnd) || action == android.view.MotionEvent.ACTION_CANCEL
                || event.getPointerCount() > 2) {
            cancelKeys("Touch cancelled, extra finger or window lost");
            return true;
        }
        if (action == android.view.MotionEvent.ACTION_MOVE) return true;
        int index = event.getActionIndex(), id = event.getPointerId(index);
        float x = event.getX(index);
        boolean actionKey = keysSent == 1 || keysSent == 2;
        boolean down = keysSent < 2;
        if (keysSent == 0 && (action != android.view.MotionEvent.ACTION_DOWN || x >= width/2-10)) return false;
        if (keysSent == 1 && action == android.view.MotionEvent.ACTION_POINTER_DOWN
                && (x < width/2+10 || keysFrames < 2)) return true;
        if (keysSent == 1 && action == android.view.MotionEvent.ACTION_POINTER_UP && id != directionId) return true;
        boolean valid = keysSent == 0 || (keysSent == 1 && action == android.view.MotionEvent.ACTION_POINTER_DOWN
                && id != directionId && event.findPointerIndex(directionId) >= 0)
                || (keysSent == 2 && action == android.view.MotionEvent.ACTION_POINTER_UP && id == actionId
                    && event.findPointerIndex(directionId) >= 0)
                || (keysSent == 3 && action == android.view.MotionEvent.ACTION_UP && id == directionId);
        if (!valid) { cancelKeys("Unexpected release order"); return true; }
        if (!wine_keyboard_event(keysHwnd,down ? android.view.KeyEvent.ACTION_DOWN : android.view.KeyEvent.ACTION_UP,
                actionKey ? ACTION_CODE : RIGHT_CODE,0)) {
            cancelKeys("Wine rejected transition " + (keysSent+1));
            return true;
        }
        if (keysSent == 0) directionId = id;
        if (keysSent == 1) { actionId = id; overlapStart = event.getEventTime(); }
        if (keysSent == 2) { actionId = -1; overlapMs = event.getEventTime()-overlapStart; }
        if (keysSent == 3) directionId = -1;
        keysSent++;
        saveKeys();
        updateKeys();
        return true;
    }

    private boolean directDrawV62, dragDown, dragUp, dragCancelled;
    private int dragFrames, dragHwnd, dragMoves;
    private TextureView dragView;

    private TextView dragGuide;
    private final TextView[] railLabels = new TextView[2];
    private boolean outsideRail;
    private int edgeTrips, pointerId;
    private String dragEnd = "pending";
    private long pressTime, pressDispatch, gestureMs = -1, dispatchMs = -1, firstMoveMs = -1;
    private int dragZones, dragX, dragY;
    private boolean holdElapsed, greenCue;
    private int greenCount;
    private TextView aim;
    private static final int SAFE_RADIUS = 45;

    private static String dragCue(int frames, boolean down, boolean ended, boolean elapsed, int x, int y) {
        if (frames == 5) return "Drop seen • Waiting for Windows";
        if (ended) return "Gesture ended • Waiting for Windows";
        if (!down) return "Press and hold the left diamond";
        if (frames == 4) {
            int dx = x - 540, dy = y - 204;
            if (dx*dx + dy*dy <= SAFE_RADIUS*SAFE_RADIUS) return "LIFT NOW • Straight off";
            if (Math.abs(dy) > Math.abs(dx))
                return dy > 0 ? "Keep holding • Move UP ↑" : "Keep holding • Move DOWN ↓";
            return dx > 0 ? "Keep holding • Move LEFT ←" : "Keep holding • Move RIGHT →";
        }
        if (y > 259) return "Keep holding • Move UP ↑";
        if (y < 149) return "Keep holding • Move DOWN ↓";
        if (frames < 2 || !elapsed) return "HOLD • Keep your finger down";
        if (frames == 2) return x > 315 ? "Slide back to 1 and pause" : "Slide to 1 and pause";
        return x > 470 ? "Slide back to 2 and pause" : "Slide to 2 and pause";
    }

    private void updateDragGuide() {
        if (dragFrames == 0 || desktop == null || isFinishing() || isDestroyed()) return;
        if (dragGuide == null) {
            // Scale presentation only. Android inverse-transforms touch into Wine's 640x410 view.
            // Guides are sibling views, excluded from TextureView.getBitmap().
            float scale = Math.max(1f, Math.min(2f, Math.min((desktop.getWidth()-80)/640f,
                    (desktop.getHeight()-240)/410f)));
            dragView.setPivotX(0);
            dragView.setPivotY(0);
            dragView.setScaleX(scale);
            dragView.setScaleY(scale);
            for (int i = 0; i < 2; i++) {
                TextView label = railLabels[i] = new TextView(this);
                label.setClickable(false);
                label.setText(i == 0 ? "1" : "2");
                label.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, 38);
                label.setGravity(android.view.Gravity.CENTER);
                label.setTextColor(0xffffffff);
                label.setBackgroundColor(0xde553680);
                FrameLayout.LayoutParams box = new FrameLayout.LayoutParams(90,64);
                box.leftMargin = 40 + Math.round(scale * (i == 0 ? 240 : 400)) - 45;
                box.topMargin = 40 + Math.round(scale * 204) - 32;
                desktop.addView(label, box);
            }
            dragGuide = new TextView(this);
            dragGuide.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, 36);
            dragGuide.setGravity(android.view.Gravity.CENTER);
            dragGuide.setTextColor(0xffffffff);
            dragGuide.setBackgroundColor(0xff31244b);
            dragGuide.setPadding(12,16,12,16);
            FrameLayout.LayoutParams box = new FrameLayout.LayoutParams(Math.round(scale * 640), FrameLayout.LayoutParams.WRAP_CONTENT);
            box.leftMargin = 40;
            box.topMargin = 52 + Math.round(scale * 410);
            desktop.addView(dragGuide, box);
            // High-contrast duplicate above the rail remains visible beyond the finger.
            aim = new TextView(this);
            aim.setGravity(android.view.Gravity.CENTER);
            aim.setTextColor(0xffffffff);
            aim.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, 36);
            aim.setClickable(false);
            FrameLayout.LayoutParams top = new FrameLayout.LayoutParams(Math.round(scale * 640), 80);
            top.leftMargin = 40;
            top.topMargin = 40;
            desktop.addView(aim, top);
        }
        for (int i = 0; i < 2; i++)
            railLabels[i].setVisibility(dragFrames >= 3+i ? TextView.INVISIBLE : TextView.VISIBLE);
        String cue = outsideRail && !dragCancelled && !dragUp ? "Slide back onto the line without lifting" : dragCue(dragFrames, dragDown, dragUp || dragCancelled, holdElapsed, dragX, dragY);
        boolean ready = cue.startsWith("LIFT");
        if (ready && !greenCue) {
            greenCount++;
            dragView.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
        }
        greenCue = ready;
        if (!cue.contentEquals(dragGuide.getText())) {
            dragGuide.setText(cue);
            aim.setText(cue);
            int color = ready ? 0xff086842 : 0xff31244b;
            aim.setBackgroundColor(color);
            dragGuide.setBackgroundColor(color);
        }
    }

    private void saveDrag(int frames, int hwnd) {
        try {
            org.json.JSONObject row = readV62(this);
            if (!"fixture".equals(row.getString("phase")) || row.getInt("pid") != android.os.Process.myPid()
                    || row.getInt("frames") != dragFrames || row.getInt("hwnd") != dragHwnd) return;
            row.put("frames", frames).put("hwnd", hwnd).put("down", dragDown)
                    .put("moves", dragMoves).put("up", dragUp).put("cancelled", dragCancelled);
            row.put("gestureMs", gestureMs).put("dispatchMs", dispatchMs).put("firstMoveMs", firstMoveMs)
                    .put("zones", dragZones).put("x", dragX).put("y", dragY);
            row.put("edgeTrips", edgeTrips).put("dragEnd", dragEnd);
            row.put("greenCount", greenCount).put("greenBeforeEnd", greenCue);
            writeV62(this, row);
            dragFrames = frames;
            dragHwnd = hwnd;
            desktop.post(this::updateDragGuide);
        } catch (Exception e) {
            android.util.Log.w("Wine29Display", "V62 checkpoint failed", e);
        }
    }

    private static boolean insideDragView(float x, float y) {
        return x >= 0 && x < 640 && y >= 0 && y < 410;
    }

    private boolean forwardDrag(TextureView view, int hwnd, android.view.MotionEvent event) {
        if (view != dragView || hwnd != dragHwnd || dragUp || dragCancelled) return false;
        int action = event.getActionMasked();
        int x = (int)event.getX(), y = (int)event.getY();
        boolean single = validTapWindow(view, hwnd) && event.getPointerCount() == 1
                && (event.getButtonState() & ~1) == 0 && (!dragDown || event.getPointerId(0) == pointerId);
        boolean inside = insideDragView(event.getX(), event.getY());
        boolean valid = single && inside;
        if (!dragDown) {
            int dx = x-100, dy = y-204;
            if (!valid || action != android.view.MotionEvent.ACTION_DOWN || dragFrames != 1
                    || dx*dx + dy*dy > 8100) return false;
            dragDown = wine_motion_event(hwnd, action, view.getLeft()+x, view.getTop()+y, 1, 0);
            if (dragDown) {
                pointerId = event.getPointerId(0);
                pressTime = event.getEventTime();
                pressDispatch = android.os.SystemClock.uptimeMillis();
                dragX = x;
                dragY = y;
                saveDrag(dragFrames, hwnd);
                view.postDelayed(() -> {
                    holdElapsed = true;
                    updateDragGuide();
                }, 900);
            }
            return dragDown;
        }
        if (single && action == android.view.MotionEvent.ACTION_MOVE) {
            // Keep capture across excursions, without sending off-window or fabricated points.
            if (!inside) {
                if (!outsideRail) edgeTrips++;
                outsideRail = true;
                updateDragGuide();
                return true;
            }
            outsideRail = false;
            if (wine_motion_event(hwnd, action, view.getLeft()+x, view.getTop()+y, 1, 0)) {
                if (dragMoves++ == 0) firstMoveMs = event.getEventTime() - pressTime;
                dragX = x;
                dragY = y;
                if (x >= 170 && x <= 315) dragZones |= 1;
                if (x >= 325 && x <= 470) dragZones |= 2;
                updateDragGuide();
            }
            return true;
        }
        gestureMs = event.getEventTime() - pressTime;
        dispatchMs = android.os.SystemClock.uptimeMillis() - pressDispatch;
        if (valid && action == android.view.MotionEvent.ACTION_UP) {
            dragUp = wine_motion_event(hwnd, action, view.getLeft()+x, view.getTop()+y, 0, 0);
            if (dragUp) {
                dragX = x;
                dragY = y;
            }
        }
        dragEnd = dragUp ? "up" : action == android.view.MotionEvent.ACTION_CANCEL ? "Android cancel"
                : !single ? "window, pointer or buttons changed"
                : action != android.view.MotionEvent.ACTION_UP ? "unexpected action"
                : !inside ? "lift outside window" : "Wine rejected up";
        if (!dragUp) {
            dragCancelled = true;
            wine_motion_event(hwnd, android.view.MotionEvent.ACTION_CANCEL, 0, 0, 0, 0);
        }
        saveDrag(dragFrames, hwnd);
        return true;
    }

    // Locate the phase marker independently of touch coordinates, then check the sprite below it.
    private static boolean dragScene(Bitmap image, int step) {
        if (step < 0 || step > 4 || !v51Sample(image,8,8,0) || !v51Sample(image,310,195,0)) return false;
        int first = -1, last = -1;
        for (int x = 40; x <= 280; x++) {
            boolean match = step == 0 ? frameColor(image.getPixel(x,24),255,255,255)
                    : v51Sample(image,x,24,step == 4 ? 2 : 1);
            if (!match) continue;
            if (first == -1) first = x;
            else if (last != x-1) return false;
            last = x;
        }
        if (last-first < 10 || last-first > 13) return false;
        int c = (first+last+1)/2;
        if (!v51Sample(image,c-12,102,1) || !v51Sample(image,c+12,102,2)
                || !frameColor(image.getPixel(c,102),255,255,255)) return false;
        switch (step) {
            case 0: return c == 50 && frameColor(image.getPixel(230,90),255,255,255);
            case 1: return c >= 50 && c <= 82;
            case 2: return c >= 85 && c <= 157;
            case 3: return c >= 163 && c <= 235;
            case 4: return c == 270 && v51Sample(image,230,90,0) && v51Sample(image,50,90,0);
            default: return false;
        }
    }

    private void sampleV62Frame(TextureView view, int hwnd) {
        if (!validTapWindow(view, hwnd) || dragFrames >= 5 || dragCancelled
                || (dragFrames > 0 && (view != dragView || hwnd != dragHwnd || !dragDown))
                || (dragFrames >= 2 && dragMoves == 0) || (dragFrames == 4) != dragUp) return;
        Bitmap image = null;
        try {
            image = view.getBitmap(320,205);
            if (image == null || !dragScene(image, dragFrames)) return;
            saveDrag(dragFrames+1, hwnd);
            if (dragFrames > 0) dragView = view;
        } finally {
            if (image != null) image.recycle();
        }
    }

    private boolean directDrawV58, tapHeld;
    private TextureView tapView;
    private int tapHwnd, tapFrames, tapReleases;

    private boolean validTapWindow(TextureView view, int hwnd) {
        return hwnd != 0 && hwnd != desktopHwnd && windows.get(hwnd) == view
                && view.isShown() && view.isAvailable() && !isFinishing() && !isDestroyed()
                && view.getLeft() == 40 && view.getTop() == 40
                && view.getWidth() == 640 && view.getHeight() == 410
                && (tapView == null || (tapView == view && tapHwnd == hwnd));
    }

    private static boolean insideTarget(int frames, int x, int y) {
        if (frames < 1 || frames > 2 || x < 0 || x >= 640 || y < 0 || y >= 410) return false;
        int dx = x - (frames == 1 ? 510 : 130), dy = y - 204;
        return dx * dx + dy * dy <= 90 * 90;
    }

    private boolean forwardTap(TextureView view, int hwnd, android.view.MotionEvent event) {
        if (tapView != view || tapHwnd != hwnd || !validTapWindow(view, hwnd)
                || tapFrames != tapReleases + 1 || tapFrames > 2) return false;
        int action = event.getActionMasked();
        int x = (int)event.getX(), y = (int)event.getY();
        boolean hit = event.getPointerCount() == 1 && insideTarget(tapFrames, x, y);
        if (action == android.view.MotionEvent.ACTION_DOWN) {
            if (!hit || (event.getButtonState() & ~1) != 0) return false;
            tapHeld = wine_motion_event(hwnd, action, view.getLeft()+x, view.getTop()+y, 1, 0);
            if (tapHeld) {
                try {
                    org.json.JSONObject row = readV58(this);
                    if ("fixture".equals(row.getString("phase")) && row.getInt("pid") == android.os.Process.myPid()
                            && row.getInt("hwnd") == hwnd && row.getInt("frames") == tapFrames) {
                        row.put("downMask", row.optInt("downMask", 0) | (1 << (tapFrames - 1)));
                        writeV58(this, row);
                    }
                } catch (Exception e) {
                    android.util.Log.w("Wine29Display", "V58 down checkpoint failed", e);
                }
            }
            return tapHeld;
        }
        if (!tapHeld) return false;
        if (action == android.view.MotionEvent.ACTION_MOVE && hit) return true;
        tapHeld = false;
        if (action != android.view.MotionEvent.ACTION_UP || !hit) {
            // Wine maps cancellation to a release. Keep it outside both targets.
            wine_motion_event(hwnd, android.view.MotionEvent.ACTION_CANCEL, 0, 0, 0, 0);
            return true;
        }
        if (wine_motion_event(hwnd, action, view.getLeft()+x, view.getTop()+y, 0, 0)) {
            tapReleases++;
            try {
                org.json.JSONObject row = readV58(this);
                if ("fixture".equals(row.getString("phase")) && row.getInt("pid") == android.os.Process.myPid()
                        && row.getInt("frames") == tapFrames && row.getInt("hwnd") == hwnd) {
                    row.put("releases", tapReleases);
                    writeV58(this, row);
                }
            } catch (Exception e) {
                android.util.Log.w("Wine29Display", "V58 release checkpoint failed", e);
            }
        }
        return true;
    }

    // At half resolution the three columns are left target, start, right target.
    private static boolean tapScene(Bitmap image, int step) {
        if (step < 0 || step > 2 || !v51Sample(image,8,8,0) || !v51Sample(image,310,195,0)) return false;
        int diamond = step == 0 ? 160 : step == 1 ? 255 : 65;
        int target = step == 0 ? 255 : step == 1 ? 65 : -1;
        for (int x = 65; x <= 255; x += 95) {
            if (x == diamond) {
                int left = step == 1 ? 2 : 1;
                if (!v51Sample(image,x-12,102,left) || !v51Sample(image,x+12,102,3-left)
                        || !frameColor(image.getPixel(x,102),255,255,255)) return false;
            } else if (x == target) {
                if (!frameColor(image.getPixel(x-12,102),255,255,255)
                        || !frameColor(image.getPixel(x+12,102),255,255,255)
                        || !frameColor(image.getPixel(x,72),255,255,255)) return false;
            } else if (!v51Sample(image,x-12,102,0) || !v51Sample(image,x+12,102,0)
                    || !v51Sample(image,x,102,0)) return false;
        }
        return true;
    }

    private void sampleV58Frame(TextureView view, int hwnd) {
        if (!validTapWindow(view, hwnd) || tapFrames > 2 || tapFrames != tapReleases) return;
        Bitmap image = null;
        try {
            image = view.getBitmap(320,205);
            if (image == null || !tapScene(image, tapFrames)) return;
            org.json.JSONObject row = readV58(this);
            if (!"fixture".equals(row.getString("phase")) || row.getInt("pid") != android.os.Process.myPid()
                    || row.getInt("frames") != tapFrames || row.optInt("releases",0) != tapReleases
                    || (tapFrames > 0 && row.getInt("hwnd") != hwnd)) return;
            row.put("frames", tapFrames + 1);
            row.put("hwnd", hwnd);
            writeV58(this, row);
            tapView = view;
            tapHwnd = hwnd;
            tapFrames++;
        } catch (Exception e) {
            android.util.Log.w("Wine29Display", "V58 frame checkpoint failed", e);
        } finally {
            if (image != null) image.recycle();
        }
    }

    private boolean directDrawV56;
    private TextureView motionView;
    private int motionHwnd, motionLast = -1;
    private long motionMask, motionStarted;

    // Decode position independently of the expected next frame. A gap must
    // stay visible in the report even when all later updates are correct.
    private static int motionPosition(Bitmap image) {
        if (!v51Sample(image, 8, 8, 0) || !v51Sample(image, 310, 195, 0)) return -1;
        int found = -1;
        for (int step = 0; step < 48; step++) {
            int row = step / 16, col = step % 16;
            int x = 25 + 18 * (row == 1 ? 15 - col : col);
            int y = 55 + 45 * row;
            if (v51Sample(image, x-4, y, 0) && v51Sample(image, x+4, y, 0)
                    && v51Sample(image, x, y, 0)) continue;
            int left = (step / 6) % 2 == 0 ? 1 : 2;
            if (found >= 0 || !v51Sample(image, x-4, y, left)
                    || !v51Sample(image, x+4, y, 3-left)
                    || !frameColor(image.getPixel(x, y), 255, 255, 255)) return -1;
            found = step;
        }
        return found;
    }

    private void sampleV56Frame(TextureView view, int hwnd) {
        if (hwnd == 0 || hwnd == desktopHwnd || windows.get(hwnd) != view
                || !view.isShown() || !view.isAvailable() || isFinishing() || isDestroyed()
                || view.getLeft() != 40 || view.getTop() != 40
                || view.getWidth() != 640 || view.getHeight() != 410
                || (motionView != null && (motionView != view || motionHwnd != hwnd))) return;
        Bitmap image = null;
        try {
            image = view.getBitmap(320, 205);
            if (image == null) return;
            int step = motionPosition(image);
            if (step == motionLast || (step < 0 && motionLast < 0)) return;
            org.json.JSONObject row = readV56(this);
            if (!"fixture".equals(row.getString("phase")) || row.getInt("pid") != android.os.Process.myPid()
                    || row.optLong("mask", 0) != motionMask) return;
            if (step < 0 || step < motionLast) {
                String key = step < 0 ? "unmatched" : "reversed";
                row.put(key, row.optInt(key, 0) + 1);
                writeV56(this, row);
                return;
            }
            long now = android.os.SystemClock.elapsedRealtime();
            long updated = motionMask | (1L << step);
            if (motionLast < 0) motionStarted = now;
            row.put("spanMs", now - motionStarted);
            row.put("mask", updated);
            row.put("frames", Long.bitCount(updated));
            row.put("hwnd", hwnd);
            writeV56(this, row);
            motionView = view;
            motionHwnd = hwnd;
            motionLast = step;
            motionMask = updated;
        } catch (Exception failure) {
            android.util.Log.w("Wine29Display", "V56 motion sampling failed", failure);
        } finally {
            if (image != null) image.recycle();
        }
    }

    private void sampleV55Frame(TextureView view, int hwnd) {
        if (v55Frames >= 2 || hwnd == 0 || hwnd == desktopHwnd || windows.get(hwnd) != view
                || !view.isShown() || !view.isAvailable() || isFinishing() || isDestroyed()
                || view.getLeft() != 40 || view.getTop() != 40
                || view.getWidth() != 640 || view.getHeight() != 410
                || (v55Frames != 0 && (v55Hwnd != hwnd || v55View != view))) return;
        Bitmap sample = null;
        try {
            sample = view.getBitmap(64, 64);
            if (sample == null) return;
            // Coordinates are interior to each panel, border and center divider.
            int left = v55Frames == 0 ? 1 : 2;
            int right = v55Frames == 0 ? 2 : 1;
            boolean match = v51Sample(sample, 2, 2, 0) && v51Sample(sample, 61, 60, 0)
                    && v51Sample(sample, 32, 32, 0) && v51Sample(sample, 2, 32, 0)
                    && v51Sample(sample, 14, 19, left) && v51Sample(sample, 24, 44, left)
                    && v51Sample(sample, 40, 19, right) && v51Sample(sample, 50, 44, right);
            if (!match) return;
            org.json.JSONObject row = readV55(this);
            if (!"fixture".equals(row.getString("phase")) || row.getInt("pid") != android.os.Process.myPid()
                    || row.getInt("frames") != v55Frames) return;
            row.put("frames", v55Frames + 1);
            row.put("hwnd", hwnd);
            writeV55(this, row);
            v55Hwnd = hwnd;
            v55View = view;
            v55Frames++;
        } catch (Exception failure) {
            android.util.Log.w("Wine29Display", "V55 Android frame evidence unavailable", failure);
        } finally {
            if (sample != null) sample.recycle();
        }
    }

    // V51 evidence is only collected on an actual Android texture update, never
    // from a posted timer, and never from the desktop or another HWND.
    private void sampleV51Frame(TextureView view, int hwnd) {
        if (v51Frames >= 2 || hwnd == 0 || hwnd == desktopHwnd || windows.get(hwnd) != view
                || !view.isShown() || !view.isAvailable() || isFinishing() || isDestroyed()
                || view.getLeft() != 40 || view.getTop() != 40
                || view.getWidth() != 640 || view.getHeight() != 410
                || (v51Frames != 0 && (v51Hwnd != hwnd || v51View != view))) return;
        Bitmap sample = null;
        try {
            sample = view.getBitmap(64, 64);
            if (sample == null) return;
            // Both transparent holes, both borders, and both sprite positions
            // are sampled in one posted buffer. Old position must be base teal.
            boolean match = v51Sample(sample,2,2,0) && v51Sample(sample,62,60,0)
                && v51Sample(sample,18,25,0) && v51Sample(sample,10,16,0)
                && v51Sample(sample,44,43,0) && v51Sample(sample,36,35,0)
                && v51Sample(sample,14,22,v51Frames == 0 ? 1 : 0)
                && v51Sample(sample,22,22,v51Frames == 0 ? 2 : 0)
                && v51Sample(sample,40,40,v51Frames == 1 ? 1 : 0)
                && v51Sample(sample,48,40,v51Frames == 1 ? 2 : 0);
            if (!match) return;
            org.json.JSONObject row = readV51(this);
            if (!"fixture".equals(row.getString("phase")) || row.getInt("pid") != android.os.Process.myPid()
                    || row.getInt("frames") != v51Frames) return;
            row.put("frames", v51Frames + 1);
            row.put("hwnd", hwnd);
            writeV51(this, row);
            v51Hwnd = hwnd;
            v51View = view;
            v51Frames++;
        } catch (Exception failure) {
            android.util.Log.w("Wine29Display", "V51 Android frame evidence unavailable", failure);
        } finally {
            if (sample != null) sample.recycle();
        }
    }

    private static boolean v51Sample(Bitmap sample, int x, int y, int color) {
        int rgb = sample.getPixel(x, y);
        if (color == 1) return frameColor(rgb,239,139,50);
        if (color == 2) return frameColor(rgb,124,64,192);
        return frameColor(rgb,26,175,160);
    }

    private void samplePostedFrame(TextureView view, int hwnd) {
        if (timedDrift() || directDrawV65 || directDrawV64 || directDrawV63) return;
        if (directDrawV62) return;
        if (directDrawV58) return;
        if (directDrawV56) return;
        if (directDrawV55) return;
        if (directDrawV49 || directDrawV50 || directDrawV51 || directDrawV52) return;
        if (directDrawV54 || directDrawV53) return;
        if (windows.get(hwnd) != view || !view.isShown()) return;
        if (hwnd == popupWindow) {
            if (popupShown || !view.isAvailable() || isFinishing() || isDestroyed()) return;
            long time = android.os.SystemClock.uptimeMillis();
            if (time - popupReadAt < 120) return;
            popupReadAt = time;
            Bitmap sample = null;
            try {
                sample = view.getBitmap(64, 64);
                if (sample == null) return;
                int rgb = sample.getPixel(8, 8);
                if (Math.abs(android.graphics.Color.red(rgb) - 32) <= 8 &&
                        Math.abs(android.graphics.Color.green(rgb) - 104) <= 8 &&
                        Math.abs(android.graphics.Color.blue(rgb) - 224) <= 8) {
                    popupShown = true;
                    recordWindowStage("Popup blue frame VERIFIED on separate hwnd " + Integer.toHexString(hwnd)
                            + " (cycle " + (completedPopupCycles + 1) + ").");
                }
            } catch (RuntimeException failure) {
                android.util.Log.w("Wine29Display", "Popup sample unavailable", failure);
            } finally {
                if (sample != null) sample.recycle();
            }
            return;
        }
        // The desktop can have its own SurfaceTexture. Only sample
        // an actual, sized child window after Android posts a frame.
        if (presentedTeal && hwnd == inputWindow && !presentedResize &&
                view.getLeft() == 64 && view.getTop() == 70 &&
                view.getWidth() == 720 && view.getHeight() == 480 &&
                view.isAvailable() && !isFinishing() && !isDestroyed()) {
            Bitmap resizedFrame = null;
            long time = android.os.SystemClock.uptimeMillis();
            if (time - lastFrameReadbackAt < 250) return;
            lastFrameReadbackAt = time;
            try {
                resizedFrame = view.getBitmap(64, 64);
                if (resizedFrame == null) return;
                int patch = resizedFrame.getPixel(62, 60);
                int base = resizedFrame.getPixel(2, 2);
                if (Math.abs(android.graphics.Color.red(patch) - 240) <= 8 &&
                        Math.abs(android.graphics.Color.green(patch) - 128) <= 8 &&
                        Math.abs(android.graphics.Color.blue(patch) - 32) <= 8 &&
                        Math.abs(android.graphics.Color.red(base) - 16) <= 8 &&
                        Math.abs(android.graphics.Color.green(base) - 192) <= 8 &&
                        Math.abs(android.graphics.Color.blue(base) - 160) <= 8) {
                    presentedResize = true;
                    recordWindowStage("Android resized frame VERIFIED: same hwnd, 720x480 at 64,70; new orange region and teal base.");
                }
            } catch (RuntimeException failure) {
                android.util.Log.w("Wine29Display", "Resized frame unavailable", failure);
            } finally {
                if (resizedFrame != null) resizedFrame.recycle();
            }
            return;
        }
        if (presentedResize && hwnd == inputWindow && animationFrames < ANIMATION_FRAMES &&
                view.getLeft() == 64 && view.getTop() == 70 &&
                view.getWidth() == 720 && view.getHeight() == 480 &&
                view.isAvailable() && !isFinishing() && !isDestroyed()) {
            Bitmap moving = null;
            long time = android.os.SystemClock.uptimeMillis();
            if (time - lastFrameReadbackAt < 250) return;
            lastFrameReadbackAt = time;
            try {
                moving = view.getBitmap(64, 64);
                if (moving == null) return;
                boolean match = frameColor(moving.getPixel(2, 2), 16, 192, 160) &&
                        frameColor(moving.getPixel(62, 60), 240, 128, 32);
                for (int slot = 0; slot < ANIMATION_FRAMES && match; ++slot) {
                    int x = (96 + 100 * slot) * 64 / 720;
                    int pixel = moving.getPixel(x, 60);
                    match = slot == animationFrames ? frameColor(pixel, 224, 48, 112) :
                            frameColor(pixel, 16, 192, 160);
                }
                if (match) {
                    ++animationFrames;
                    recordWindowStage("Android animated frame VERIFIED " + animationFrames +
                            "/" + ANIMATION_FRAMES + ": new sprite position and cleared prior slots.");
                    if (animationFrames == ANIMATION_FRAMES)
                        recordWindowStage("Android continuous frame sequence VERIFIED: 6/6 in order.");
                }
            } catch (RuntimeException failure) {
                android.util.Log.w("Wine29Display", "Animated frame unavailable", failure);
            } finally {
                if (moving != null) moving.recycle();
            }
            return;
        }
        if (hwnd == desktopHwnd || presentedTeal || (presentedPurpleWindow && (!inputReleased || hwnd != inputWindow)) || isFinishing()
                || isDestroyed() || !view.isAvailable()
                || view.getWidth() < 16 || view.getHeight() < 16) return;
        // Frame callbacks may arrive rapidly; avoid repeated blocking GPU
        // readbacks on the Android UI thread while a window is animating.
        long now = android.os.SystemClock.uptimeMillis();
        if (now - lastFrameReadbackAt < 250) return;
        lastFrameReadbackAt = now;
        Bitmap frame = null;
        try {
            // Small, bounded GPU readback. No screenshot or game data is stored.
            frame = view.getBitmap(64, 64);
            if (frame == null) return;
            int pixel = frame.getPixel(8, 8) & 0x00ffffff;
            if (inputReleased && hwnd == inputWindow && releaseCount >= 5 && completedPopupCycles == REQUIRED_POPUP_CYCLES &&
                    popupShown && popupReleased && popupClosed && ownerReleased &&
                    Math.abs(((pixel >> 16) & 255) - 16) <= 8 &&
                    Math.abs(((pixel >> 8) & 255) - 192) <= 8 &&
                    Math.abs((pixel & 255) - 160) <= 8) {
                presentedTeal = true;
                recordWindowStage("Android input response VERIFIED: teal frame after release.");
                return;
            }
            if (presentedPurpleWindow) {
                if (!reportedResponseSample) {
                    reportedResponseSample = true;
                    recordWindowStage(String.format(java.util.Locale.ROOT,
                            "First Android sample after release RGB #%06X.", pixel));
                }
                return;
            }
            if (Math.abs(((pixel >> 16) & 255) - 124) <= 8
                    && Math.abs(((pixel >> 8) & 255) - 64) <= 8
                    && Math.abs((pixel & 255) - 192) <= 8) {
                inputWindow = hwnd;
                presentedPurpleWindow = true;
                view.post(() -> showFormKeyboard(view, hwnd));
                android.widget.Toast.makeText(WineActivity.this,
                        "Enter 42, tap 1, OK, tap 1 again, OK, then 2", android.widget.Toast.LENGTH_LONG).show();
                recordWindowStage("Android presentation VERIFIED: the Wine29 x64 "
                        + "window posted a purple RGB frame. "
                        + "Win32 screen-DC readback is a separate gate.");
            } else if (!sampledWindowFrame) {
                sampledWindowFrame = true;
                recordWindowStage(String.format(java.util.Locale.ROOT,
                        "Android posted a Wine29 window frame, sampled RGB #%06X "
                        + "(expected #7C40C0).", pixel));
            }
        } catch (RuntimeException failure) {
            android.util.Log.w("Wine29Display", "Could not sample window frame", failure);
        } finally {
            if (frame != null) frame.recycle();
        }
    }

    public void destroyWindow(int hwnd) {
        runOnUiThread(() -> {
            TextureView view = windows.get(hwnd);
            if (view == null) return;
            if(gui93!=0) {
                owners93.delete(hwnd);
                if(dialog93==hwnd) {
                    dialog93=0;
                    if(sampledDialog93==hwnd && dismiss93) note93("dialog closed",true);
                    guidance93("Dialog closed. Tap Exit to finish.");
                }
                if(main93==hwnd) main93=0;
                desktop.post(this::fit93);
            }
            if (hwnd == popupWindow && popupWindow != 0) {
                popupWindow = 0;
                popupClosed = true;
                lastFrameReadbackAt = 0;
                inputHeld = false;
                if (popupShown && popupReleased) {
                    ++completedPopupCycles;
                    recordWindowStage("Popup window destroyed. Verified cycle " + completedPopupCycles + ".");
                    android.widget.Toast.makeText(WineActivity.this,
                            completedPopupCycles < REQUIRED_POPUP_CYCLES
                                    ? "Popup closed — tap 1 again" : "Popup closed — tap 2 on original window",
                            android.widget.Toast.LENGTH_SHORT).show();
                } else {
                    recordWindowStage("Popup window destroyed without verified frame and release.");
                }
            }
            windows.remove(hwnd);
            if (view.getParent() == desktop) desktop.removeView(view);
        });
    }

    public void windowPosChanged(int hwnd, int flags, int after, int owner, int style,
            int left, int top, int right, int bottom,
            int clientLeft, int clientTop, int clientRight, int clientBottom,
            int visibleLeft, int visibleTop, int visibleRight, int visibleBottom) {
        runOnUiThread(() -> {
            TextureView view = windows.get(hwnd);
            if (view == null) return;
            FrameLayout.LayoutParams layout = new FrameLayout.LayoutParams(
                    Math.max(1, right - left), Math.max(1, bottom - top));
            layout.leftMargin = left;
            layout.topMargin = top;
            // WS_CHILD controls share their parent's Wine GDI surface.
            if (hwnd != desktopHwnd && ((style & 0x40000000) != 0 ||
                    (style & WS_VISIBLE) == 0 || right <= left || bottom <= top)) {
                if (view.getParent() != null) view.setVisibility(TextureView.INVISIBLE);
                return;
            }
            if (presentedPurpleWindow && hwnd != inputWindow && hwnd != desktopHwnd &&
                    owner == inputWindow && popupWindow == 0 && completedPopupCycles < REQUIRED_POPUP_CYCLES &&
                    right - left == 480 && bottom - top == 260) {
                popupWindow = hwnd;
                popupShown = popupReleased = popupClosed = ownerReleased = false;
                popupReadAt = 0;
                recordWindowStage("Popup owned by original Wine window (cycle "
                        + (completedPopupCycles + 1) + ").");
                for (int delay : new int[]{160, 380, 760, 1300, 2100, 3200})
                    view.postDelayed(() -> samplePostedFrame(view, hwnd), delay);
            }
            if (view.getParent() == null) desktop.addView(view, layout);
            else view.setLayoutParams(layout);
            view.setVisibility(TextureView.VISIBLE);
            if(gui93!=0 && hwnd!=desktopHwnd) {
                owners93.put(hwnd,owner);
                String geometry=Integer.toHexString(hwnd)+" "+(right-left)+"x"+(bottom-top)
                        +" owner "+Integer.toHexString(owner)+" style "+Integer.toHexString(style);
                if(main93==0 && mainCandidate93(style,owner,right-left,bottom-top)) {
                    main93=hwnd;
                    note93("main target",geometry);
                    guidance93("Tap About. Look for Transmission Zero.");
                } else if(dialog93==0 && dialogCandidate93(style,owner,main93)) {
                    dialog93=hwnd;
                    clientWidth93=clientHeight93=-1;
                    regionSamples93=0;
                    for(int delay:new int[]{220,950,2400})
                        view.postDelayed(()->measure93(view,hwnd),delay);
                    dismiss93=false;
                    note93("dialog target",geometry);
                    view.bringToFront();
                    guidance93("Read the enlarged dialog, then tap OK.");
                } else if(hwnd!=main93 && hwnd!=dialog93 && !evidence93.has("other window")) {
                    note93("other window",geometry);
                }
                if(hwnd==dialog93) {clientX93=clientLeft-left; clientY93=clientTop-top;}
                if(hwnd==dialog93 && (clientWidth93!=clientRight-clientLeft || clientHeight93!=clientBottom-clientTop)) {
                    clientWidth93=clientRight-clientLeft;
                    clientHeight93=clientBottom-clientTop;
                    note93("About client",clientWidth93+"x"+clientHeight93);
                }
                view.post(this::fit93);
                for(int delay:new int[]{250,800,1800}) view.postDelayed(()->sample93(view,hwnd),delay);
            }
            if (hwnd == popupWindow) view.bringToFront();
            if (hwnd != desktopHwnd && !recordedDrawableWindow
                    && (style & WS_VISIBLE) != 0
                    && right - left >= 16 && bottom - top >= 16) {
                recordedDrawableWindow = true;
                recordWindowStage("Android window drawable and visible, hwnd "
                        + Integer.toHexString(hwnd) + " size "
                        + (right - left) + "x" + (bottom - top) + ".");
            }
        });
    }

    // The single-window test uses a flat desktop with Android's default pointer.
    public void setParent(int hwnd, int parent, float scale, int pid) {}
    public void setCursor(int id, int width, int height, int hotspotX, int hotspotY, int[] bits) {}

    // Bounded, read-only native evidence. Never read an entire historical Wine log.
    private static String readWindowLog(Activity portal) {
        return readWindowLog(portal, 0);
    }

    private static String readWindowLog(Activity portal, int requestedVersion) {
        File log = portal.getNoBackupFilesDir();
        int logVersion = 0;
        for (int version = 48; version >= 1; version--) {
            if (requestedVersion != 0 && version != requestedVersion) continue;
            log = new File(portal.getNoBackupFilesDir(),
                    "charoite-next-wine29-x64-window-v" + version + "/x64-window-native.log");
            if (log.exists()) {
                logVersion = version;
                break;
            }
        }
        String report;
        try {
            if (!log.isFile() || !log.getCanonicalFile().equals(log.getAbsoluteFile())) {
                report = "No preserved native Wine log for the window test.";
            } else {
                try (java.io.RandomAccessFile input = new java.io.RandomAccessFile(log, "r")) {
                    long size = input.length();
                    byte[] tail = new byte[(int) Math.min(size, 16384L)];
                    input.seek(size - tail.length);
                    input.readFully(tail);
                    String detail = new String(tail, StandardCharsets.UTF_8)
                            .replaceAll("[\\p{Cntrl}&&[^\\n\\t]]+", " ")
                            .replaceAll("/[^\\s'\"]+", "[path]").trim();
                    // The bounded tail can start inside a trace line.
                    if (size > tail.length && detail.indexOf('\n') >= 0) {
                        detail = detail.substring(detail.indexOf('\n') + 1);
                    }
                    // Keep one example per repeated successful post or screen trace.
                    // Preserve all failures and the complete original file on disk.
                    java.util.HashSet<String> seen = new java.util.HashSet<>();
                    StringBuilder summary = new StringBuilder();
                    int repeats = 0;
                    for (String line : detail.split("\n")) {
                        if ((line.contains("UNLOCK_AND_POST ret 0") ||
                                line.contains("Wine29 native GDI buffer posted HWND") ||
                                line.contains("Wine29 screen v33 stage=")) && !seen.add(line)) {
                            repeats++;
                            continue;
                        }
                        summary.append(line).append('\n');
                    }
                    if (repeats > 0) {
                        summary.append("Repeated trace lines omitted: ").append(repeats);
                        detail = summary.toString();
                    }
                    report = detail.isEmpty() ? "The preserved Wine log is empty." : detail;
                }
            }
        } catch (IOException failure) {
            report = "Could not read the preserved Wine window log.";
        }
        if (logVersion == 37 || logVersion == 38 || logVersion == 39 || logVersion == 40 || logVersion == 41 || logVersion == 42 || logVersion == 43 || logVersion == 44 || logVersion == 45 || logVersion == 46 || logVersion == 47 || logVersion == 48) report = readInputCoordinates(log, logVersion) + report;
        if (logVersion == 40 || logVersion == 41 || logVersion == 42 || logVersion == 43 || logVersion == 44 || logVersion == 45 || logVersion == 46 || logVersion == 47 || logVersion == 48) report = readFormStages(log) + report;
        if (logVersion == 41 || logVersion == 42 || logVersion == 43 || logVersion == 44 || logVersion == 45 || logVersion == 46 || logVersion == 47 || logVersion == 48) report = "Routing: L/R left/right press, P paired release, M mismatch, "
                + "X other target, K prior capture, 1/2 accepted buttons.\n" + report;
        if (logVersion == 42 || logVersion == 43 || logVersion == 44 || logVersion == 45 || logVersion == 46 || logVersion == 47 || logVersion == 48) report = "Shutdown: G both teal pixels, Q closing, S edit restored, "
                + "A controls destroyed, H parent destroyed, W message drain complete, Z exit requested.\n" + report;
        if (logVersion == 43 || logVersion == 44 || logVersion == 45 || logVersion == 46 || logVersion == 47 || logVersion == 48) report = "Popup: V created, I focused, Y pressed, O confirmed, J destroyed, F focus.\n" + report;
        if (logVersion == 47 || logVersion == 48) report = "Resize: r moved/resized original HWND, g both DCs verified new orange region and teal base.\n" + report;
        if (logVersion == 48) report = "Animation: a-f six ordered live sprite positions; both DCs verify active and cleared slots.\n" + report;
        return logVersion == 0 ? report : "Native log from window test v" + logVersion + "\n" + report;
    }

    private static String readFormStages(File log) {
        File file = new File(log.getParentFile(), "prefix/drive_c/charoite-form.steps");
        try {
            if (file.isFile() && file.length() > 0 && file.length() <= 96 &&
                    file.getCanonicalFile().equals(file.getAbsoluteFile())) {
                byte[] data = new byte[(int)file.length()];
                try (DataInputStream in = new DataInputStream(new java.io.FileInputStream(file))) {
                    in.readFully(data);
                }
                String steps = new String(data, StandardCharsets.US_ASCII);
                if (steps.matches("[FNDTUCEBXLRKPM12QSAHWZGVIYOJrgabcdef]{1,96}"))
                    return "Win32 numeric subclass stages " + steps +
                            " (F focus, N no focus, D down, T translation returned, U up, C character, E edited, B command).\n";
            }
        } catch (IOException | SecurityException ignored) {}
        return "No valid Win32 form stages.\n";
    }

    private static String readInputCoordinates(File log, int version) {
        File file = new File(log.getParentFile(), version >= 38 ? "prefix/drive_c/charoite-input.coords" : "display-host/lib/wine/x64-window.exe.coords");
        try {
            if (!file.isFile() || file.length() != 80 ||
                    !file.getCanonicalFile().equals(file.getAbsoluteFile())) return "No optional coordinate record.\n";
            byte[] data = new byte[80];
            try (java.io.DataInputStream in = new java.io.DataInputStream(new java.io.FileInputStream(file))) {
                in.readFully(data);
            }
            java.nio.IntBuffer v = java.nio.ByteBuffer.wrap(data)
                    .order(java.nio.ByteOrder.LITTLE_ENDIAN).asIntBuffer();
            if (v.get(0) != 0x37335643) return "Invalid coordinate record.\n";
            return String.format(java.util.Locale.ROOT,
                    "Win32 clip before (%d,%d)-(%d,%d), after (%d,%d)-(%d,%d), flags %d\n"
                    + "Client bounds (%d,%d)-(%d,%d), origin (%d,%d), down (%d,%d), up (%d,%d)\n",
                    v.get(1), v.get(2), v.get(3), v.get(4), v.get(5), v.get(6), v.get(7), v.get(8),
                    v.get(19), v.get(9), v.get(10), v.get(11), v.get(12), v.get(17), v.get(18),
                    v.get(13), v.get(14), v.get(15), v.get(16));
        } catch (IOException | SecurityException e) {
            return "Cannot read optional coordinate record.\n";
        }
    }

    public static void showWindowLog(Activity portal) {
        if (checkpoint(portal).getBaseFile().isFile()) {
            showLastCheck(portal);
            return;
        }
        final String message = readWindowLog(portal);
        String saved = loadLastWindowReport(portal);
        boolean matched = saved != null && recordedWindowVersion(saved) > 0 &&
                message.startsWith("Native log from window test v" + recordedWindowVersion(saved) + "\n");
        String title = matched ? reportStamp(saved) : "Native log only · Android result unavailable";
        AlertDialog.Builder log = new AlertDialog.Builder(portal).setTitle(title)
                .setMessage(message).setNegativeButton("Close", null);
        if (matched) {
            log.setNeutralButton("Summary", (d, w) -> showSummary(portal, saved))
                    .setPositiveButton("Copy report", (d, w) -> copyCompleteWindowReport(portal, saved));
        } else {
            log.setPositiveButton("Copy log only", (d, w) -> copyReportText(portal, title, message))
                    .setNeutralButton("Share log", (d, w) -> shareText(portal, message));
        }
        log.show();
    }

    private static AtomicFile checkpoint(Context context) {
        return new AtomicFile(new File(context.getFilesDir(), "wine29-display-check.txt"));
    }

    // The display checkpoint is consumed by showLastCheck(). Preserve just its
    // finalized, bounded text separately so the user can copy it later without
    // re-running a consumed one-shot test or opening an old scratch directory.
    private static AtomicFile lastWindowReport(Context context) {
        return new AtomicFile(new File(context.getFilesDir(), "wine29-display-last-report.txt"));
    }

    private static void saveLastWindowReport(Context context, String report) throws IOException {
        byte[] bytes = report.getBytes(StandardCharsets.UTF_8);
        if (bytes.length > 32768) throw new IOException("Display report exceeded size limit");
        AtomicFile file = lastWindowReport(context);
        FileOutputStream output = file.startWrite();
        try {
            output.write(bytes);
            file.finishWrite(output);
        } catch (IOException failure) {
            file.failWrite(output);
            throw failure;
        }
    }

    private static String loadLastWindowReport(Context context) {
        AtomicFile file = lastWindowReport(context);
        if (!file.getBaseFile().isFile() || file.getBaseFile().length() > 32768) return null;
        try {
            return new String(file.readFully(), StandardCharsets.UTF_8);
        } catch (IOException failure) {
            android.util.Log.w("Wine29Display", "Could not read saved display report", failure);
            return null;
        }
    }

    private static int recordedWindowVersion(String displayResult) {
        java.util.regex.Matcher stamp = java.util.regex.Pattern.compile(
                "(?m)^Window test v([1-9][0-9]{0,3}), recorded build [0-9]+$").matcher(displayResult);
        return stamp.find() ? Integer.parseInt(stamp.group(1)) : 0;
    }

    private static String completeWindowReport(Activity portal, String displayResult) {
        StringBuilder report = new StringBuilder("Charoite Portal — Meteorite Alpha\n");
        report.append(reportStamp(displayResult)).append('\n');
        report.append("Wine29 x64 window test — copyable report\n");
        report.append("Package: ").append(portal.getPackageName()).append('\n');
        try {
            long build = portal.getPackageManager().getPackageInfo(
                    portal.getPackageName(), 0).getLongVersionCode();
            report.append("Installed build: ").append(build).append('\n');
        } catch (android.content.pm.PackageManager.NameNotFoundException | RuntimeException failure) {
            report.append("Installed build: unavailable\n");
        }
        report.append("Android API: ").append(Build.VERSION.SDK_INT).append("\n\n");
        report.append("Display result and Android frame checkpoints:\n");
        int recordedVersion = recordedWindowVersion(displayResult);
        if (recordedVersion == 0) {
            report.append("Test build unknown. Unmatched native logs are omitted.\n");
        }
        report.append(displayResult).append("\n\n");
        report.append("Bounded native Wine29 window log (last 16 KiB, paths redacted):\n");
        if (recordedVersion == 0) report.append("No matching test stamp. Use the separate window log for diagnostics.");
        else report.append(readWindowLog(portal, recordedVersion));
        return report.toString();
    }

    // Clipboard writes are manual, never automatic; this copies text only, not
    // screenshots, game state, or any files. The native log reader redacts paths.
    private static void copyCompleteWindowReport(Activity portal, String displayResult) {
        String body = completeWindowReport(portal, displayResult);
        String stamp = reportStamp(displayResult);
        copyReportText(portal, stamp, body);
    }

    private static String reportStamp(String result) {
        java.util.regex.Matcher match = java.util.regex.Pattern.compile(
                "(?m)^Window test v[1-9][0-9]{0,3}, recorded build [0-9]+$").matcher(result);
        return match.find() ? match.group() : "Display check without a recorded build";
    }

    private static void copyReportText(Activity portal, String stamp, String body) {
        // Read back only our own uniquely labelled write. Never log clipboard contents.
        String label = "Wine29 complete display report" + " " + java.util.UUID.randomUUID();
        boolean verified = false;
        try {
            android.content.ClipboardManager clipboard =
                    portal.getSystemService(android.content.ClipboardManager.class);
            if (clipboard != null) {
                clipboard.setPrimaryClip(android.content.ClipData.newPlainText(label, body));
                android.content.ClipDescription description = clipboard.getPrimaryClipDescription();
                if (description != null && label.equals(description.getLabel())) {
                    android.content.ClipData result = clipboard.getPrimaryClip();
                    verified = result != null && label.equals(result.getDescription().getLabel())
                            && result.getItemCount() == 1
                            && android.text.TextUtils.equals(body, result.getItemAt(0).getText());
                }
            }
        } catch (RuntimeException unavailable) {
            // A device policy or loss of focus can block either operation.
        }
        if (portal.isFinishing() || portal.isDestroyed()) return;
        String info = stamp + "\n" + body.length() + " characters";
        if (verified) {
            new AlertDialog.Builder(portal).setTitle("Report copied and verified")
                    .setMessage(info + "\n\nPaste directly into the chat.")
                    .setPositiveButton("Done", null)
                    .setNegativeButton("Share", (d, w) -> shareText(portal, body))
                    .setNeutralButton("View text", (d, w) -> showSelectableReport(portal, stamp, body))
                    .show();
        } else {
            new AlertDialog.Builder(portal).setTitle("Clipboard copy unconfirmed")
                    .setMessage(info + "\n\nThe clipboard may still contain an older report.")
                    .setPositiveButton("Retry", (d, w) -> copyReportText(portal, stamp, body))
                    .setNeutralButton("Select text", (d, w) -> showSelectableReport(portal, stamp, body))
                    .setNegativeButton("Share", (d, w) -> shareText(portal, body)).show();
        }
    }

    private static void showSelectableReport(Activity portal, String stamp, String body) {
        TextView text = new TextView(portal);
        text.setText(body);
        text.setTextIsSelectable(true);
        text.setPadding(32, 16, 32, 16);
        android.widget.ScrollView scroll = new android.widget.ScrollView(portal);
        scroll.addView(text);
        new AlertDialog.Builder(portal).setTitle(stamp)
                .setMessage("Long-press the report, select all and copy.")
                .setView(scroll).setPositiveButton("Close", null)
                .setNeutralButton("Retry", (d, w) -> copyReportText(portal, stamp, body)).show();
    }

    private static String resultSummary(String saved, String nativeLog) {
        StringBuilder summary = new StringBuilder(reportStamp(saved)).append('\n');
        boolean exit = false, teal = false;
        for (String line : saved.split("\n")) {
            if (line.startsWith("Android reports ") || line.startsWith("Android has no matching")) {
                summary.append(line).append('\n');
                exit = true;
            }
            if (line.startsWith("Android input response VERIFIED:")) teal = true;
        }
        if (!exit) summary.append("Android exit status unavailable.\n");
        summary.append(teal ? "Android verified teal after release.\n" : "No Android teal confirmation recorded.\n");
        for (String line : saved.split("\n")) {
            if (line.startsWith("Windows ") || line.startsWith("Popup ") || line.startsWith("Forwarded pointer release "))
                summary.append(line).append('\n');
        }
        for (String line : nativeLog.split("\n")) {
            if (line.startsWith("Win32 numeric subclass stages "))
                summary.append(line.split(" \\(", 2)[0]).append('\n');
        }
        if (recordedWindowVersion(saved) >= 46)
            summary.append(nativeLog.contains("CHAROITE_WINE29_V46_ISOLATED_JNI_EXIT")
                    ? "Isolated JNI exit boundary reached.\n"
                    : "Isolated JNI exit boundary not recorded.\n");
        return summary.toString().trim();
    }

    private static void shareText(Activity portal, String body) {
        Intent share = new Intent(Intent.ACTION_SEND).setType("text/plain")
                .putExtra(Intent.EXTRA_TEXT, body);
        try {
            portal.startActivity(Intent.createChooser(share, "Share Wine29 result"));
        } catch (RuntimeException unavailable) {
            showSelectableReport(portal, "Sharing unavailable", body);
        }
    }

    private static void showSummary(Activity portal, String saved) {
        int version = recordedWindowVersion(saved);
        String summary = resultSummary(saved, version == 0 ? "" : readWindowLog(portal, version));
        AlertDialog dialog = new AlertDialog.Builder(portal).setTitle("Wine29 result")
                .setMessage(summary)
                .setPositiveButton("Copy summary", (d, w) -> copyReportText(portal, reportStamp(saved), summary))
                .setNeutralButton("Share", (d, w) -> shareText(portal, summary))
                .setNegativeButton("Close", null).show();
        TextView text = dialog.findViewById(android.R.id.message);
        if (text != null) text.setTextIsSelectable(true);
    }

    /** Open existing reports only. Never call a test launcher from this menu. */
    private static void archivedDrift(Activity portal,int slot,String title) {
        String body;
        try {
            org.json.JSONObject row=row86(portal,slot);
            body="Build "+row.getLong("build")+" · "+row.optString("phase")
                    +"\nSeconds / frames: "+row.optInt("seconds")+" / "+row.optInt("frames")
                    +"\nShots / hits: "+row.optInt("shots")+" / "+row.optInt("hits")
                    +"\nFinal frame: "+row.optBoolean("complete")
                    +"\n\nSaved session details. Historical process exits are not reevaluated.";
        } catch(Exception unavailable) { body="Saved session details unavailable."; }
        final String report=title+"\n"+body;
        new AlertDialog.Builder(portal).setTitle(title).setMessage(body)
                .setPositiveButton("Copy report",(d,w)->copyReportText(portal,title,report))
                .setNegativeButton("Close",null).show();
    }

    public static void showSavedReports(Activity portal) {
        java.util.LinkedHashMap<String, Runnable> reports = new java.util.LinkedHashMap<>();
        com.charoitegames.core.CharoiteWine29V28FocusedInfProbe.savedDiagnostics(portal,reports);
        for(int n=1;n<=10;n++) {
            final int prior=n;
            if(checkpoint93(portal,n).getBaseFile().exists())
                reports.put("V93 · Original report "+n,()->new AlertDialog.Builder(portal)
                        .setTitle("V93 · Original test").setMessage(report93(portal,prior))
                        .setPositiveButton("Close",null).show());
        }
        for (int n=8;n>=1;n--) {
            final int slot=n;
            if (!checkpoint86(portal,slot).getBaseFile().isFile()) continue;
            String title="Crystal Drift · v"+(slot>=7 ? 88 : slot>=3 ? 87 : 86)+" · Session "+slot;
            reports.put(title,()->archivedDrift(portal,slot,title));
        }
        if (com.charoitegames.core.CharoiteWine29V28FocusedInfProbe.hasOriginalOrbit(portal))
            reports.put("Wine v79 · Original Orbit", () -> com.charoitegames.core.CharoiteWine29V28FocusedInfProbe.originalOrbit(portal));
        if (com.charoitegames.core.CharoiteWine29V28FocusedInfProbe.hasV79(portal))
            reports.put("Wine v79 · Orbit retry", () -> com.charoitegames.core.CharoiteWine29V28FocusedInfProbe.showV79(portal));
        if (com.charoitegames.core.CharoiteWine29V28FocusedInfProbe.hasV78(portal))
            reports.put("Wine v78 · Portal restart", () -> com.charoitegames.core.CharoiteWine29V28FocusedInfProbe.showV78(portal));
        if (com.charoitegames.core.CharoiteWine29V28FocusedInfProbe.hasV77(portal))
            reports.put("Wine v77 · Persistence", () -> com.charoitegames.core.CharoiteWine29V28FocusedInfProbe.showV77(portal));
        if (v57Checkpoint(portal).getBaseFile().isFile())
            reports.put("DirectDraw v57 · Touch control", () -> showDirectDrawV57(portal));
        if (v71FirstCheckpoint(portal).getBaseFile().isFile())
            reports.put("DirectDraw v71 · Original", () -> showDriftReport(portal,true,true,true,true,true));
        if (v71Checkpoint(portal).getBaseFile().isFile())
            reports.put("DirectDraw v71 · Retry", () -> showDirectDrawV71(portal));
        if (v76Checkpoint(portal).getBaseFile().isFile())
            reports.put("DirectDraw v76 · Double recovery", () -> showDirectDrawV76(portal));
        if (v75Checkpoint(portal).getBaseFile().isFile())
            reports.put("DirectDraw v75 · Combined recovery", () -> showDirectDrawV75(portal));
        if (v74Checkpoint(portal).getBaseFile().isFile())
            reports.put("DirectDraw v74 · Background FIRE", () -> showDirectDrawV74(portal));
        if (v73Checkpoint(portal).getBaseFile().isFile())
            reports.put("DirectDraw v73 · Surface recovery", () -> showDirectDrawV73(portal));
        if (v72Checkpoint(portal).getBaseFile().isFile())
            reports.put("DirectDraw v72 · Retry", () -> showDriftReport(portal,true,true,false,true,true,true));
        if (v72Original(portal).getBaseFile().isFile())
            reports.put("DirectDraw v72 · Original", () -> showDriftReport(portal,true,true,true,true,true,true));
        if (v69Checkpoint(portal).getBaseFile().isFile())
            reports.put("DirectDraw v69 · Crystal Drift waveOut", () -> showDirectDrawV69(portal));
        if (v68Checkpoint(portal).getBaseFile().isFile())
            reports.put("Windows audio v68 · waveOut", () -> showWaveOutV68(portal));
        if (originalV67(portal).getBaseFile().isFile())
            reports.put("DirectDraw v67 · Original audio", () -> showDriftReport(portal,true,true,true));
        if (v67Checkpoint(portal).getBaseFile().isFile())
            reports.put("DirectDraw v67 · Audio recheck", () -> showDirectDrawV67(portal));
        if (v66Checkpoint(portal).getBaseFile().isFile())
            reports.put("DirectDraw v66 · Crystal Drift Endurance", () -> showDirectDrawV66(portal));
        if (v65Checkpoint(portal).getBaseFile().isFile())
            reports.put("DirectDraw v65 · Crystal Drift", () -> showDirectDrawV65(portal));
        if (v64Checkpoint(portal).getBaseFile().isFile())
            reports.put("DirectDraw v64 · Direction switch", () -> showDirectDrawV64(portal));
        if (v63Checkpoint(portal).getBaseFile().isFile())
            reports.put("DirectDraw v63 · Two-button control", () -> showDirectDrawV63(portal));
        if (v62Checkpoint(portal).getBaseFile().isFile())
            reports.put("DirectDraw v62 · Precision drag", () -> showDirectDrawV62(portal));
        if (v61Checkpoint(portal).getBaseFile().isFile())
            reports.put("DirectDraw v61 · Rail drag", () -> showDirectDrawV61(portal));
        if (v60Checkpoint(portal).getBaseFile().isFile())
            reports.put("DirectDraw v60 · Guided drag", () -> showDirectDrawV60(portal));
        if (v59Checkpoint(portal).getBaseFile().isFile())
            reports.put("DirectDraw v59 · Drag control", () -> showDirectDrawV59(portal));
        if (v58Checkpoint(portal).getBaseFile().isFile())
            reports.put("DirectDraw v58 · Touch routing", () -> showDirectDrawV58(portal));
        if (v56Checkpoint(portal).getBaseFile().isFile())
            reports.put("DirectDraw v56 · Indexed motion", () -> showDirectDrawV56(portal));
        if (v55Checkpoint(portal).getBaseFile().isFile())
            reports.put("DirectDraw v55 · Palette presentation", () -> showDirectDrawV55(portal));
        if (directDrawV54Checkpoint(portal).getBaseFile().isFile())
            reports.put("DirectDraw v54 · Palette conversion", () -> showDirectDrawV54(portal));
        if (directDrawV53Checkpoint(portal).getBaseFile().isFile())
            reports.put("DirectDraw v53 · Original conversion", () -> showDirectDrawV53(portal));
        if (directDrawV52Checkpoint(portal).getBaseFile().isFile())
            reports.put("DirectDraw v52 · Indexed palette", () -> showDirectDrawV52(portal));
        if (v51Checkpoint(portal).getBaseFile().isFile())
            reports.put("DirectDraw v51 · Sprites", () -> showDirectDrawV51(portal));
        if (v50Checkpoint(portal).getBaseFile().isFile())
            reports.put("DirectDraw v50 · Primary surface", () -> showDirectDrawV50(portal));
        if (directDrawCheckpoint(portal).getBaseFile().isFile())
            reports.put("DirectDraw v49 · Offscreen drawing", () -> showDirectDrawV49(portal));
        if (lastWindowReport(portal).getBaseFile().isFile() || checkpoint(portal).getBaseFile().isFile()) {
            reports.put("Window result", () -> showLastWindowSummary(portal));
            reports.put("Copy window report", () -> copyLastWindowReport(portal));
        }
        reports.put("Window log", () -> showWindowLog(portal));
        reports.put("Inspect x64 smoke report", () -> {
            String text = com.charoitegames.core.CharoiteWine29V28FocusedInfProbe.inspectX64Smoke(portal);
            new AlertDialog.Builder(portal).setTitle("Saved x64 smoke report").setMessage(text)
                    .setPositiveButton("Copy report", (dialog, which) -> copyReportText(portal, "x64 smoke report", text))
                    .setNegativeButton("Close", null).show();
        });
        reports.put("Review v28 service evidence", () ->
                com.charoitegames.core.CharoiteWine29V28PreservedReadOnly.askConsent(portal));
        reports.put("Review v28 report for GitHub", () ->
                com.charoitegames.core.CharoiteWine29V28ReportShare.sendFromSystem(portal));
        String[] names = reports.keySet().toArray(new String[0]);
        new AlertDialog.Builder(portal).setTitle("Saved test reports")
                .setItems(names, (dialog, which) -> reports.get(names[which]).run())
                .setNegativeButton("Close", null).show();
    }

    public static void showLastWindowSummary(Activity portal) {
        if (checkpoint(portal).getBaseFile().isFile()) {
            showLastCheck(portal);
            return;
        }
        String saved = loadLastWindowReport(portal);
        if (saved == null || recordedWindowVersion(saved) == 0) {
            showWindowLog(portal);
            return;
        }
        showSummary(portal, saved);
    }

    public static void copyLastWindowReport(Activity portal) {
        if (checkpoint(portal).getBaseFile().isFile()) {
            showLastCheck(portal);
            return;
        }
        String report = loadLastWindowReport(portal);
        if (report == null) {
            new AlertDialog.Builder(portal).setTitle("No saved Wine29 report")
                    .setMessage("No finalized report is available from a copy-enabled build."
                            + " You can still use Read last Wine29 window log → Copy."
                            + " Do not rerun consumed one-shot tests.")
                    .setPositiveButton("OK", null).show();
            return;
        }
        copyCompleteWindowReport(portal, report);
    }

    private static void record(Context context, String message) throws IOException {
        AtomicFile file = checkpoint(context);
        FileOutputStream output = file.startWrite();
        try {
            output.write(message.getBytes(StandardCharsets.UTF_8));
            file.finishWrite(output);
        } catch (IOException failure) {
            file.failWrite(output);
            throw failure;
        }
    }

    private static final String V49_SCRATCH = "charoite-next-wine29-directdraw-v49";
    private static final String V49_MARKER = "CHAROITE_WINE29_V46_ISOLATED_JNI_EXIT";

    private static AtomicFile directDrawCheckpoint(Context context) {
        return new AtomicFile(new File(context.getFilesDir(), "wine29-directdraw-v49-report.json"));
    }

    private static org.json.JSONObject readDirectDrawCheckpoint(Context context) throws Exception {
        AtomicFile file = directDrawCheckpoint(context);
        if (!file.getBaseFile().isFile() || file.getBaseFile().length() > 32768)
            throw new IOException("No bounded v49 report");
        return new org.json.JSONObject(new String(file.readFully(), StandardCharsets.UTF_8));
    }

    private static void recordDirectDraw(Context context, String phase, String detail) throws Exception {
        org.json.JSONObject row = new org.json.JSONObject();
        row.put("phase", phase);
        row.put("pid", android.os.Process.myPid());
        row.put("timestamp", System.currentTimeMillis());
        row.put("build", context.getPackageManager().getPackageInfo(
                context.getPackageName(), 0).getLongVersionCode());
        String safe = detail.replaceAll("/[^\\s'\"]+", "[path]");
        row.put("detail", safe.substring(0, Math.min(safe.length(), 10000)));
        AtomicFile file = directDrawCheckpoint(context);
        FileOutputStream output = file.startWrite();
        try {
            output.write(row.toString().getBytes(StandardCharsets.UTF_8));
            file.finishWrite(output);
        } catch (IOException failure) {
            file.failWrite(output);
            throw failure;
        }
    }

    private static boolean directDrawConsumed(Activity portal) {
        return directDrawCheckpoint(portal).getBaseFile().exists()
                || new File(portal.getNoBackupFilesDir(), V49_SCRATCH).exists();
    }

    public static void launchDirectDrawV49(Activity portal) {
        if (!"com.charoitx".equals(portal.getPackageName())) return;
        if (directDrawConsumed(portal)) {
            showDirectDrawV49(portal);
            return;
        }
        new AlertDialog.Builder(portal).setTitle("Run DirectDraw v49 once?")
                .setMessage("Creates a new private Wine29 test prefix. Tests two CPU-only 64×64 surfaces, copying and checking pixels. No game, GPU, existing prefix or saves are used. Wait for the test to exit, then copy its report. No taps are needed during the test.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Run once", (dialog, which) -> {
                    if (directDrawConsumed(portal)) { showDirectDrawV49(portal); return; }
                    try {
                        recordDirectDraw(portal, "reserved", "Owner consent received; reserved one shot.");
                        portal.startActivity(new Intent(portal, WineActivity.class).putExtra("directDrawV49", true));
                    } catch (Exception failure) {
                        new AlertDialog.Builder(portal).setTitle("Could not start v49")
                                .setMessage("The one-shot reservation is preserved. " + failure.getClass().getSimpleName())
                                .setPositiveButton("Close", null).show();
                    }
                }).show();
    }

    private static String directDrawLog(Activity portal) throws IOException {
        File base = portal.getNoBackupFilesDir().getCanonicalFile();
        File log = new File(base, V49_SCRATCH + "/directdraw-v49-native.log");
        if (!log.isFile() || !log.getCanonicalFile().equals(log.getAbsoluteFile())) return "";
        try (java.io.RandomAccessFile input = new java.io.RandomAccessFile(log, "r")) {
            long size = input.length();
            byte[] tail = new byte[(int)Math.min(size, 16384L)];
            input.seek(size - tail.length);
            input.readFully(tail);
            String value = new String(tail, StandardCharsets.UTF_8);
            if (size > tail.length && value.indexOf('\n') >= 0)
                value = value.substring(value.indexOf('\n') + 1);
            return value.replaceAll("[\\p{Cntrl}&&[^\\n\\t]]+", " ")
                    .replaceAll("/[^\\s'\"]+", "[path]");
        }
    }

    public static void showDirectDrawV49(Activity portal) {
        StringBuilder report = new StringBuilder("Charoite Portal — Meteorite Alpha\nDirectDraw test v49 — CPU-only offscreen\n");
        report.append("Package: ").append(portal.getPackageName()).append("\nAndroid API: ").append(Build.VERSION.SDK_INT).append('\n');
        try {
            org.json.JSONObject row = readDirectDrawCheckpoint(portal);
            String phase = row.getString("phase");
            report.append("Recorded build: ").append(row.getLong("build")).append("\nPhase: ").append(phase)
                  .append("\n").append(row.getString("detail")).append('\n');
            boolean normal88 = false;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !"reserved".equals(phase)) {
                ActivityManager manager = portal.getSystemService(ActivityManager.class);
                if (manager != null) {
                    for (ApplicationExitInfo exit : manager.getHistoricalProcessExitReasons(
                            portal.getPackageName(), row.getInt("pid"), 20)) {
                        if (!((portal.getPackageName() + ":wine29_display").equals(exit.getProcessName()))
                                || exit.getPid() != row.getInt("pid")
                                || exit.getTimestamp() < row.getLong("timestamp")) continue;
                        report.append("Android exit reason: ").append(exit.getReason())
                              .append(", status: ").append(exit.getStatus()).append('\n');
                        normal88 = exit.getReason() == ApplicationExitInfo.REASON_EXIT_SELF && exit.getStatus() == 88;
                        break;
                    }
                }
            }
            String log = directDrawLog(portal);
            boolean marker = java.util.Arrays.asList(log.split("\\r?\\n")).contains(V49_MARKER);
            report.append("Isolated JNI exit marker: ").append(marker).append('\n');
            if ("fixture".equals(phase) && normal88 && marker)
                report.append("RESULT: PASS — DirectDraw system-memory surface lock, copy and exact RGB readback.\n");
            else report.append("RESULT: NOT VERIFIED — require fixture phase, normal Android exit 88 and isolated JNI marker.\n");
            report.append("No GPU or Android presentation claim.\nBounded native log (last 16 KiB, paths redacted):\n").append(log);
        } catch (Exception failure) {
            report.append("RESULT: NOT VERIFIED — ").append(failure.getClass().getSimpleName());
        }
        String body = report.toString();
        new AlertDialog.Builder(portal).setTitle("Wine29 DirectDraw v49 report")
                .setMessage(body).setNegativeButton("Close", null)
                .setPositiveButton("Copy report", (dialog, which) -> copyReportText(portal, "DirectDraw v49", body)).show();
    }

    private static final String V52_SCRATCH = "charoite-next-wine29-directdraw-v52";

    private static AtomicFile directDrawV52Checkpoint(Context context) {
        return new AtomicFile(new File(context.getFilesDir(), "wine29-directdraw-v52-report.json"));
    }

    private static org.json.JSONObject readDirectDrawV52Checkpoint(Context context) throws Exception {
        AtomicFile file = directDrawV52Checkpoint(context);
        if (!file.getBaseFile().isFile() || file.getBaseFile().length() > 32768)
            throw new IOException("No bounded v52 report");
        return new org.json.JSONObject(new String(file.readFully(), StandardCharsets.UTF_8));
    }

    private static void recordDirectDrawV52(Context context, String phase, String detail) throws Exception {
        org.json.JSONObject row = new org.json.JSONObject();
        row.put("phase", phase);
        row.put("pid", android.os.Process.myPid());
        row.put("timestamp", System.currentTimeMillis());
        row.put("build", context.getPackageManager().getPackageInfo(
                context.getPackageName(), 0).getLongVersionCode());
        String safe = detail.replaceAll("/[^\\s'\"]+", "[path]");
        row.put("detail", safe.substring(0, Math.min(safe.length(), 10000)));
        AtomicFile file = directDrawV52Checkpoint(context);
        FileOutputStream output = file.startWrite();
        try {
            output.write(row.toString().getBytes(StandardCharsets.UTF_8));
            file.finishWrite(output);
        } catch (IOException failure) {
            file.failWrite(output);
            throw failure;
        }
    }

    private static boolean directDrawV52Consumed(Activity portal) {
        return directDrawV52Checkpoint(portal).getBaseFile().exists()
                || new File(portal.getNoBackupFilesDir(), V52_SCRATCH).exists();
    }

    public static void launchDirectDrawV52(Activity portal) {
        if (!"com.charoitx".equals(portal.getPackageName())) return;
        if (directDrawV52Consumed(portal)) {
            showDirectDrawV52(portal);
            return;
        }
        new AlertDialog.Builder(portal).setTitle("Run DirectDraw v52 once?")
                .setMessage("Creates a new private Wine29 test prefix. Tests 8-bit indexed surfaces, copying indices and changing a shared 256-entry palette. No game, GPU, existing prefix or saves are used. Wait for the test to exit, then copy its report. No taps are needed during the test.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Run once", (dialog, which) -> {
                    if (directDrawV52Consumed(portal)) { showDirectDrawV52(portal); return; }
                    try {
                        recordDirectDrawV52(portal, "reserved", "Owner consent received; reserved one shot.");
                        portal.startActivity(new Intent(portal, WineActivity.class).putExtra("directDrawV52", true));
                    } catch (Exception failure) {
                        new AlertDialog.Builder(portal).setTitle("Could not start v52")
                                .setMessage("The one-shot reservation is preserved. " + failure.getClass().getSimpleName())
                                .setPositiveButton("Close", null).show();
                    }
                }).show();
    }

    private static String directDrawV52Log(Activity portal) throws IOException {
        File base = portal.getNoBackupFilesDir().getCanonicalFile();
        File log = new File(base, V52_SCRATCH + "/directdraw-v52-native.log");
        if (!log.isFile() || !log.getCanonicalFile().equals(log.getAbsoluteFile())) return "";
        try (java.io.RandomAccessFile input = new java.io.RandomAccessFile(log, "r")) {
            long size = input.length();
            byte[] tail = new byte[(int)Math.min(size, 16384L)];
            input.seek(size - tail.length);
            input.readFully(tail);
            String value = new String(tail, StandardCharsets.UTF_8);
            if (size > tail.length && value.indexOf('\n') >= 0)
                value = value.substring(value.indexOf('\n') + 1);
            return value.replaceAll("[\\p{Cntrl}&&[^\\n\\t]]+", " ")
                    .replaceAll("/[^\\s'\"]+", "[path]");
        }
    }

    public static void showDirectDrawV52(Activity portal) {
        StringBuilder report = new StringBuilder("Charoite Portal — Meteorite Alpha\nDirectDraw test v52 — CPU-only indexed palette\n");
        report.append("Package: ").append(portal.getPackageName()).append("\nAndroid API: ").append(Build.VERSION.SDK_INT).append('\n');
        try {
            org.json.JSONObject row = readDirectDrawV52Checkpoint(portal);
            String phase = row.getString("phase");
            report.append("Recorded build: ").append(row.getLong("build")).append("\nPhase: ").append(phase)
                  .append("\n").append(row.getString("detail")).append('\n');
            boolean normal130 = false;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !"reserved".equals(phase)) {
                ActivityManager manager = portal.getSystemService(ActivityManager.class);
                if (manager != null) {
                    for (ApplicationExitInfo exit : manager.getHistoricalProcessExitReasons(
                            portal.getPackageName(), row.getInt("pid"), 20)) {
                        if (!((portal.getPackageName() + ":wine29_display").equals(exit.getProcessName()))
                                || exit.getPid() != row.getInt("pid")
                                || exit.getTimestamp() < row.getLong("timestamp")) continue;
                        report.append("Android exit reason: ").append(exit.getReason())
                              .append(", status: ").append(exit.getStatus()).append('\n');
                        normal130 = exit.getReason() == ApplicationExitInfo.REASON_EXIT_SELF && exit.getStatus() == 130;
                        break;
                    }
                }
            }
            String log = directDrawV52Log(portal);
            boolean marker = java.util.Arrays.asList(log.split("\\r?\\n")).contains(V49_MARKER);
            report.append("Isolated JNI exit marker: ").append(marker).append('\n');
            if ("fixture".equals(phase) && normal130 && marker)
                report.append("RESULT: PASS — DirectDraw 8-bit indexed copy, palette entries and mutation, preserved indices.\n");
            else report.append("RESULT: NOT VERIFIED — require fixture phase, normal Android exit 130 and isolated JNI marker.\n");
            report.append("No GPU, RGB conversion, Android presentation or gameplay claim.\nBounded native log (last 16 KiB, paths redacted):\n").append(log);
        } catch (Exception failure) {
            report.append("RESULT: NOT VERIFIED — ").append(failure.getClass().getSimpleName());
        }
        String body = report.toString();
        new AlertDialog.Builder(portal).setTitle("Wine29 DirectDraw v52 report")
                .setMessage(body).setNegativeButton("Close", null)
                .setPositiveButton("Copy report", (dialog, which) -> copyReportText(portal, "DirectDraw v52", body)).show();
    }

    private static final String V54_SCRATCH = "charoite-next-wine29-directdraw-v54";

    private static AtomicFile directDrawV54Checkpoint(Context context) {
        return new AtomicFile(new File(context.getFilesDir(), "wine29-directdraw-v54-report.json"));
    }

    private static org.json.JSONObject readDirectDrawV54Checkpoint(Context context) throws Exception {
        AtomicFile file = directDrawV54Checkpoint(context);
        if (!file.getBaseFile().isFile() || file.getBaseFile().length() > 32768)
            throw new IOException("No bounded v54 report");
        return new org.json.JSONObject(new String(file.readFully(), StandardCharsets.UTF_8));
    }

    private static void recordDirectDrawV54(Context context, String phase, String detail) throws Exception {
        org.json.JSONObject row = new org.json.JSONObject();
        row.put("phase", phase);
        row.put("pid", android.os.Process.myPid());
        row.put("timestamp", System.currentTimeMillis());
        row.put("build", context.getPackageManager().getPackageInfo(
                context.getPackageName(), 0).getLongVersionCode());
        String safe = detail.replaceAll("/[^\\s'\"]+", "[path]");
        row.put("detail", safe.substring(0, Math.min(safe.length(), 10000)));
        AtomicFile file = directDrawV54Checkpoint(context);
        FileOutputStream output = file.startWrite();
        try {
            output.write(row.toString().getBytes(StandardCharsets.UTF_8));
            file.finishWrite(output);
        } catch (IOException failure) {
            file.failWrite(output);
            throw failure;
        }
    }

    private static boolean directDrawV54Consumed(Activity portal) {
        return directDrawV54Checkpoint(portal).getBaseFile().exists()
                || new File(portal.getNoBackupFilesDir(), V54_SCRATCH).exists();
    }

    public static void launchDirectDrawV54(Activity portal) {
        if (!"com.charoitx".equals(portal.getPackageName())) return;
        if (directDrawV54Consumed(portal)) {
            showDirectDrawV54(portal);
            return;
        }
        new AlertDialog.Builder(portal).setTitle("Run DirectDraw v54 once?")
                .setMessage("Creates a new private Wine29 test prefix. Uses the patched DirectDraw library and the unchanged v53 test. Tests two real 8-bit to 32-bit DirectDraw blits with exact RGB checks and palette changes. No game, GPU, existing prefix or saves are used. Wait for the test to exit, then copy its report. No taps are needed during the test.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Run once", (dialog, which) -> {
                    if (directDrawV54Consumed(portal)) { showDirectDrawV54(portal); return; }
                    try {
                        recordDirectDrawV54(portal, "reserved", "Owner consent received; reserved one shot.");
                        portal.startActivity(new Intent(portal, WineActivity.class).putExtra("directDrawV54", true));
                    } catch (Exception failure) {
                        new AlertDialog.Builder(portal).setTitle("Could not start v54")
                                .setMessage("The one-shot reservation is preserved. " + failure.getClass().getSimpleName())
                                .setPositiveButton("Close", null).show();
                    }
                }).show();
    }

    private static String directDrawV54Log(Activity portal) throws IOException {
        File base = portal.getNoBackupFilesDir().getCanonicalFile();
        File log = new File(base, V54_SCRATCH + "/directdraw-v54-native.log");
        if (!log.isFile() || !log.getCanonicalFile().equals(log.getAbsoluteFile())) return "";
        try (java.io.RandomAccessFile input = new java.io.RandomAccessFile(log, "r")) {
            long size = input.length();
            byte[] tail = new byte[(int)Math.min(size, 16384L)];
            input.seek(size - tail.length);
            input.readFully(tail);
            String value = new String(tail, StandardCharsets.UTF_8);
            if (size > tail.length && value.indexOf('\n') >= 0)
                value = value.substring(value.indexOf('\n') + 1);
            return value.replaceAll("[\\p{Cntrl}&&[^\\n\\t]]+", " ")
                    .replaceAll("/[^\\s'\"]+", "[path]");
        }
    }

    public static void showDirectDrawV54(Activity portal) {
        StringBuilder report = new StringBuilder("Charoite Portal — Meteorite Alpha\nDirectDraw test v54 — patched DirectDraw indexed-to-RGB conversion\n");
        report.append("Package: ").append(portal.getPackageName()).append("\nAndroid API: ").append(Build.VERSION.SDK_INT).append('\n');
        try {
            org.json.JSONObject row = readDirectDrawV54Checkpoint(portal);
            String phase = row.getString("phase");
            report.append("Recorded build: ").append(row.getLong("build")).append("\nPhase: ").append(phase)
                  .append("\n").append(row.getString("detail")).append('\n');
            boolean normal150 = false;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !"reserved".equals(phase)) {
                ActivityManager manager = portal.getSystemService(ActivityManager.class);
                if (manager != null) {
                    for (ApplicationExitInfo exit : manager.getHistoricalProcessExitReasons(
                            portal.getPackageName(), row.getInt("pid"), 20)) {
                        if (!((portal.getPackageName() + ":wine29_display").equals(exit.getProcessName()))
                                || exit.getPid() != row.getInt("pid")
                                || exit.getTimestamp() < row.getLong("timestamp")) continue;
                        report.append("Android exit reason: ").append(exit.getReason())
                              .append(", status: ").append(exit.getStatus()).append('\n');
                        normal150 = exit.getReason() == ApplicationExitInfo.REASON_EXIT_SELF && exit.getStatus() == 150;
                        break;
                    }
                }
            }
            String log = directDrawV54Log(portal);
            boolean marker = java.util.Arrays.asList(log.split("\\r?\\n")).contains(V49_MARKER);
            report.append("Isolated JNI exit marker: ").append(marker).append('\n');
            if ("fixture".equals(phase) && normal150 && marker)
                report.append("RESULT: PASS — DirectDraw indexed-to-XRGB conversion, both palette phases, guard pixels and preserved indices.\n");
            else report.append("RESULT: NOT VERIFIED — require fixture phase, normal Android exit 150 and isolated JNI marker.\n");
            report.append("No GPU, Android presentation or gameplay claim.\nBounded native log (last 16 KiB, paths redacted):\n").append(log);
        } catch (Exception failure) {
            report.append("RESULT: NOT VERIFIED — ").append(failure.getClass().getSimpleName());
        }
        String body = report.toString();
        new AlertDialog.Builder(portal).setTitle("Wine29 DirectDraw v54 report")
                .setMessage(body).setNegativeButton("Close", null)
                .setPositiveButton("Copy report", (dialog, which) -> copyReportText(portal, "DirectDraw v54", body)).show();
    }

    private static final String V53_SCRATCH = "charoite-next-wine29-directdraw-v53";

    private static AtomicFile directDrawV53Checkpoint(Context context) {
        return new AtomicFile(new File(context.getFilesDir(), "wine29-directdraw-v53-report.json"));
    }

    private static org.json.JSONObject readDirectDrawV53Checkpoint(Context context) throws Exception {
        AtomicFile file = directDrawV53Checkpoint(context);
        if (!file.getBaseFile().isFile() || file.getBaseFile().length() > 32768)
            throw new IOException("No bounded v53 report");
        return new org.json.JSONObject(new String(file.readFully(), StandardCharsets.UTF_8));
    }

    private static void recordDirectDrawV53(Context context, String phase, String detail) throws Exception {
        org.json.JSONObject row = new org.json.JSONObject();
        row.put("phase", phase);
        row.put("pid", android.os.Process.myPid());
        row.put("timestamp", System.currentTimeMillis());
        row.put("build", context.getPackageManager().getPackageInfo(
                context.getPackageName(), 0).getLongVersionCode());
        String safe = detail.replaceAll("/[^\\s'\"]+", "[path]");
        row.put("detail", safe.substring(0, Math.min(safe.length(), 10000)));
        AtomicFile file = directDrawV53Checkpoint(context);
        FileOutputStream output = file.startWrite();
        try {
            output.write(row.toString().getBytes(StandardCharsets.UTF_8));
            file.finishWrite(output);
        } catch (IOException failure) {
            file.failWrite(output);
            throw failure;
        }
    }

    private static boolean directDrawV53Consumed(Activity portal) {
        return directDrawV53Checkpoint(portal).getBaseFile().exists()
                || new File(portal.getNoBackupFilesDir(), V53_SCRATCH).exists();
    }

    public static void launchDirectDrawV53(Activity portal) {
        if (!"com.charoitx".equals(portal.getPackageName())) return;
        if (directDrawV53Consumed(portal)) {
            showDirectDrawV53(portal);
            return;
        }
        new AlertDialog.Builder(portal).setTitle("Run DirectDraw v53 once?")
                .setMessage("Creates a new private Wine29 test prefix. Tests two real 8-bit to 32-bit DirectDraw blits with exact RGB checks and palette changes. No game, GPU, existing prefix or saves are used. Wait for the test to exit, then copy its report. No taps are needed during the test.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Run once", (dialog, which) -> {
                    if (directDrawV53Consumed(portal)) { showDirectDrawV53(portal); return; }
                    try {
                        recordDirectDrawV53(portal, "reserved", "Owner consent received; reserved one shot.");
                        portal.startActivity(new Intent(portal, WineActivity.class).putExtra("directDrawV53", true));
                    } catch (Exception failure) {
                        new AlertDialog.Builder(portal).setTitle("Could not start v53")
                                .setMessage("The one-shot reservation is preserved. " + failure.getClass().getSimpleName())
                                .setPositiveButton("Close", null).show();
                    }
                }).show();
    }

    private static String directDrawV53Log(Activity portal) throws IOException {
        File base = portal.getNoBackupFilesDir().getCanonicalFile();
        File log = new File(base, V53_SCRATCH + "/directdraw-v53-native.log");
        if (!log.isFile() || !log.getCanonicalFile().equals(log.getAbsoluteFile())) return "";
        try (java.io.RandomAccessFile input = new java.io.RandomAccessFile(log, "r")) {
            long size = input.length();
            byte[] tail = new byte[(int)Math.min(size, 16384L)];
            input.seek(size - tail.length);
            input.readFully(tail);
            String value = new String(tail, StandardCharsets.UTF_8);
            if (size > tail.length && value.indexOf('\n') >= 0)
                value = value.substring(value.indexOf('\n') + 1);
            return value.replaceAll("[\\p{Cntrl}&&[^\\n\\t]]+", " ")
                    .replaceAll("/[^\\s'\"]+", "[path]");
        }
    }

    public static void showDirectDrawV53(Activity portal) {
        StringBuilder report = new StringBuilder("Charoite Portal — Meteorite Alpha\nDirectDraw test v53 — CPU-only indexed-to-RGB conversion\n");
        report.append("Package: ").append(portal.getPackageName()).append("\nAndroid API: ").append(Build.VERSION.SDK_INT).append('\n');
        try {
            org.json.JSONObject row = readDirectDrawV53Checkpoint(portal);
            String phase = row.getString("phase");
            report.append("Recorded build: ").append(row.getLong("build")).append("\nPhase: ").append(phase)
                  .append("\n").append(row.getString("detail")).append('\n');
            boolean normal150 = false;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !"reserved".equals(phase)) {
                ActivityManager manager = portal.getSystemService(ActivityManager.class);
                if (manager != null) {
                    for (ApplicationExitInfo exit : manager.getHistoricalProcessExitReasons(
                            portal.getPackageName(), row.getInt("pid"), 20)) {
                        if (!((portal.getPackageName() + ":wine29_display").equals(exit.getProcessName()))
                                || exit.getPid() != row.getInt("pid")
                                || exit.getTimestamp() < row.getLong("timestamp")) continue;
                        report.append("Android exit reason: ").append(exit.getReason())
                              .append(", status: ").append(exit.getStatus()).append('\n');
                        normal150 = exit.getReason() == ApplicationExitInfo.REASON_EXIT_SELF && exit.getStatus() == 150;
                        break;
                    }
                }
            }
            String log = directDrawV53Log(portal);
            boolean marker = java.util.Arrays.asList(log.split("\\r?\\n")).contains(V49_MARKER);
            report.append("Isolated JNI exit marker: ").append(marker).append('\n');
            if ("fixture".equals(phase) && normal150 && marker)
                report.append("RESULT: PASS — DirectDraw indexed-to-XRGB conversion, both palette phases, guard pixels and preserved indices.\n");
            else report.append("RESULT: NOT VERIFIED — require fixture phase, normal Android exit 150 and isolated JNI marker.\n");
            report.append("No GPU, Android presentation or gameplay claim.\nBounded native log (last 16 KiB, paths redacted):\n").append(log);
        } catch (Exception failure) {
            report.append("RESULT: NOT VERIFIED — ").append(failure.getClass().getSimpleName());
        }
        String body = report.toString();
        new AlertDialog.Builder(portal).setTitle("Wine29 DirectDraw v53 report")
                .setMessage(body).setNegativeButton("Close", null)
                .setPositiveButton("Copy report", (dialog, which) -> copyReportText(portal, "DirectDraw v53", body)).show();
    }

    private static final String V50_SCRATCH = "charoite-next-wine29-directdraw-v50";

    private static AtomicFile v50Checkpoint(Context context) {
        return new AtomicFile(new File(context.getFilesDir(), "wine29-directdraw-v50-report.json"));
    }

    private static org.json.JSONObject readV50(Context context) throws Exception {
        AtomicFile file = v50Checkpoint(context);
        if (!file.getBaseFile().isFile() || file.getBaseFile().length() > 32768)
            throw new IOException("No bounded v50 report");
        return new org.json.JSONObject(new String(file.readFully(), StandardCharsets.UTF_8));
    }

    private static void writeV50(Context context, org.json.JSONObject row) throws IOException {
        AtomicFile file = v50Checkpoint(context);
        FileOutputStream output = file.startWrite();
        try {
            output.write(row.toString().getBytes(StandardCharsets.UTF_8));
            file.finishWrite(output);
        } catch (IOException failure) {
            file.failWrite(output);
            throw failure;
        }
    }

    private static void recordV50(Context context, String phase, String detail) throws Exception {
        org.json.JSONObject row = new org.json.JSONObject();
        row.put("phase", phase);
        row.put("pid", android.os.Process.myPid());
        row.put("timestamp", System.currentTimeMillis());
        row.put("build", context.getPackageManager().getPackageInfo(context.getPackageName(), 0).getLongVersionCode());
        row.put("frames", 0);
        row.put("hwnd", 0);
        String safe = detail.replaceAll("/[^\\s'\"]+", "[path]");
        row.put("detail", safe.substring(0, Math.min(safe.length(), 10000)));
        writeV50(context, row);
    }

    private static boolean v50Consumed(Activity portal) {
        return v50Checkpoint(portal).getBaseFile().exists()
                || new File(portal.getNoBackupFilesDir(), V50_SCRATCH).exists();
    }

    public static void launchDirectDrawV50(Activity portal) {
        if (!"com.charoitx".equals(portal.getPackageName())) return;
        if (v50Consumed(portal)) { showDirectDrawV50(portal); return; }
        new AlertDialog.Builder(portal).setTitle("Run DirectDraw v50 once?")
                .setMessage("Creates a new private Wine29 test prefix. Tests two visible CPU-only primary surface frames. Wait without tapping, then copy the report. No GPU, game, existing prefix or saves are used.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Run once", (dialog, which) -> {
                    if (v50Consumed(portal)) { showDirectDrawV50(portal); return; }
                    try {
                        recordV50(portal, "reserved", "Owner consent received; reserved one shot.");
                        portal.startActivity(new Intent(portal, WineActivity.class).putExtra("directDrawV50", true));
                    } catch (Exception failure) {
                        new AlertDialog.Builder(portal).setTitle("Could not start v50")
                                .setMessage("One-shot reservation preserved. " + failure.getClass().getSimpleName())
                                .setPositiveButton("Close", null).show();
                    }
                }).show();
    }

    private static String directDrawV50Log(Activity portal) throws IOException {
        File base = portal.getNoBackupFilesDir().getCanonicalFile();
        File log = new File(base, V50_SCRATCH + "/directdraw-v50-native.log");
        if (!log.isFile() || !log.getCanonicalFile().equals(log.getAbsoluteFile())) return "";
        try (java.io.RandomAccessFile input = new java.io.RandomAccessFile(log, "r")) {
            long size = input.length();
            byte[] tail = new byte[(int)Math.min(size, 16384L)];
            input.seek(size - tail.length);
            input.readFully(tail);
            String value = new String(tail, StandardCharsets.UTF_8);
            if (size > tail.length && value.indexOf('\n') >= 0)
                value = value.substring(value.indexOf('\n') + 1);
            return value.replaceAll("[\\p{Cntrl}&&[^\\n\\t]]+", " ")
                    .replaceAll("/[^\\s'\"]+", "[path]");
        }
    }

    public static void showDirectDrawV50(Activity portal) {
        StringBuilder report = new StringBuilder("Charoite Portal — Meteorite Alpha\nDirectDraw test v50 — CPU-only primary presentation\n");
        report.append("Package: ").append(portal.getPackageName()).append("\nAndroid API: ").append(Build.VERSION.SDK_INT).append('\n');
        try {
            org.json.JSONObject row = readV50(portal);
            String phase = row.getString("phase");
            report.append("Recorded build: ").append(row.getLong("build")).append("\nPhase: ").append(phase)
                    .append("\n").append(row.getString("detail")).append('\n');
            int frames = row.getInt("frames");
            report.append("Android ordered primary frames: ").append(frames).append("/2, hwnd ")
                    .append(Integer.toHexString(row.getInt("hwnd"))).append('\n');
            boolean normal99 = false;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !"reserved".equals(phase)) {
                ActivityManager manager = portal.getSystemService(ActivityManager.class);
                if (manager != null) {
                    for (ApplicationExitInfo exit : manager.getHistoricalProcessExitReasons(
                            portal.getPackageName(), row.getInt("pid"), 20)) {
                        if (!((portal.getPackageName() + ":wine29_display").equals(exit.getProcessName()))
                                || exit.getPid() != row.getInt("pid")
                                || exit.getTimestamp() < row.getLong("timestamp")) continue;
                        report.append("Android exit reason: ").append(exit.getReason())
                                .append(", status: ").append(exit.getStatus()).append('\n');
                        normal99 = exit.getReason() == ApplicationExitInfo.REASON_EXIT_SELF && exit.getStatus() == 99;
                        break;
                    }
                }
            }
            String log = directDrawV50Log(portal);
            boolean marker = java.util.Arrays.asList(log.split("\\r?\\n")).contains(V49_MARKER);
            report.append("Isolated JNI exit marker: ").append(marker).append('\n');
            boolean windowsVerified = "fixture".equals(phase) && normal99 && marker;
            report.append("Win32 DCs: ").append(windowsVerified ? "VERIFIED both frames" : "NOT VERIFIED").append('\n');
            if (windowsVerified && frames == 2 && row.getInt("hwnd") != 0)
                report.append("RESULT: PASS — DirectDraw primary Blt and two ordered Android frames.\n");
            else report.append("RESULT: NOT VERIFIED — require fixture phase, exit 99, JNI marker and both Android frames.\n");
            report.append("No GPU or gameplay claim.\nBounded native log (last 16 KiB, paths redacted):\n").append(log);
        } catch (Exception failure) {
            report.append("RESULT: NOT VERIFIED — ").append(failure.getClass().getSimpleName());
        }
        String body = report.toString();
        new AlertDialog.Builder(portal).setTitle("Wine29 DirectDraw v50 report")
                .setMessage(body).setNegativeButton("Close", null)
                .setPositiveButton("Copy report", (dialog, which) -> copyReportText(portal, "DirectDraw v50", body)).show();
    }

    private static final String V51_SCRATCH = "charoite-next-wine29-directdraw-v51";

    private static AtomicFile v51Checkpoint(Context context) {
        return new AtomicFile(new File(context.getFilesDir(), "wine29-directdraw-v51-report.json"));
    }

    private static org.json.JSONObject readV51(Context context) throws Exception {
        AtomicFile file = v51Checkpoint(context);
        if (!file.getBaseFile().isFile() || file.getBaseFile().length() > 32768)
            throw new IOException("No bounded v51 report");
        return new org.json.JSONObject(new String(file.readFully(), StandardCharsets.UTF_8));
    }

    private static void writeV51(Context context, org.json.JSONObject row) throws IOException {
        AtomicFile file = v51Checkpoint(context);
        FileOutputStream output = file.startWrite();
        try {
            output.write(row.toString().getBytes(StandardCharsets.UTF_8));
            file.finishWrite(output);
        } catch (IOException failure) {
            file.failWrite(output);
            throw failure;
        }
    }

    private static void recordV51(Context context, String phase, String detail) throws Exception {
        org.json.JSONObject row = new org.json.JSONObject();
        row.put("phase", phase);
        row.put("pid", android.os.Process.myPid());
        row.put("timestamp", System.currentTimeMillis());
        row.put("build", context.getPackageManager().getPackageInfo(context.getPackageName(), 0).getLongVersionCode());
        row.put("frames", 0);
        row.put("hwnd", 0);
        String safe = detail.replaceAll("/[^\\s'\"]+", "[path]");
        row.put("detail", safe.substring(0, Math.min(safe.length(), 10000)));
        writeV51(context, row);
    }

    private static boolean v51Consumed(Activity portal) {
        return v51Checkpoint(portal).getBaseFile().exists()
                || new File(portal.getNoBackupFilesDir(), V51_SCRATCH).exists();
    }

    public static void launchDirectDrawV51(Activity portal) {
        if (!"com.charoitx".equals(portal.getPackageName())) return;
        if (v51Consumed(portal)) { showDirectDrawV51(portal); return; }
        new AlertDialog.Builder(portal).setTitle("Run DirectDraw v51 once?")
                .setMessage("Creates a new private Wine29 test prefix. Tests two visible CPU-only sprite frames with scaling and transparent color key. Wait without tapping, then copy the report. No GPU, game, existing prefix or saves are used.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Run once", (dialog, which) -> {
                    if (v51Consumed(portal)) { showDirectDrawV51(portal); return; }
                    try {
                        recordV51(portal, "reserved", "Owner consent received; reserved one shot.");
                        portal.startActivity(new Intent(portal, WineActivity.class).putExtra("directDrawV51", true));
                    } catch (Exception failure) {
                        new AlertDialog.Builder(portal).setTitle("Could not start v51")
                                .setMessage("One-shot reservation preserved. " + failure.getClass().getSimpleName())
                                .setPositiveButton("Close", null).show();
                    }
                }).show();
    }

    private static String directDrawV51Log(Activity portal) throws IOException {
        File base = portal.getNoBackupFilesDir().getCanonicalFile();
        File log = new File(base, V51_SCRATCH + "/directdraw-v51-native.log");
        if (!log.isFile() || !log.getCanonicalFile().equals(log.getAbsoluteFile())) return "";
        try (java.io.RandomAccessFile input = new java.io.RandomAccessFile(log, "r")) {
            long size = input.length();
            byte[] tail = new byte[(int)Math.min(size, 16384L)];
            input.seek(size - tail.length);
            input.readFully(tail);
            String value = new String(tail, StandardCharsets.UTF_8);
            if (size > tail.length && value.indexOf('\n') >= 0)
                value = value.substring(value.indexOf('\n') + 1);
            return value.replaceAll("[\\p{Cntrl}&&[^\\n\\t]]+", " ")
                    .replaceAll("/[^\\s'\"]+", "[path]");
        }
    }

    public static void showDirectDrawV51(Activity portal) {
        StringBuilder report = new StringBuilder("Charoite Portal — Meteorite Alpha\nDirectDraw test v51 — CPU-only sprite composition\n");
        report.append("Package: ").append(portal.getPackageName()).append("\nAndroid API: ").append(Build.VERSION.SDK_INT).append('\n');
        try {
            org.json.JSONObject row = readV51(portal);
            String phase = row.getString("phase");
            report.append("Recorded build: ").append(row.getLong("build")).append("\nPhase: ").append(phase)
                    .append("\n").append(row.getString("detail")).append('\n');
            int frames = row.getInt("frames");
            report.append("Android ordered sprite frames: ").append(frames).append("/2, hwnd ")
                    .append(Integer.toHexString(row.getInt("hwnd"))).append('\n');
            boolean normal111 = false;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !"reserved".equals(phase)) {
                ActivityManager manager = portal.getSystemService(ActivityManager.class);
                if (manager != null) {
                    for (ApplicationExitInfo exit : manager.getHistoricalProcessExitReasons(
                            portal.getPackageName(), row.getInt("pid"), 20)) {
                        if (!((portal.getPackageName() + ":wine29_display").equals(exit.getProcessName()))
                                || exit.getPid() != row.getInt("pid")
                                || exit.getTimestamp() < row.getLong("timestamp")) continue;
                        report.append("Android exit reason: ").append(exit.getReason())
                                .append(", status: ").append(exit.getStatus()).append('\n');
                        normal111 = exit.getReason() == ApplicationExitInfo.REASON_EXIT_SELF && exit.getStatus() == 111;
                        break;
                    }
                }
            }
            String log = directDrawV51Log(portal);
            boolean marker = java.util.Arrays.asList(log.split("\\r?\\n")).contains(V49_MARKER);
            report.append("Isolated JNI exit marker: ").append(marker).append('\n');
            boolean windowsVerified = "fixture".equals(phase) && normal111 && marker;
            report.append("Win32 sprite composition / DCs: ").append(windowsVerified ? "VERIFIED both frames" : "NOT VERIFIED").append('\n');
            if (windowsVerified && frames == 2 && row.getInt("hwnd") != 0)
                report.append("RESULT: PASS — DirectDraw stretch, color fill, color key, primary Blt and two ordered Android sprite frames.\n");
            else report.append("RESULT: NOT VERIFIED — require fixture phase, exit 111, JNI marker and both Android frames.\n");
            report.append("No GPU or gameplay claim.\nBounded native log (last 16 KiB, paths redacted):\n").append(log);
        } catch (Exception failure) {
            report.append("RESULT: NOT VERIFIED — ").append(failure.getClass().getSimpleName());
        }
        String body = report.toString();
        new AlertDialog.Builder(portal).setTitle("Wine29 DirectDraw v51 report")
                .setMessage(body).setNegativeButton("Close", null)
                .setPositiveButton("Copy report", (dialog, which) -> copyReportText(portal, "DirectDraw v51", body)).show();
    }

    private static final String V59_SCRATCH = "charoite-next-wine29-directdraw-v59";

    private static AtomicFile v59Checkpoint(Context context) {
        return new AtomicFile(new File(context.getFilesDir(), "wine29-directdraw-v59-report.json"));
    }

    private static org.json.JSONObject readV59(Context context) throws Exception {
        AtomicFile file = v59Checkpoint(context);
        if (!file.getBaseFile().isFile() || file.getBaseFile().length() > 32768)
            throw new IOException("No bounded v59 report");
        return new org.json.JSONObject(new String(file.readFully(), StandardCharsets.UTF_8));
    }

    private static final String V68_SCRATCH = "charoite-next-wine29-waveout-v68";
    private static AtomicFile v68Checkpoint(Context context) {
        return new AtomicFile(new File(context.getFilesDir(), "wine29-waveout-v68-report.json"));
    }
    private static org.json.JSONObject readV68(Context context) throws Exception {
        AtomicFile file = v68Checkpoint(context);
        if (!file.getBaseFile().isFile() || file.getBaseFile().length() > 32768)
            throw new IOException("Missing or oversized v68 report");
        return new org.json.JSONObject(new String(file.readFully(), StandardCharsets.UTF_8));
    }
    private static void writeV68(Context context, org.json.JSONObject row) throws IOException {
        AtomicFile file = v68Checkpoint(context);
        FileOutputStream output = file.startWrite();
        try {
            output.write(row.toString().getBytes(StandardCharsets.UTF_8));
            file.finishWrite(output);
        } catch (IOException failure) {
            file.failWrite(output);
            throw failure;
        }
    }

    private static void recordV68(Context context, String phase, String detail) throws Exception {
        org.json.JSONObject row = new org.json.JSONObject();
        row.put("phase", phase);
        row.put("pid", android.os.Process.myPid());
        row.put("timestamp", System.currentTimeMillis());
        row.put("build", context.getPackageManager().getPackageInfo(context.getPackageName(), 0).getLongVersionCode());
        row.put("frames", 0);
        row.put("hwnd", 0);
        String safe = detail.replaceAll("/[^\\s'\"]+", "[path]");
        row.put("detail", safe.substring(0, Math.min(safe.length(), 10000)));
        writeV68(context, row);
    }

    public static boolean v68Consumed(Activity portal) {
        return v68Checkpoint(portal).getBaseFile().exists()
                || new File(portal.getNoBackupFilesDir(), V68_SCRATCH).exists();
    }

    public static void openWaveOutTest(Activity portal) {
        if (!"com.charoitx".equals(portal.getPackageName())) return;
        if (v68Consumed(portal)) { showWaveOutV68(portal); return; }
        new AlertDialog.Builder(portal).setTitle("Run Windows audio v68 once?")
                .setMessage("Set media volume low. Keep this screen open and listen for three rising tones. After exit, open System → Saved test reports → Windows audio v68. Uses a new private Wine prefix. No games or saves are used.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Run once", (dialog, which) -> {
                    if (v68Consumed(portal)) { showWaveOutV68(portal); return; }
                    try {
                        recordV68(portal, "reserved", "Owner consent received; reserved one shot.");
                        portal.startActivity(new Intent(portal, WineActivity.class).putExtra("waveOutV68", true));
                    } catch (Exception failure) {
                        new AlertDialog.Builder(portal).setTitle("Could not start v68")
                                .setMessage("One-shot reservation preserved. " + failure.getClass().getSimpleName())
                                .setPositiveButton("Close", null).show();
                    }
                }).show();
    }

    private static String waveOutV68Log(Activity portal) throws IOException {
        File base = portal.getNoBackupFilesDir().getCanonicalFile();
        File log = new File(base, V68_SCRATCH + "/waveout-v68-native.log");
        if (!log.isFile() || !log.getCanonicalFile().equals(log.getAbsoluteFile())) return "";
        try (java.io.RandomAccessFile input = new java.io.RandomAccessFile(log, "r")) {
            long size = input.length();
            byte[] tail = new byte[(int)Math.min(size, 16384L)];
            input.seek(size - tail.length);
            input.readFully(tail);
            String value = new String(tail, StandardCharsets.UTF_8);
            if (size > tail.length && value.indexOf('\n') >= 0)
                value = value.substring(value.indexOf('\n') + 1);
            return value.replaceAll("[\\p{Cntrl}&&[^\\n\\t]]+", " ")
                    .replaceAll("/[^\\s'\"]+", "[path]");
        }
    }


    public static void showWaveOutV68(Activity portal) {
        StringBuilder report=new StringBuilder("Charoite Portal — Meteorite Alpha\nWindows audio v68 — waveOut\n");
        try {
            org.json.JSONObject row=readV68(portal);
            String phase=row.getString("phase");
            report.append("Package: ").append(portal.getPackageName()).append("\nAndroid API: ").append(Build.VERSION.SDK_INT)
                  .append("\nRecorded build: ").append(row.getLong("build")).append("\nPhase: ").append(phase)
                  .append("\n").append(row.getString("detail")).append('\n');
            int expected=180;
            String[] errors={"no output device","event creation","open device","prepare header","submit buffer",
                    "completion timeout","early completion","unprepare header","close device"};
            boolean normalExit = false;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !"reserved".equals(phase)) {
                ActivityManager manager = portal.getSystemService(ActivityManager.class);
                if (manager != null) {
                    for (ApplicationExitInfo exit : manager.getHistoricalProcessExitReasons(
                            portal.getPackageName(), row.getInt("pid"), 20)) {
                        if (!((portal.getPackageName() + ":wine29_display").equals(exit.getProcessName()))
                                || exit.getPid() != row.getInt("pid")
                                || exit.getTimestamp() < row.getLong("timestamp")) continue;
                        report.append("Android exit reason: ").append(exit.getReason())
                                .append(", status: ").append(exit.getStatus()).append('\n');
                        if (exit.getReason() == ApplicationExitInfo.REASON_EXIT_SELF && exit.getStatus() != expected)
                            report.append("Windows checkpoint: ").append(exit.getStatus()>=181 && exit.getStatus()<=189 ? errors[exit.getStatus()-181] : "unexpected exit").append('\n');
                        normalExit = exit.getReason() == ApplicationExitInfo.REASON_EXIT_SELF && exit.getStatus() == expected;
                        break;
                    }
                }
            }
            String log=waveOutV68Log(portal);
            boolean marker = java.util.Arrays.asList(log.split("\\r?\\n")).contains(V49_MARKER);
            report.append("Isolated JNI exit marker: ").append(marker).append('\n');
            boolean windowsVerified = "fixture".equals(phase) && normalExit && marker;
            report.append(windowsVerified ? "RESULT: PASS — waveOut buffer completed and device closed.\n"
                    : "RESULT: NOT VERIFIED — require fixture, normal exit 180 and JNI marker.\n");
            report.append("Confirm three rising tones by ear.\nBounded native log (paths redacted):\n").append(log);
        } catch (Exception failure) {
            report.append("RESULT: NOT VERIFIED — ").append(failure.getClass().getSimpleName());
        }
        String body = report.toString();
        new AlertDialog.Builder(portal).setTitle("Windows audio v68 report")
                .setMessage(body).setNegativeButton("Close", null)
                .setPositiveButton("Copy report", (dialog, which) -> copyReportText(portal, "Windows audio v68", body)).show();
    }


    private static final String V67_ORIGINAL = "charoite-next-wine29-directdraw-v67";
    private static final String V67_SCRATCH = "charoite-next-wine29-directdraw-v67r";

    private static AtomicFile v67Checkpoint(Context context) {
        return new AtomicFile(new File(context.getFilesDir(), "wine29-directdraw-v67-recheck-report.json"));
    }

    private static AtomicFile originalV67(Context context) {
        return new AtomicFile(new File(context.getFilesDir(), "wine29-directdraw-v67-report.json"));
    }

    private static org.json.JSONObject readV67(Context context) throws Exception {
        return readV67(v67Checkpoint(context));
    }

    private static org.json.JSONObject readV67(AtomicFile file) throws Exception {
        if (!file.getBaseFile().isFile() || file.getBaseFile().length() > 32768)
            throw new IOException("No bounded v67 report");
        return new org.json.JSONObject(new String(file.readFully(), StandardCharsets.UTF_8));
    }

    private static final String V66_SCRATCH = "charoite-next-wine29-directdraw-v66";

    private static AtomicFile v66Checkpoint(Context context) {
        return new AtomicFile(new File(context.getFilesDir(), "wine29-directdraw-v66-report.json"));
    }

    private static org.json.JSONObject readV66(Context context) throws Exception {
        AtomicFile file = v66Checkpoint(context);
        if (!file.getBaseFile().isFile() || file.getBaseFile().length() > 32768)
            throw new IOException("No bounded v66 report");
        return new org.json.JSONObject(new String(file.readFully(), StandardCharsets.UTF_8));
    }

    private static final String V65_SCRATCH = "charoite-next-wine29-directdraw-v65";

    private static AtomicFile v65Checkpoint(Context context) {
        return new AtomicFile(new File(context.getFilesDir(), "wine29-directdraw-v65-report.json"));
    }

    private static org.json.JSONObject readV65(Context context) throws Exception {
        AtomicFile file = v65Checkpoint(context);
        if (!file.getBaseFile().isFile() || file.getBaseFile().length() > 32768)
            throw new IOException("No bounded v65 report");
        return new org.json.JSONObject(new String(file.readFully(), StandardCharsets.UTF_8));
    }

    private static final String V64_SCRATCH = "charoite-next-wine29-directdraw-v64";

    private static AtomicFile v64Checkpoint(Context context) {
        return new AtomicFile(new File(context.getFilesDir(), "wine29-directdraw-v64-report.json"));
    }

    private static org.json.JSONObject readV64(Context context) throws Exception {
        AtomicFile file = v64Checkpoint(context);
        if (!file.getBaseFile().isFile() || file.getBaseFile().length() > 32768)
            throw new IOException("No bounded v64 report");
        return new org.json.JSONObject(new String(file.readFully(), StandardCharsets.UTF_8));
    }

    private static final String V63_SCRATCH = "charoite-next-wine29-directdraw-v63";

    private static AtomicFile v63Checkpoint(Context context) {
        return new AtomicFile(new File(context.getFilesDir(), "wine29-directdraw-v63-report.json"));
    }

    private static org.json.JSONObject readV63(Context context) throws Exception {
        AtomicFile file = v63Checkpoint(context);
        if (!file.getBaseFile().isFile() || file.getBaseFile().length() > 32768)
            throw new IOException("No bounded v63 report");
        return new org.json.JSONObject(new String(file.readFully(), StandardCharsets.UTF_8));
    }

    private static final String V62_SCRATCH = "charoite-next-wine29-directdraw-v62";

    private static AtomicFile v62Checkpoint(Context context) {
        return new AtomicFile(new File(context.getFilesDir(), "wine29-directdraw-v62-report.json"));
    }

    private static org.json.JSONObject readV62(Context context) throws Exception {
        AtomicFile file = v62Checkpoint(context);
        if (!file.getBaseFile().isFile() || file.getBaseFile().length() > 32768)
            throw new IOException("No bounded v62 report");
        return new org.json.JSONObject(new String(file.readFully(), StandardCharsets.UTF_8));
    }

    private static final String V61_SCRATCH = "charoite-next-wine29-directdraw-v61";

    private static AtomicFile v61Checkpoint(Context context) {
        return new AtomicFile(new File(context.getFilesDir(), "wine29-directdraw-v61-report.json"));
    }

    private static org.json.JSONObject readV61(Context context) throws Exception {
        AtomicFile file = v61Checkpoint(context);
        if (!file.getBaseFile().isFile() || file.getBaseFile().length() > 32768)
            throw new IOException("No bounded v61 report");
        return new org.json.JSONObject(new String(file.readFully(), StandardCharsets.UTF_8));
    }

    private static final String V60_SCRATCH = "charoite-next-wine29-directdraw-v60";

    private static AtomicFile v60Checkpoint(Context context) {
        return new AtomicFile(new File(context.getFilesDir(), "wine29-directdraw-v60-report.json"));
    }

    private static org.json.JSONObject readV60(Context context) throws Exception {
        AtomicFile file = v60Checkpoint(context);
        if (!file.getBaseFile().isFile() || file.getBaseFile().length() > 32768)
            throw new IOException("No bounded v60 report");
        return new org.json.JSONObject(new String(file.readFully(), StandardCharsets.UTF_8));
    }

    private static final String V71_FIRST="charoite-next-wine29-directdraw-v71";
    private static final String V71_SCRATCH="charoite-next-wine29-directdraw-v71r";
    private static AtomicFile v71Checkpoint(Context context) {
        return new AtomicFile(new File(context.getFilesDir(),"wine29-directdraw-v71-retry-report.json"));
    }
    private static AtomicFile v71FirstCheckpoint(Context context) {
        return new AtomicFile(new File(context.getFilesDir(),"wine29-directdraw-v71-report.json"));
    }
    private static org.json.JSONObject readV71(Context context) throws Exception {
        return readV71(v71Checkpoint(context));
    }
    private static org.json.JSONObject readV71(AtomicFile file) throws Exception {
        if (!file.getBaseFile().isFile() || file.getBaseFile().length()>32768)
            throw new IOException("Missing or oversized recovery report");
        return new org.json.JSONObject(new String(file.readFully(),StandardCharsets.UTF_8));
    }
    public static void showDirectDrawV71(Activity portal) {
        showDriftReport(portal,true,true,false,true,true);
    }
    private static final String V72_FIRST="charoite-next-wine29-directdraw-v72";
    private static final String V72_SCRATCH="charoite-next-wine29-directdraw-v72r";
    private static AtomicFile v72Original(Context context) {
        return new AtomicFile(new File(context.getFilesDir(),"wine29-directdraw-v72-report.json"));
    }
    private static AtomicFile v72Checkpoint(Context context) {
        return new AtomicFile(new File(context.getFilesDir(),"wine29-directdraw-v72-retry-report.json"));
    }
    private static final String V73_SCRATCH="charoite-next-wine29-directdraw-v73";
    private static AtomicFile v73Checkpoint(Context context) {
        return new AtomicFile(new File(context.getFilesDir(),"wine29-directdraw-v73-report.json"));
    }
    private static org.json.JSONObject readV73(Context context) throws Exception {
        return readV71(v73Checkpoint(context));
    }
    public static void showDirectDrawV73(Activity portal) {
        showDriftReport(portal,true,true,false,true,true,true,true);
    }
    private static final String V74_SCRATCH="charoite-next-wine29-directdraw-v74";
    private static AtomicFile v74Checkpoint(Context context) {
        return new AtomicFile(new File(context.getFilesDir(),"wine29-directdraw-v74-report.json"));
    }
    private static org.json.JSONObject readV74(Context context) throws Exception {
        return readV71(v74Checkpoint(context));
    }
    public static void showDirectDrawV74(Activity portal) {
        showDriftReport(portal,true,true,false,true,true,true,74);
    }
    private static final String V75_SCRATCH="charoite-next-wine29-directdraw-v75";
    private static AtomicFile v75Checkpoint(Context context) {
        return new AtomicFile(new File(context.getFilesDir(),"wine29-directdraw-v75-report.json"));
    }
    private static org.json.JSONObject readV75(Context context) throws Exception {
        return readV71(v75Checkpoint(context));
    }
    public static void showDirectDrawV75(Activity portal) {
        showDriftReport(portal,true,true,false,true,true,true,75);
    }
    private static final String V76_SCRATCH="charoite-next-wine29-directdraw-v76";
    private static AtomicFile v76Checkpoint(Context context) {
        return new AtomicFile(new File(context.getFilesDir(),"wine29-directdraw-v76-report.json"));
    }
    private static org.json.JSONObject readV76(Context context) throws Exception {
        return readV71(v76Checkpoint(context));
    }
    public static void showDirectDrawV76(Activity portal) {
        showDriftReport(portal,true,true,false,true,true,true,76);
    }
    private static void writeV76(Context context, org.json.JSONObject row) throws IOException {
        AtomicFile file = v76Checkpoint(context);
        FileOutputStream output = file.startWrite();
        try {
            output.write(row.toString().getBytes(StandardCharsets.UTF_8));
            file.finishWrite(output);
        } catch (IOException failure) {
            file.failWrite(output);
            throw failure;
        }
    }

    private static void recordV76(Context context, String phase, String detail) throws Exception {
        org.json.JSONObject row = new org.json.JSONObject();
        row.put("phase", phase);
        row.put("pid", android.os.Process.myPid());
        row.put("timestamp", System.currentTimeMillis());
        row.put("build", context.getPackageManager().getPackageInfo(context.getPackageName(), 0).getLongVersionCode());
        row.put("frames", 0);
        row.put("hwnd", 0);
        String safe = detail.replaceAll("/[^\\s'\"]+", "[path]");
        row.put("detail", safe.substring(0, Math.min(safe.length(), 10000)));
        writeV76(context, row);
    }

    public static boolean v76Consumed(Activity portal) {
        return v76Checkpoint(portal).getBaseFile().exists()
                || new File(portal.getNoBackupFilesDir(), V76_SCRATCH).exists();
    }

    public static void openRecoveryTest(Activity portal) {
        if (!"com.charoitx".equals(portal.getPackageName())) return;
        if (v76Consumed(portal)) { showDirectDrawV76(portal); return; }
        new AlertDialog.Builder(portal).setTitle("Run v76 double recovery?")
                .setMessage("Keep portrait and media volume low. The app will go to the background TWICE.\n\n1. Hold FIRE and steer below orange targets to shoot them.\n2. Each time the app disappears, lift both thumbs. Wait 5 seconds and return via Recents.\n3. Wait for Resume. Hold FIRE, move and shoot targets again. Listen for audio after both returns.\n4. Lift on green.\n\nOne attempt. Previous reports stay saved.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Run once", (dialog, which) -> {
                    if (v76Consumed(portal)) { showDirectDrawV76(portal); return; }
                    try {
                        recordV76(portal, "reserved", "Owner consent received; reserved one shot.");
                        portal.startActivity(new Intent(portal, WineActivity.class).putExtra("directDrawV76", true));
                    } catch (Exception failure) {
                        new AlertDialog.Builder(portal).setTitle("Could not start v76")
                                .setMessage("One-shot reservation preserved. " + failure.getClass().getSimpleName())
                                .setPositiveButton("Close", null).show();
                    }
                }).show();
    }

    private static String directDrawV71Log(Activity portal,boolean first,boolean live,int recoveryVersion) throws IOException {
        File base = portal.getNoBackupFilesDir().getCanonicalFile();
        File log = new File(base, recoveryVersion==76 ? V76_SCRATCH + "/directdraw-v76-native.log" : recoveryVersion==75 ? V75_SCRATCH + "/directdraw-v75-native.log" : recoveryVersion==74 ? V74_SCRATCH + "/directdraw-v74-native.log" : recoveryVersion==73 ? V73_SCRATCH + "/directdraw-v73-native.log" : live ? (first ? V72_FIRST : V72_SCRATCH) + "/directdraw-v72-native.log" : (first ? V71_FIRST : V71_SCRATCH) + "/directdraw-v71-native.log");
        if (!log.isFile() || !log.getCanonicalFile().equals(log.getAbsoluteFile())) return "";
        try (java.io.RandomAccessFile input = new java.io.RandomAccessFile(log, "r")) {
            long size = input.length();
            byte[] tail = new byte[(int)Math.min(size, 16384L)];
            input.seek(size - tail.length);
            input.readFully(tail);
            String value = new String(tail, StandardCharsets.UTF_8);
            if (size > tail.length && value.indexOf('\n') >= 0)
                value = value.substring(value.indexOf('\n') + 1);
            return value.replaceAll("[\\p{Cntrl}&&[^\\n\\t]]+", " ")
                    .replaceAll("/[^\\s'\"]+", "[path]");
        }
    }

    private static String patchRoot87(int n) {
        if (n==9) return com.charoitegames.core.CharoiteWine29V28FocusedInfProbe.ROOT89;
        if (n>=7) return com.charoitegames.core.CharoiteWine29V28FocusedInfProbe.ROOT88+n;
        if (n==6) return com.charoitegames.core.CharoiteWine29V28FocusedInfProbe.CONTROLS87;
        return n==5 ? com.charoitegames.core.CharoiteWine29V28FocusedInfProbe.ALIGN87 : com.charoitegames.core.CharoiteWine29V28FocusedInfProbe.RETRY87;
    }
    private static File retryDrive87(Context c,int n) {
        return new File(c.getNoBackupFilesDir(),patchRoot87(n)+"/prefix/drive_c");
    }
    private void signalRetry87(int hwnd,int width,int height) {
        if (session86<4 || hwnd==desktopHwnd || width!=640 || height!=410) return;
        try {
            File ready=new File(retryDrive87(this,session86),"surface.ready");
            if (ready.getAbsoluteFile().equals(ready.getCanonicalFile())) ready.createNewFile();
        } catch (IOException ignored) {
            // Win32 has a bounded fallback if the callback or this signal is absent.
        }
    }
    static boolean describePrimary87(byte[] raw,StringBuilder text) throws IOException {
        if (raw.length!=44) throw new IOException("Incomplete display trace");
        java.nio.ByteBuffer data=java.nio.ByteBuffer.wrap(raw).order(java.nio.ByteOrder.LITTLE_ENDIAN);
        int ready=data.getInt(),count=data.getInt(),ok=data.getInt(40);
        if (count<1 || count>4 || (ready&~1)!=0 || (ok&~1)!=0) throw new IOException("Invalid display trace");
        text.append("Android texture signal seen: ").append(ready==1).append('\n');
        int last=0;
        for (int i=1;i<=count;i++) {
            last=data.getInt();
            text.append(String.format(java.util.Locale.ROOT,"Primary %d · HRESULT 0x%08X · %d ms\n",i,last,data.getInt()));
        }
        text.append("Primary created: ").append(ok==1).append('\n');
        return ok==1 && last>=0;
    }
    static void describePresent89(byte[] raw,StringBuilder text) throws IOException {
        if (raw.length!=36) throw new IOException("Incomplete presentation trace");
        java.nio.ByteBuffer data=java.nio.ByteBuffer.wrap(raw).order(java.nio.ByteOrder.LITTLE_ENDIAN);
        int frame=data.getInt(),tries=data.getInt(),blits=data.getInt(),first=data.getInt(),last=data.getInt();
        int restores=data.getInt(),restore=data.getInt(),hidden=data.getInt(),status=data.getInt();
        if (frame<1 || tries<0 || tries>4 || blits<0 || blits>tries || restores<0 || restores>blits
                || hidden<0 || hidden>tries-blits) throw new IOException("Invalid presentation trace");
        text.append("Presentation frame / attempts / hidden waits: ").append(frame).append(" / ")
                .append(tries).append(" / ").append(hidden).append('\n');
        if (blits>0) text.append(String.format(java.util.Locale.ROOT,
                "Primary Blt count / first / last HRESULT: %d / 0x%08X / 0x%08X\n",blits,first,last));
        if (restores>0) text.append(String.format(java.util.Locale.ROOT,
                "Restore calls / last HRESULT: %d / 0x%08X\n",restores,restore));
        text.append("Presentation status: ").append(status).append('\n');
    }

    private static boolean primary87(Context c,int n,StringBuilder text) throws IOException {
        File trace=new File(retryDrive87(c,n),"primary.bin");
        if (!trace.getAbsoluteFile().equals(trace.getCanonicalFile()) || trace.length()!=44) {
            text.append("Primary trace unavailable\n");
            return false;
        }
        return describePrimary87(Files.readAllBytes(trace.toPath()),text);
    }

    private int session86;
    private static AtomicFile checkpoint86(Context c,int n) {
        if (n==9) return new AtomicFile(new File(c.getFilesDir(),"wine29-library-v89.json"));
        if (n>=7) return new AtomicFile(new File(c.getFilesDir(),"wine29-resume-v88-"+n+".json"));
        if (n==6) return new AtomicFile(new File(c.getFilesDir(),"wine29-controls-v87.json"));
        if (n==5) return new AtomicFile(new File(c.getFilesDir(),"wine29-upgrade-v87s.json"));
        if (n==4) return new AtomicFile(new File(c.getFilesDir(),"wine29-upgrade-v87r.json"));
        if (n==3) return new AtomicFile(new File(c.getFilesDir(),"wine29-upgrade-v87.json"));
        return new AtomicFile(new File(c.getFilesDir(),"wine29-installed-v86-"+n+".json"));
    }
    private static org.json.JSONObject row86(Context c,int n) throws Exception {
        AtomicFile f=checkpoint86(c,n);
        if (f.getBaseFile().length()>32768) throw new IOException("Oversized report");
        return new org.json.JSONObject(new String(f.readFully(),StandardCharsets.UTF_8));
    }
    private static long build86(Context c) throws Exception {
        return c.getPackageManager().getPackageInfo(c.getPackageName(),0).getLongVersionCode();
    }
    private static void reserve86(Activity portal,int n) {
        try {
            AtomicFile f=checkpoint86(portal,n);
            if (f.getBaseFile().exists()) return;
            org.json.JSONObject row=new org.json.JSONObject().put("phase","reserved")
                    .put("portal",android.os.Process.myPid()).put("build",build86(portal));
            writeStreamRow(f,row);
            portal.startActivity(new Intent(portal,WineActivity.class).putExtra("installed86",n));
        } catch (Exception error) {
            new AlertDialog.Builder(portal).setMessage((n>=7 ? "Could not open V88. " : n>=3 ? "Could not open V87. " : "Could not open V86. ")+error.getClass().getSimpleName())
                    .setPositiveButton("Close",null).show();
        }
    }
    private static int verify86(Activity portal,int n,int prior,StringBuilder text) throws Exception {
        org.json.JSONObject r=row86(portal,n);
        boolean free=n==9 && r.optBoolean("free91");
        int hits=r.optInt("hits");
        text.append("\nSession ").append(n).append(" · Portal PID ").append(r.optInt("portal"))
            .append(" · ").append(r.optString("phase")).append('\n');
        if (!"fixture".equals(r.optString("phase"))) {
            String detail=r.optString("detail");
            text.append(detail.substring(Math.max(0,detail.length()-1400))).append('\n');
            throw new IOException("Game launch incomplete");
        }
        if (n==9 && r.optBoolean("audioRetry89")) text.append(free ? "CrystalDrift91" : r.optBoolean("display89") ? "CrystalDrift89b" : "CrystalDrift89a").append(" · Wine audio registration completed · prior hits ").append(prior).append('\n');
        if (n>=6) text.append("Samples / frame strip / timer strip / controls shown: ")
                .append(r.optInt("samples87")).append(" / ").append(r.optInt("strip87")).append(" / ")
                .append(r.optInt("timer87")).append(" / ").append(r.optBoolean("pad87")).append('\n');
        text.append(n==9 ? "Library · CrystalDrift89.exe and earlier saves verified\n" : n==8 ? "Original Resume88.exe hash verified · reopened without staging\n" : n==7 ? "Resume88.exe verified · existing game folder\n" : n==6 ? "Reopened installed alignment game · files verified\n" : n==5 ? "Alignment patch exit 89 · installed files verified\n" : n==4 ? "Patch exit 88 · original and patched files verified\n" : n==3 ? "Upgrade exit 87 · selected EXE and resource matched\n" : (n==1 ? "Setup exit 86 · " : "Reopened · ")+"installed EXE and stars matched\n")
            .append("Seconds / frames / shots / hits: ").append(r.optInt("seconds")).append(" / ")
            .append(r.optInt("frames")).append(" / ").append(r.optInt("shots")).append(" / ").append(hits)
            .append('\n');
        if (free) text.append("Exit requested / manual / released / final frame: ").append(r.optBoolean("exit91")).append(" / ")
                .append(r.optBoolean("manual91")).append(" / ").append(r.optBoolean("released")).append(" / ").append(r.optBoolean("complete")).append('\n');
        else text.append("Pause / neutral / new fire / movement: ").append(r.optBoolean("pause")).append(" / ")
            .append(r.optBoolean("neutral")).append(" / ").append(r.optBoolean("freshFire")).append(" / ")
            .append(r.optBoolean("freshMove")).append('\n');
        boolean normal=false;
        int observed=-1;
        if (Build.VERSION.SDK_INT>=Build.VERSION_CODES.R) {
            ActivityManager manager=portal.getSystemService(ActivityManager.class);
            for (ApplicationExitInfo e:manager.getHistoricalProcessExitReasons(portal.getPackageName(),r.getInt("pid"),20)) {
                if (!(portal.getPackageName()+":wine29_display").equals(e.getProcessName())
                        || e.getPid()!=r.getInt("pid") || e.getTimestamp()<r.getLong("timestamp")) continue;
                text.append("Android reason / exit: ").append(e.getReason()).append(" / ").append(e.getStatus()).append('\n');
                if (e.getReason()==ApplicationExitInfo.REASON_EXIT_SELF) observed=e.getStatus();
                normal=observed==253 || (free && observed==227 && hits==0);
                break;
            }
        }
        String log=streamLog(portal,n>=4 ? patchRoot87(n) : n==3 ? com.charoitegames.core.CharoiteWine29V28FocusedInfProbe.ROOT87 : com.charoitegames.core.CharoiteWine29V28FocusedInfProbe.ROOT86+n);
        boolean marker=java.util.Arrays.asList(log.split("\\r?\\n")).contains(V49_MARKER);
        text.append("JNI exit marker: ").append(marker).append('\n');
        boolean primary=n<4 || primary87(portal,n,text);
        if (n==9 && r.optBoolean("display89")) {
            File trace=new File(retryDrive87(portal,9),"present.bin");
            try {
                if (!trace.isFile() || !trace.equals(trace.getCanonicalFile()) || trace.length()!=36)
                    throw new IOException("Missing presentation trace");
                describePresent89(Files.readAllBytes(trace.toPath()),text);
            } catch (IOException failure) {
                text.append("Presentation trace unavailable\n");
            }
            if (observed>=162 && observed<=166) {
                String[] reason={"window quit requested","window destroyed","window hidden",
                        "primary DirectDraw transfer failed","primary surface restore failed"};
                throw new IOException("Exit "+observed+" · "+reason[observed-162]);
            }
        }
        if (n>=5 && observed>=115 && observed<=122) {
            String[] reason={"window lost at readback","client origin conversion failed","client rectangle unavailable",
                    "unexpected client dimensions","window moved after blit","window lost after primary creation",
                    "window lost while waiting for texture","window lost during gameplay"};
            throw new IOException("Exit "+observed+" · "+reason[observed-115]);
        }
        if (n==9) {
            if (observed==240) throw new IOException("No waveOut device on final check after 5 attempts (240)");
            if (observed>=201 && observed<=218)
                throw new IOException("waveOutOpen failed · MMRESULT "+(observed-200)+" · exit "+observed);
            if (observed==219) throw new IOException("waveOutOpen rejected 48 kHz stereo PCM (WAVERR_BADFORMAT)");
            if (observed==220) throw new IOException("waveOutOpen failed · other driver error or missing handle");
            if (observed==241) throw new IOException("Original V89 audio device enumeration or open failed (241)");
        }
        if (n==9 && observed>=125 && observed<=128) throw new IOException("Library save chain error "+observed);
        if (n>=7 && observed>=123 && observed<=126) {
            String[] problem={"upgrade save mismatch","resume save mismatch","resume file unavailable","return save already present or inaccessible"};
            throw new IOException("Exit "+observed+" · "+problem[observed-123]);
        }
        if (observed==231) throw new IOException("Timed out before the first gameplay pause");
        if (n>=6 && normal && !r.optBoolean("pad87")) throw new IOException("Control overlay unconfirmed");
        if (observed==152) throw new IOException("DirectDraw primary surface creation failed before audio and gameplay");
        if (!normal) throw new IOException(observed<0 ? "Normal display exit unavailable" : "Windows exit "+observed+" (expected 253)");
        if (!marker) throw new IOException("Missing JNI exit marker");
        if (!primary) throw new IOException("Missing primary surface evidence");
        if (free) {
            if (!verified91(r.optBoolean("exit91"),r.optBoolean("manual91"),r.optBoolean("released"),
                    r.optBoolean("complete"),r.optBoolean("cancelled"),r.optInt("frames"),
                    r.optInt("shots"),hits,observed))
                throw new IOException("Manual exit unconfirmed. Check the Library score.");
        } else {
            if (r.optBoolean("cancelled") || r.optInt("seconds")!=40 || r.optInt("frames")<3
                    || r.optInt("shots")<3 || hits<=r.optInt("pauseHits") || r.optInt("pauseHits")<=0
                    || (r.optInt("pauseRelease")&16)==0 || r.optLong("response",-1)<0)
                throw new IOException("Missing gameplay evidence");
            for (String key:new String[]{"pause","neutral","freshFire","freshMove","overlap","moved","released","complete"})
                if (!r.optBoolean(key)) throw new IOException("Missing "+key);
        }
        int total;
        if (n==9) {
            int[] state=com.charoitegames.core.CharoiteWine29V28FocusedInfProbe.libraryState89(portal);
            if (state[0]!=r.getInt("play")-(free && hits==0 ? 1 : 0) || state[1]!=prior+hits)
                throw new IOException("Library score did not match gameplay");
            total=state[1];
        } else total=n>=7 ? com.charoitegames.core.CharoiteWine29V28FocusedInfProbe.score88(portal,n==8,prior,hits)
                : n>=5 ? com.charoitegames.core.CharoiteWine29V28FocusedInfProbe.alignScore87(portal,prior,hits)
                : n==4 ? com.charoitegames.core.CharoiteWine29V28FocusedInfProbe.retryScore87(portal,prior,hits)
                : n==3 ? com.charoitegames.core.CharoiteWine29V28FocusedInfProbe.score87(portal,prior,hits)
                : com.charoitegames.core.CharoiteWine29V28FocusedInfProbe.score86(portal,n,prior,hits);
        text.append("Saved hits: ").append(prior).append(" + ").append(hits).append(" = ").append(total).append('\n');
        return total;
    }
    private static final String ENTRY89="meteorite-crystal-drift-v89";
    public static boolean pinned89(Context c) {
        return "com.charoitx".equals(c.getPackageName()) &&
                c.getSharedPreferences(ENTRY89,Context.MODE_PRIVATE).getBoolean("pinned",false);
    }
    public static boolean available89(Context c) {
        return "com.charoitx".equals(c.getPackageName()) && (pinned89(c) || checkpoint86(c,8).getBaseFile().isFile());
    }
    public static boolean remove89(Context c) {
        if (!pinned89(c)) return false;
        return c.getSharedPreferences(ENTRY89,Context.MODE_PRIVATE).edit().putBoolean("pinned",false).commit();
    }
    private static void failed89(Activity p,Exception failure) {
        if (!p.isFinishing() && !p.isDestroyed())
            new AlertDialog.Builder(p).setTitle("Crystal Drift").setMessage("Could not open the Library entry. "+
                    (failure instanceof IOException ? failure.getMessage() : failure.getClass().getSimpleName()))
                    .setPositiveButton("Close",null).show();
    }
    public static void add89(Activity p,Runnable refresh) {
        if (!available89(p) || pinned89(p)) return;
        new AlertDialog.Builder(p).setTitle("Add Crystal Drift to Library?")
                .setMessage("Verify the five earlier saves and add a repeatable game executable in the private Meteorite folder. Removing this shortcut keeps your files.")
                .setNegativeButton("Cancel",null).setPositiveButton("Add",(d,w)->{
                    try {
                        com.charoitegames.core.CharoiteWine29V28FocusedInfProbe.addLibrary89(p);
                        if (!p.getSharedPreferences(ENTRY89,Context.MODE_PRIVATE).edit().putBoolean("pinned",true).commit())
                            throw new IOException("Shortcut was not saved");
                        refresh.run();
                    } catch (Exception failure) { failed89(p,failure); }
                }).show();
    }
    private static long lastLaunch89;
    // Generated in the Portal VM. The isolated display process only forwards this value.
    private static final String portal90=java.util.UUID.randomUUID().toString();

    static boolean pair90(String firstSession,String nextSession,long firstBuild,long nextBuild,
            int portal,int nextPortal,int display,int nextDisplay,int play,int nextPlay,
            int start,int gained,int prior) {
        return !firstSession.isEmpty() && firstSession.equals(nextSession) && firstBuild==nextBuild
                && portal>0 && portal==nextPortal && display>0 && nextDisplay>0
                && display!=nextDisplay && display!=portal && nextDisplay!=portal
                && play>0 && (long)play+1==nextPlay && start>=0 && gained>0
                && (long)start+gained==prior;
    }

    public static void play89(Activity p) { launch90(p,null); }

    private static void launch90(Activity p,org.json.JSONObject verified) {
        if (!pinned89(p)) return;
        long now=android.os.SystemClock.elapsedRealtime();
        if (lastLaunch89!=0 && now-lastLaunch89<2500) return;
        lastLaunch89=now;
        try {
            int[] state=com.charoitegames.core.CharoiteWine29V28FocusedInfProbe.libraryState89(p);
            AtomicFile f=checkpoint86(p,9);
            org.json.JSONObject row=new org.json.JSONObject().put("phase","reserved")
                    .put("free91",true).put("session90",portal90).put("portal",android.os.Process.myPid()).put("build",build86(p))
                    .put("prior",state[1]).put("display89",true).put("audioRetry89",true).put("play",state[0]+1);
            if (verified!=null) {
                org.json.JSONObject current=row86(p,9);
                if (!portal90.equals(verified.getString("session90")) ||
                        verified.getLong("build")!=row.getLong("build") ||
                        verified.getInt("portal")!=row.getInt("portal") ||
                        verified.getInt("play")!=state[0] ||
                        verified.getInt("prior")+verified.getInt("hits")!=state[1] ||
                        current.getLong("timestamp")!=verified.getLong("timestamp") ||
                        current.optInt("pid")!=verified.getInt("pid"))
                    throw new IOException("Last play changed. Open the latest report.");
                // Keep only one validated predecessor, never a recursive report history.
                org.json.JSONObject first=new org.json.JSONObject();
                for (String key:new String[]{"session90","build","portal","pid","play","prior","hits","frames","seconds"})
                    first.put(key,verified.get(key));
                row.put("first90",first);
            }
            writeStreamRow(f,row);
            p.startActivity(new Intent(p,WineActivity.class).putExtra("installed86",9));
        } catch (Exception failure) { failed89(p,failure); }
    }
    public static void report89(Activity p) {
        if (!pinned89(p)) return;
        StringBuilder text=new StringBuilder();
        AlertDialog.Builder dialog=new AlertDialog.Builder(p).setTitle("Crystal Drift · Last play");
        try {
            if (!checkpoint86(p,9).getBaseFile().isFile()) throw new IOException("No Library play recorded yet");
            org.json.JSONObject row=row86(p,9);
            boolean modern=row.has("session90");
            text.append(row.optBoolean("free91") ? "V91" : modern ? "V90" : "V89").append(" · Crystal Drift · Library · x64 / FEX · CPU\n");
            text.append("Build ").append(row.getLong("build")).append(" · API ").append(Build.VERSION.SDK_INT)
                .append(" · Library play ").append(row.getInt("play")).append('\n');
            org.json.JSONObject first=row.optJSONObject("first90");
            if (first!=null) {
                text.append("Verified play ").append(first.getInt("play")).append(first.has("seconds") ? " · "+first.getInt("seconds")+" s" : "").append(" · frames ").append(first.getInt("frames"))
                    .append(" · hits ").append(first.getInt("prior")).append(" + ").append(first.getInt("hits"))
                    .append(" = ").append(first.getInt("prior")+first.getInt("hits")).append('\n')
                    .append("Display PID before / after: ").append(first.getInt("pid")).append(" / ").append(row.optInt("pid")).append('\n');
            }
            int total=verify86(p,9,row.getInt("prior"),text);
            if (row.optBoolean("free91") && row.getInt("hits")==0) {
                text.append("Exit verified · no new hits. Score unchanged. Start another game from the Library.");
            } else if (first!=null) {
                if (!pair90(first.getString("session90"),row.getString("session90"),first.getLong("build"),row.getLong("build"),
                        first.getInt("portal"),row.getInt("portal"),first.getInt("pid"),row.getInt("pid"),
                        first.getInt("play"),row.getInt("play"),first.getInt("prior"),first.getInt("hits"),row.getInt("prior")))
                    throw new IOException("Replay process or score continuity unverified");
                text.append("RESULT: PASS — Play Again verified in one Portal process with a fresh Wine display process. Saved hits ")
                    .append(first.getInt("prior")).append(" → ").append(row.getInt("prior")).append(" → ").append(total).append('.');
            } else {
                text.append(row.optBoolean("free91") ? "RESULT: PASS — manual Save & Exit, waveOut and saved score verified." :
                        "RESULT: PASS — Library launch, controls, pause recovery, waveOut and saved score verified.");
            }
            if (modern && row.optInt("hits")>0 && portal90.equals(row.optString("session90")) && row.getLong("build")==build86(p)) {
                if (first==null) text.append("\nSelect Play Again here to check a second launch without closing Portal.");
                dialog.setPositiveButton("Play Again",(d,w)->launch90(p,row));
            } else if (modern && row.optInt("hits")>0) text.append("\nOpen Play from the Library to start a new pair.");
        } catch (Exception failure) {
            text.append("RESULT: NOT VERIFIED — ").append(failure instanceof IOException ? failure.getMessage() : failure.getClass().getSimpleName());
        }
        String body=text.toString();
        dialog.setMessage(body).setNeutralButton("Copy report",(d,w)->copyReportText(p,"Crystal Drift",body))
                .setNegativeButton("Close",null).show();
    }

    public static void openResume88(Activity portal) {
        if (!"com.charoitx".equals(portal.getPackageName())) return;
        StringBuilder text=new StringBuilder("V88 · Crystal Drift resume · x64 / FEX · CPU\n");
        int next=0;
        try {
            long build=build86(portal);
            int prior=com.charoitegames.core.CharoiteWine29V28FocusedInfProbe.imported88(portal);
            text.append("Build ").append(build).append(" · API ").append(Build.VERSION.SDK_INT)
                .append("\nThree prior saves and installed files matched · ").append(prior).append(" hits\n");
            if (!checkpoint86(portal,7).getBaseFile().exists()) {
                text.append("Adds Resume88.exe beside the existing game. Earlier saves stay intact.\n");
                next=7;
            } else {
                org.json.JSONObject first=row86(portal,7);
                int saved=verify86(portal,7,prior,text);
                if (checkpoint86(portal,8).getBaseFile().exists()) {
                    org.json.JSONObject second=row86(portal,8);
                    if (second.getLong("build")!=first.getLong("build") || second.getInt("portal")==first.getInt("portal"))
                        throw new IOException("Expected another Portal process on the same build");
                    verify86(portal,8,saved,text);
                    text.append("RESULT: PASS — same V88 executable restored and advanced the score after Portal restart. Both waveOut runs completed. Confirm sound by ear.");
                } else if (first.getLong("build")!=build) text.append("Reopen on the original V88 build.");
                else if (first.getInt("portal")==android.os.Process.myPid())
                    text.append("Score verified. In App info, force stop only Meteorite Alpha. Keep storage. Reopen this build and tap V88 again.");
                else {
                    text.append("New Portal process · look for ").append(saved).append(" green hits.\n");
                    next=8;
                }
            }
            if (next!=0) {
                android.media.AudioManager audio=portal.getSystemService(android.media.AudioManager.class);
                boolean muted=audio!=null && (audio.isStreamMute(android.media.AudioManager.STREAM_MUSIC)
                        || audio.getStreamVolume(android.media.AudioManager.STREAM_MUSIC)==0);
                text.append(muted ? "\nMedia is muted. Raise it slightly before play." : "\nCheck media volume.")
                    .append(" Green = prior hits, cyan = total. Portrait · 40 seconds. Hold FIRE and steer. Lift both thumbs on orange, resume firing and moving, lift on green. Return to V88 for results.");
            }
        } catch (Exception error) {
            next=0;
            text.append("RESULT: NOT VERIFIED — ").append(error instanceof IOException ? error.getMessage() : error.getClass().getSimpleName());
        }
        final int slot=next;
        String body=text.toString();
        AlertDialog.Builder dialog=new AlertDialog.Builder(portal).setTitle("V88 · Crystal Drift resume")
                .setMessage(body).setNegativeButton("Close",null)
                .setNeutralButton("Copy report",(d,w)->copyReportText(portal,"V88",body));
        if (slot!=0) dialog.setPositiveButton(slot==7 ? "Resume & play" : "Reopen & play",(d,w)->reserve86(portal,slot));
        dialog.show();
    }

    public static void openUpgrade87(Activity portal) { showUpgrade87(portal,3); }
    public static void openRetry87(Activity portal) { showUpgrade87(portal,4); }
    public static void openControls87(Activity portal) { showUpgrade87(portal,6); }
    public static void openAlign87(Activity portal) { showUpgrade87(portal,5); }
    private static void showUpgrade87(Activity portal,int slot) {
        boolean retry=slot>=4;
        String title=slot==6 ? "V87 controls · Crystal Drift" : slot==5 ? "V87 alignment · Crystal Drift" : retry ? "V87 retry · Crystal Drift" : "V87 · Crystal Drift";
        if (!"com.charoitx".equals(portal.getPackageName())) return;
        StringBuilder text=new StringBuilder(title+" · x64 / FEX · CPU\n");
        boolean play=false;
        try {
            boolean recorded=checkpoint86(portal,slot).getBaseFile().exists();
            long build=recorded ? row86(portal,slot).getLong("build") : build86(portal);
            text.append("Build ").append(build).append(" · API ").append(Build.VERSION.SDK_INT).append('\n');
            int prior=com.charoitegames.core.CharoiteWine29V28FocusedInfProbe.prior87(portal);
            text.append("V86 game, stars and both saves matched · ").append(prior).append(" hits\n");
            if (recorded) {
                verify86(portal,slot,prior,text);
                text.append("RESULT: PASS — upgraded game carried forward both saves, added new hits and completed waveOut. Confirm sound by ear.");
            } else {
                if (retry) {
                    if (slot==6) com.charoitegames.core.CharoiteWine29V28FocusedInfProbe.controlsGame87(portal);
                    else if (slot==5) com.charoitegames.core.CharoiteWine29V28FocusedInfProbe.requireAlign87(portal);
                    else com.charoitegames.core.CharoiteWine29V28FocusedInfProbe.requireRetry87(portal);
                    org.json.JSONObject original=row86(portal,slot-1);
                    if (!"fixture".equals(original.optString("phase")) || original.optInt("frames",-1)!=0)
                        throw new IOException("Expected a V87 launch without gameplay");
                    text.append(slot==6 ? "Reopen the installed game with corrected arrow and FIRE controls. Both saves stay intact.\n" : "V87 installation verified. Retry will add a display patch and preserve both saves.\n");
                }
                android.media.AudioManager audio=portal.getSystemService(android.media.AudioManager.class);
                boolean muted=audio!=null && (audio.isStreamMute(android.media.AudioManager.STREAM_MUSIC)
                        || audio.getStreamVolume(android.media.AudioManager.STREAM_MUSIC)==0);
                text.append(muted ? "\nMedia is muted. Raise media volume slightly before play.\n"
                        : "\nCheck media volume before play. Listen for firing and music before and after the pause.\n");
                text.append("\nGreen = saved hits, cyan = running total.\n")
                    .append("Portrait · 40 seconds. Hold FIRE and steer. Lift both thumbs on orange, then fire and move at Resume. Lift on green. Return here for the report.");
                play=true;
            }
        } catch (Exception error) {
            text.append("RESULT: NOT VERIFIED — ").append(error instanceof IOException ? error.getMessage() : error.getClass().getSimpleName());
        }
        String body=text.toString();
        AlertDialog.Builder dialog=new AlertDialog.Builder(portal).setTitle(title)
                .setMessage(body).setNegativeButton("Close",null)
                .setNeutralButton("Copy report",(d,w)->copyReportText(portal,"V87",body));
        if (play) dialog.setPositiveButton(slot==6 ? "Reopen & play" : retry ? "Patch & play" : "Upgrade & play",(d,w)->reserve86(portal,slot));
        dialog.show();
    }

    public static void openInstalled86(Activity portal) {
        if (!"com.charoitx".equals(portal.getPackageName())) return;
        StringBuilder text=new StringBuilder("V86 · Installed Crystal Drift · x64 / FEX · CPU\n");
        int next=0;
        try {
            long build=build86(portal);
            if (!checkpoint86(portal,1).getBaseFile().exists()) {
                text.append("Install once on a new private game drive. Two 40-second sessions share this game and its score. After play, return to this button for results.\n");
                next=1;
            } else {
                org.json.JSONObject first=row86(portal,1);
                text.append("Build ").append(first.getLong("build")).append(" · API ").append(Build.VERSION.SDK_INT).append('\n');
                int prior=verify86(portal,1,0,text);
                if (checkpoint86(portal,2).getBaseFile().exists()) {
                    org.json.JSONObject second=row86(portal,2);
                    if (second.getLong("build")!=first.getLong("build") || first.getInt("portal")==second.getInt("portal"))
                        throw new IOException("Expected a fresh Portal process on the same build");
                    verify86(portal,2,prior,text);
                    text.append("RESULT: PASS — installed game restored and increased your score after Portal restart. waveOut completed. Confirm sound by ear.");
                } else if (build!=first.getLong("build")) text.append("Reopening requires the original build.");
                else if (first.getInt("portal")==android.os.Process.myPid())
                    text.append("Score verified. Force stop only Meteorite Alpha in App info, reopen it and tap V86 again. Keep app data.");
                else {
                    text.append("Fresh Portal process. Look for ").append(prior).append(" saved hit marks near the top.\n");
                    next=2;
                }
            }
        } catch (Exception error) {
            text.append("RESULT: NOT VERIFIED — ").append(error instanceof IOException ? error.getMessage() : error.getClass().getSimpleName());
        }
        final int play=next;
        if (play>0) text.append("\nPortrait · low volume. Hold FIRE and steer below targets. Lift both thumbs on orange. At Resume, fire and move again. Lift both on green. Check sound before and after pause.");
        String body=text.toString();
        AlertDialog.Builder dialog=new AlertDialog.Builder(portal).setTitle("V86 · Crystal Drift")
                .setMessage(body).setNegativeButton("Close",null)
                .setNeutralButton("Copy report",(d,w)->copyReportText(portal,"V86",body));
        if (play>0) dialog.setPositiveButton(play==1 ? "Install & play" : "Reopen & play",(d,w)->reserve86(portal,play));
        dialog.show();
    }

    private static final String V69_SCRATCH="charoite-next-wine29-directdraw-v69";
    private static AtomicFile v69Checkpoint(Context context) {
        if (context instanceof WineActivity && ((WineActivity)context).session86!=0)
            return checkpoint86(context,((WineActivity)context).session86);
        return new AtomicFile(new File(context.getFilesDir(),"wine29-directdraw-v69-report.json"));
    }
    private static org.json.JSONObject readV69(Context context) throws Exception {
        AtomicFile file=v69Checkpoint(context);
        if (!file.getBaseFile().isFile() || file.getBaseFile().length()>32768)
            throw new IOException("Missing or oversized v69 report");
        return new org.json.JSONObject(new String(file.readFully(),StandardCharsets.UTF_8));
    }
    public static void showDirectDrawV69(Activity portal) {
        showDriftReport(portal,true,true,false,true);
    }
    private static String streamFailure(int status) {
        String[] stages={"open device","prepare header","initial pause","buffer reuse timeout",
                "write buffer","pause","restart","incomplete stream","drain timeout","incomplete close",
                "unprepare","close"};
        return status>=241 && status<=252 ? stages[status-241] : enduranceCheckpoint(status);
    }

    private static void writeV69(Context context, org.json.JSONObject row) throws IOException {
        writeStreamRow(v69Checkpoint(context),row);
    }
    private static void writeStreamRow(AtomicFile file,org.json.JSONObject row) throws IOException {
        FileOutputStream output = file.startWrite();
        try {
            output.write(row.toString().getBytes(StandardCharsets.UTF_8));
            file.finishWrite(output);
        } catch (IOException failure) {
            file.failWrite(output);
            throw failure;
        }
    }

    private static void recordV69(Context context, String phase, String detail) throws Exception {
        org.json.JSONObject row = new org.json.JSONObject();
        if (context instanceof WineActivity && ((WineActivity)context).session86!=0) {
            org.json.JSONObject previous=readV69(context);
            if (previous.getLong("build")!=build86(context)) throw new IOException("Build changed");
            row.put("portal",previous.getInt("portal"));
            if (((WineActivity)context).session86==9)
                row.put("free91",previous.optBoolean("free91")).put("session90",previous.opt("session90")).put("first90",previous.opt("first90"))
                    .put("display89",previous.optBoolean("display89")).put("audioRetry89",previous.optBoolean("audioRetry89")).put("prior",previous.getInt("prior")).put("play",previous.getInt("play"));
        }
        row.put("phase", phase);
        row.put("pid", android.os.Process.myPid());
        row.put("timestamp", System.currentTimeMillis());
        row.put("build", context.getPackageManager().getPackageInfo(context.getPackageName(), 0).getLongVersionCode());
        row.put("frames", 0);
        row.put("hwnd", 0);
        String safe = detail.replaceAll("/[^\\s'\"]+", "[path]");
        row.put("detail", safe.substring(0, Math.min(safe.length(), 10000)));
        writeV69(context, row);
    }

    public static boolean v69Consumed(Activity portal) {
        return v69Checkpoint(portal).getBaseFile().exists()
                || new File(portal.getNoBackupFilesDir(), V69_SCRATCH).exists();
    }

    public static void openStreamTest(Activity portal) {
        if (!"com.charoitx".equals(portal.getPackageName())) return;
        if (v69Consumed(portal)) { showDirectDrawV69(portal); return; }
        new AlertDialog.Builder(portal).setTitle("Run Crystal Drift v69 once?")
                .setMessage("Windows waveOut • Set media volume low. Stay in portrait for 40 seconds of play. Listen for melody, firing sweeps and hit chimes. Check for silence on orange and sound again after Resume. Hold FIRE and steer to hit orange targets. At the orange pause lift both thumbs. When Resume appears, hold FIRE again, move and hit another target. Lift both thumbs on green. Keep this screen open. After exit, open Saved test reports. Uses a new private prefix. No games or saves are used.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Run once", (dialog, which) -> {
                    if (v69Consumed(portal)) { showDirectDrawV69(portal); return; }
                    try {
                        recordV69(portal, "reserved", "Owner consent received; reserved one shot.");
                        portal.startActivity(new Intent(portal, WineActivity.class).putExtra("directDrawV69", true));
                    } catch (Exception failure) {
                        new AlertDialog.Builder(portal).setTitle("Could not start v69")
                                .setMessage("One-shot reservation preserved. " + failure.getClass().getSimpleName())
                                .setPositiveButton("Close", null).show();
                    }
                }).show();
    }

    private static String directDrawV69Log(Activity portal) throws IOException {
        File base = portal.getNoBackupFilesDir().getCanonicalFile();
        return streamLog(portal,V69_SCRATCH);
    }
    private static String streamLog(Activity portal,String root) throws IOException {
        File base=portal.getNoBackupFilesDir().getCanonicalFile();
        File log = new File(base, root + "/directdraw-v69-native.log");
        if (!log.isFile() || !log.getCanonicalFile().equals(log.getAbsoluteFile())) return "";
        try (java.io.RandomAccessFile input = new java.io.RandomAccessFile(log, "r")) {
            long size = input.length();
            byte[] tail = new byte[(int)Math.min(size, 16384L)];
            input.seek(size - tail.length);
            input.readFully(tail);
            String value = new String(tail, StandardCharsets.UTF_8);
            if (size > tail.length && value.indexOf('\n') >= 0)
                value = value.substring(value.indexOf('\n') + 1);
            return value.replaceAll("[\\p{Cntrl}&&[^\\n\\t]]+", " ")
                    .replaceAll("/[^\\s'\"]+", "[path]");
        }
    }

    private static void writeV67(Context context, org.json.JSONObject row) throws IOException {
        AtomicFile file = v67Checkpoint(context);
        FileOutputStream output = file.startWrite();
        try {
            output.write(row.toString().getBytes(StandardCharsets.UTF_8));
            file.finishWrite(output);
        } catch (IOException failure) {
            file.failWrite(output);
            throw failure;
        }
    }

    private static void recordV67(Context context, String phase, String detail) throws Exception {
        org.json.JSONObject row = new org.json.JSONObject();
        row.put("phase", phase);
        row.put("pid", android.os.Process.myPid());
        row.put("timestamp", System.currentTimeMillis());
        row.put("build", context.getPackageManager().getPackageInfo(context.getPackageName(), 0).getLongVersionCode());
        row.put("frames", 0);
        row.put("hwnd", 0);
        String safe = detail.replaceAll("/[^\\s'\"]+", "[path]");
        row.put("detail", safe.substring(0, Math.min(safe.length(), 10000)));
        writeV67(context, row);
    }

    public static boolean v67Consumed(Activity portal) {
        return v67Checkpoint(portal).getBaseFile().exists()
                || new File(portal.getNoBackupFilesDir(), V67_SCRATCH).exists();
    }

    public static void openAudioTest(Activity portal) {
        if (!"com.charoitx".equals(portal.getPackageName())) return;
        if (v67Consumed(portal)) { showDirectDrawV67(portal); return; }
        new AlertDialog.Builder(portal).setTitle("Run v67 audio recheck once?")
                .setMessage("Crystal Drift Audio • Set media volume low. Stay in portrait for 40 seconds of play. Listen for melody, firing sweeps and hit chimes. Check for silence on orange and sound again after Resume. Hold FIRE and steer to hit orange targets. At the orange pause lift both thumbs. When Resume appears, hold FIRE again, move and hit another target. Lift both thumbs on green. Keep this screen open. After exit, open Saved test reports. Uses a new private prefix. No games or saves are used.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Run once", (dialog, which) -> {
                    if (v67Consumed(portal)) { showDirectDrawV67(portal); return; }
                    try {
                        recordV67(portal, "reserved", "Owner consent received; reserved one shot.");
                        portal.startActivity(new Intent(portal, WineActivity.class).putExtra("directDrawV67", true));
                    } catch (Exception failure) {
                        new AlertDialog.Builder(portal).setTitle("Could not start v67")
                                .setMessage("One-shot reservation preserved. " + failure.getClass().getSimpleName())
                                .setPositiveButton("Close", null).show();
                    }
                }).show();
    }

    private static void writeV66(Context context, org.json.JSONObject row) throws IOException {
        AtomicFile file = v66Checkpoint(context);
        FileOutputStream output = file.startWrite();
        try {
            output.write(row.toString().getBytes(StandardCharsets.UTF_8));
            file.finishWrite(output);
        } catch (IOException failure) {
            file.failWrite(output);
            throw failure;
        }
    }

    private static void recordV66(Context context, String phase, String detail) throws Exception {
        org.json.JSONObject row = new org.json.JSONObject();
        row.put("phase", phase);
        row.put("pid", android.os.Process.myPid());
        row.put("timestamp", System.currentTimeMillis());
        row.put("build", context.getPackageManager().getPackageInfo(context.getPackageName(), 0).getLongVersionCode());
        row.put("frames", 0);
        row.put("hwnd", 0);
        String safe = detail.replaceAll("/[^\\s'\"]+", "[path]");
        row.put("detail", safe.substring(0, Math.min(safe.length(), 10000)));
        writeV66(context, row);
    }

    public static boolean v66Consumed(Activity portal) {
        return v66Checkpoint(portal).getBaseFile().exists()
                || new File(portal.getNoBackupFilesDir(), V66_SCRATCH).exists();
    }

    public static void openEnduranceTest(Activity portal) {
        if (!"com.charoitx".equals(portal.getPackageName())) return;
        if (v66Consumed(portal)) { showDirectDrawV66(portal); return; }
        new AlertDialog.Builder(portal).setTitle("Run DirectDraw v66 once?")
                .setMessage("Crystal Drift Endurance • Stay in portrait for 90 seconds of play. Hold FIRE and steer to hit orange targets. At the orange pause lift both thumbs. When Resume appears, hold FIRE again, move and hit another target. Lift both thumbs on green. Keep this screen open. After exit, open Saved test reports. Uses a new private prefix. No games or saves are used.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Run once", (dialog, which) -> {
                    if (v66Consumed(portal)) { showDirectDrawV66(portal); return; }
                    try {
                        recordV66(portal, "reserved", "Owner consent received; reserved one shot.");
                        portal.startActivity(new Intent(portal, WineActivity.class).putExtra("directDrawV66", true));
                    } catch (Exception failure) {
                        new AlertDialog.Builder(portal).setTitle("Could not start v66")
                                .setMessage("One-shot reservation preserved. " + failure.getClass().getSimpleName())
                                .setPositiveButton("Close", null).show();
                    }
                }).show();
    }

    private static void writeV65(Context context, org.json.JSONObject row) throws IOException {
        AtomicFile file = v65Checkpoint(context);
        FileOutputStream output = file.startWrite();
        try {
            output.write(row.toString().getBytes(StandardCharsets.UTF_8));
            file.finishWrite(output);
        } catch (IOException failure) {
            file.failWrite(output);
            throw failure;
        }
    }

    private static void recordV65(Context context, String phase, String detail) throws Exception {
        org.json.JSONObject row = new org.json.JSONObject();
        row.put("phase", phase);
        row.put("pid", android.os.Process.myPid());
        row.put("timestamp", System.currentTimeMillis());
        row.put("build", context.getPackageManager().getPackageInfo(context.getPackageName(), 0).getLongVersionCode());
        row.put("frames", 0);
        row.put("hwnd", 0);
        String safe = detail.replaceAll("/[^\\s'\"]+", "[path]");
        row.put("detail", safe.substring(0, Math.min(safe.length(), 10000)));
        writeV65(context, row);
    }

    public static boolean v65Consumed(Activity portal) {
        return v65Checkpoint(portal).getBaseFile().exists()
                || new File(portal.getNoBackupFilesDir(), V65_SCRATCH).exists();
    }

    public static void openDriftTest(Activity portal) {
        if (!"com.charoitx".equals(portal.getPackageName())) return;
        if (v65Consumed(portal)) { showDirectDrawV65(portal); return; }
        new AlertDialog.Builder(portal).setTitle("Run DirectDraw v65 once?")
                .setMessage("Crystal Drift • Use portrait. Hold FIRE and slide your other thumb across the arrow pad. Line up under the orange targets. Hit one and move while firing until the prompt turns green, then lift both thumbs. Finish within 50 seconds. After exit, open Saved test reports. Uses a new private prefix. No games or saves are used.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Run once", (dialog, which) -> {
                    if (v65Consumed(portal)) { showDirectDrawV65(portal); return; }
                    try {
                        recordV65(portal, "reserved", "Owner consent received; reserved one shot.");
                        portal.startActivity(new Intent(portal, WineActivity.class).putExtra("directDrawV65", true));
                    } catch (Exception failure) {
                        new AlertDialog.Builder(portal).setTitle("Could not start v65")
                                .setMessage("One-shot reservation preserved. " + failure.getClass().getSimpleName())
                                .setPositiveButton("Close", null).show();
                    }
                }).show();
    }

    private static void writeV64(Context context, org.json.JSONObject row) throws IOException {
        AtomicFile file = v64Checkpoint(context);
        FileOutputStream output = file.startWrite();
        try {
            output.write(row.toString().getBytes(StandardCharsets.UTF_8));
            file.finishWrite(output);
        } catch (IOException failure) {
            file.failWrite(output);
            throw failure;
        }
    }

    private static void recordV64(Context context, String phase, String detail) throws Exception {
        org.json.JSONObject row = new org.json.JSONObject();
        row.put("phase", phase);
        row.put("pid", android.os.Process.myPid());
        row.put("timestamp", System.currentTimeMillis());
        row.put("build", context.getPackageManager().getPackageInfo(context.getPackageName(), 0).getLongVersionCode());
        row.put("frames", 0);
        row.put("hwnd", 0);
        String safe = detail.replaceAll("/[^\\s'\"]+", "[path]");
        row.put("detail", safe.substring(0, Math.min(safe.length(), 10000)));
        writeV64(context, row);
    }

    public static boolean v64Consumed(Activity portal) {
        return v64Checkpoint(portal).getBaseFile().exists()
                || new File(portal.getNoBackupFilesDir(), V64_SCRATCH).exists();
    }

    public static void openSwitchTest(Activity portal) {
        if (!"com.charoitx".equals(portal.getPackageName())) return;
        if (v64Consumed(portal)) { showDirectDrawV64(portal); return; }
        new AlertDialog.Builder(portal).setTitle("Run DirectDraw v64 once?")
                .setMessage("Hold ACTION throughout. Follow each prompt with a second finger. Hold RIGHT, lift RIGHT, hold LEFT, lift LEFT, then lift ACTION. Wait for each prompt. Finish within 50 seconds. After exit, open Saved test reports. Uses a new private prefix. No games or saves are used.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Run once", (dialog, which) -> {
                    if (v64Consumed(portal)) { showDirectDrawV64(portal); return; }
                    try {
                        recordV64(portal, "reserved", "Owner consent received; reserved one shot.");
                        portal.startActivity(new Intent(portal, WineActivity.class).putExtra("directDrawV64", true));
                    } catch (Exception failure) {
                        new AlertDialog.Builder(portal).setTitle("Could not start v64")
                                .setMessage("One-shot reservation preserved. " + failure.getClass().getSimpleName())
                                .setPositiveButton("Close", null).show();
                    }
                }).show();
    }

    private static void writeV63(Context context, org.json.JSONObject row) throws IOException {
        AtomicFile file = v63Checkpoint(context);
        FileOutputStream output = file.startWrite();
        try {
            output.write(row.toString().getBytes(StandardCharsets.UTF_8));
            file.finishWrite(output);
        } catch (IOException failure) {
            file.failWrite(output);
            throw failure;
        }
    }

    private static void recordV63(Context context, String phase, String detail) throws Exception {
        org.json.JSONObject row = new org.json.JSONObject();
        row.put("phase", phase);
        row.put("pid", android.os.Process.myPid());
        row.put("timestamp", System.currentTimeMillis());
        row.put("build", context.getPackageManager().getPackageInfo(context.getPackageName(), 0).getLongVersionCode());
        row.put("frames", 0);
        row.put("hwnd", 0);
        String safe = detail.replaceAll("/[^\\s'\"]+", "[path]");
        row.put("detail", safe.substring(0, Math.min(safe.length(), 10000)));
        writeV63(context, row);
    }

    public static boolean v63Consumed(Activity portal) {
        return v63Checkpoint(portal).getBaseFile().exists()
                || new File(portal.getNoBackupFilesDir(), V63_SCRATCH).exists();
    }

    public static void openKeysTest(Activity portal) {
        if (!"com.charoitx".equals(portal.getPackageName())) return;
        if (v63Consumed(portal)) { showDirectDrawV63(portal); return; }
        new AlertDialog.Builder(portal).setTitle("Run DirectDraw v63 once?")
                .setMessage("Hold RIGHT. When prompted, keep holding RIGHT and press ACTION with another finger. Wait for the prompt to lift ACTION, then wait for the prompt to lift RIGHT. Finish within 40 seconds. After exit, open Saved test reports. Uses a new private prefix. No games or saves are used.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Run once", (dialog, which) -> {
                    if (v63Consumed(portal)) { showDirectDrawV63(portal); return; }
                    try {
                        recordV63(portal, "reserved", "Owner consent received; reserved one shot.");
                        portal.startActivity(new Intent(portal, WineActivity.class).putExtra("directDrawV63", true));
                    } catch (Exception failure) {
                        new AlertDialog.Builder(portal).setTitle("Could not start v63")
                                .setMessage("One-shot reservation preserved. " + failure.getClass().getSimpleName())
                                .setPositiveButton("Close", null).show();
                    }
                }).show();
    }

    private static void writeV62(Context context, org.json.JSONObject row) throws IOException {
        AtomicFile file = v62Checkpoint(context);
        FileOutputStream output = file.startWrite();
        try {
            output.write(row.toString().getBytes(StandardCharsets.UTF_8));
            file.finishWrite(output);
        } catch (IOException failure) {
            file.failWrite(output);
            throw failure;
        }
    }

    private static void recordV62(Context context, String phase, String detail) throws Exception {
        org.json.JSONObject row = new org.json.JSONObject();
        row.put("phase", phase);
        row.put("pid", android.os.Process.myPid());
        row.put("timestamp", System.currentTimeMillis());
        row.put("build", context.getPackageManager().getPackageInfo(context.getPackageName(), 0).getLongVersionCode());
        row.put("frames", 0);
        row.put("hwnd", 0);
        String safe = detail.replaceAll("/[^\\s'\"]+", "[path]");
        row.put("detail", safe.substring(0, Math.min(safe.length(), 10000)));
        writeV62(context, row);
    }

    public static boolean v62Consumed(Activity portal) {
        return v62Checkpoint(portal).getBaseFile().exists()
                || new File(portal.getNoBackupFilesDir(), V62_SCRATCH).exists();
    }

    public static void openDragTest(Activity portal) {
        if (!"com.charoitx".equals(portal.getPackageName())) return;
        if (v62Consumed(portal)) { showDirectDrawV62(portal); return; }
        new AlertDialog.Builder(portal).setTitle("Run DirectDraw v62 once?")
                .setMessage("Hold the left diamond until prompted. Slide horizontally through 1 and 2 on the line. Pause until each number disappears. If you drift off, slide back without lifting. Keep holding until the banner turns GREEN, then lift straight off without sliding. Finish within 35 seconds. After exit, open Saved test reports. Uses a new private prefix. No games or saves are used.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Run once", (dialog, which) -> {
                    if (v62Consumed(portal)) { showDirectDrawV62(portal); return; }
                    try {
                        recordV62(portal, "reserved", "Owner consent received; reserved one shot.");
                        portal.startActivity(new Intent(portal, WineActivity.class).putExtra("directDrawV62", true));
                    } catch (Exception failure) {
                        new AlertDialog.Builder(portal).setTitle("Could not start v62")
                                .setMessage("One-shot reservation preserved. " + failure.getClass().getSimpleName())
                                .setPositiveButton("Close", null).show();
                    }
                }).show();
    }

    private static String directDrawV59Log(Activity portal) throws IOException {
        File base = portal.getNoBackupFilesDir().getCanonicalFile();
        File log = new File(base, V59_SCRATCH + "/directdraw-v59-native.log");
        if (!log.isFile() || !log.getCanonicalFile().equals(log.getAbsoluteFile())) return "";
        try (java.io.RandomAccessFile input = new java.io.RandomAccessFile(log, "r")) {
            long size = input.length();
            byte[] tail = new byte[(int)Math.min(size, 16384L)];
            input.seek(size - tail.length);
            input.readFully(tail);
            String value = new String(tail, StandardCharsets.UTF_8);
            if (size > tail.length && value.indexOf('\n') >= 0)
                value = value.substring(value.indexOf('\n') + 1);
            return value.replaceAll("[\\p{Cntrl}&&[^\\n\\t]]+", " ")
                    .replaceAll("/[^\\s'\"]+", "[path]");
        }
    }

    private static String directDrawV67Log(Activity portal, boolean original) throws IOException {
        File base = portal.getNoBackupFilesDir().getCanonicalFile();
        File log = new File(base, (original ? V67_ORIGINAL : V67_SCRATCH) + "/directdraw-v67-native.log");
        if (!log.isFile() || !log.getCanonicalFile().equals(log.getAbsoluteFile())) return "";
        try (java.io.RandomAccessFile input = new java.io.RandomAccessFile(log, "r")) {
            long size = input.length();
            byte[] tail = new byte[(int)Math.min(size, 16384L)];
            input.seek(size - tail.length);
            input.readFully(tail);
            String value = new String(tail, StandardCharsets.UTF_8);
            if (size > tail.length && value.indexOf('\n') >= 0)
                value = value.substring(value.indexOf('\n') + 1);
            return value.replaceAll("[\\p{Cntrl}&&[^\\n\\t]]+", " ")
                    .replaceAll("/[^\\s'\"]+", "[path]");
        }
    }

    private static String directDrawV66Log(Activity portal) throws IOException {
        File base = portal.getNoBackupFilesDir().getCanonicalFile();
        File log = new File(base, V66_SCRATCH + "/directdraw-v66-native.log");
        if (!log.isFile() || !log.getCanonicalFile().equals(log.getAbsoluteFile())) return "";
        try (java.io.RandomAccessFile input = new java.io.RandomAccessFile(log, "r")) {
            long size = input.length();
            byte[] tail = new byte[(int)Math.min(size, 16384L)];
            input.seek(size - tail.length);
            input.readFully(tail);
            String value = new String(tail, StandardCharsets.UTF_8);
            if (size > tail.length && value.indexOf('\n') >= 0)
                value = value.substring(value.indexOf('\n') + 1);
            return value.replaceAll("[\\p{Cntrl}&&[^\\n\\t]]+", " ")
                    .replaceAll("/[^\\s'\"]+", "[path]");
        }
    }

    private static String directDrawV65Log(Activity portal) throws IOException {
        File base = portal.getNoBackupFilesDir().getCanonicalFile();
        File log = new File(base, V65_SCRATCH + "/directdraw-v65-native.log");
        if (!log.isFile() || !log.getCanonicalFile().equals(log.getAbsoluteFile())) return "";
        try (java.io.RandomAccessFile input = new java.io.RandomAccessFile(log, "r")) {
            long size = input.length();
            byte[] tail = new byte[(int)Math.min(size, 16384L)];
            input.seek(size - tail.length);
            input.readFully(tail);
            String value = new String(tail, StandardCharsets.UTF_8);
            if (size > tail.length && value.indexOf('\n') >= 0)
                value = value.substring(value.indexOf('\n') + 1);
            return value.replaceAll("[\\p{Cntrl}&&[^\\n\\t]]+", " ")
                    .replaceAll("/[^\\s'\"]+", "[path]");
        }
    }

    private static String directDrawV64Log(Activity portal) throws IOException {
        File base = portal.getNoBackupFilesDir().getCanonicalFile();
        File log = new File(base, V64_SCRATCH + "/directdraw-v64-native.log");
        if (!log.isFile() || !log.getCanonicalFile().equals(log.getAbsoluteFile())) return "";
        try (java.io.RandomAccessFile input = new java.io.RandomAccessFile(log, "r")) {
            long size = input.length();
            byte[] tail = new byte[(int)Math.min(size, 16384L)];
            input.seek(size - tail.length);
            input.readFully(tail);
            String value = new String(tail, StandardCharsets.UTF_8);
            if (size > tail.length && value.indexOf('\n') >= 0)
                value = value.substring(value.indexOf('\n') + 1);
            return value.replaceAll("[\\p{Cntrl}&&[^\\n\\t]]+", " ")
                    .replaceAll("/[^\\s'\"]+", "[path]");
        }
    }

    private static String directDrawV63Log(Activity portal) throws IOException {
        File base = portal.getNoBackupFilesDir().getCanonicalFile();
        File log = new File(base, V63_SCRATCH + "/directdraw-v63-native.log");
        if (!log.isFile() || !log.getCanonicalFile().equals(log.getAbsoluteFile())) return "";
        try (java.io.RandomAccessFile input = new java.io.RandomAccessFile(log, "r")) {
            long size = input.length();
            byte[] tail = new byte[(int)Math.min(size, 16384L)];
            input.seek(size - tail.length);
            input.readFully(tail);
            String value = new String(tail, StandardCharsets.UTF_8);
            if (size > tail.length && value.indexOf('\n') >= 0)
                value = value.substring(value.indexOf('\n') + 1);
            return value.replaceAll("[\\p{Cntrl}&&[^\\n\\t]]+", " ")
                    .replaceAll("/[^\\s'\"]+", "[path]");
        }
    }

    private static String directDrawV62Log(Activity portal) throws IOException {
        File base = portal.getNoBackupFilesDir().getCanonicalFile();
        File log = new File(base, V62_SCRATCH + "/directdraw-v62-native.log");
        if (!log.isFile() || !log.getCanonicalFile().equals(log.getAbsoluteFile())) return "";
        try (java.io.RandomAccessFile input = new java.io.RandomAccessFile(log, "r")) {
            long size = input.length();
            byte[] tail = new byte[(int)Math.min(size, 16384L)];
            input.seek(size - tail.length);
            input.readFully(tail);
            String value = new String(tail, StandardCharsets.UTF_8);
            if (size > tail.length && value.indexOf('\n') >= 0)
                value = value.substring(value.indexOf('\n') + 1);
            return value.replaceAll("[\\p{Cntrl}&&[^\\n\\t]]+", " ")
                    .replaceAll("/[^\\s'\"]+", "[path]");
        }
    }

    private static String directDrawV61Log(Activity portal) throws IOException {
        File base = portal.getNoBackupFilesDir().getCanonicalFile();
        File log = new File(base, V61_SCRATCH + "/directdraw-v61-native.log");
        if (!log.isFile() || !log.getCanonicalFile().equals(log.getAbsoluteFile())) return "";
        try (java.io.RandomAccessFile input = new java.io.RandomAccessFile(log, "r")) {
            long size = input.length();
            byte[] tail = new byte[(int)Math.min(size, 16384L)];
            input.seek(size - tail.length);
            input.readFully(tail);
            String value = new String(tail, StandardCharsets.UTF_8);
            if (size > tail.length && value.indexOf('\n') >= 0)
                value = value.substring(value.indexOf('\n') + 1);
            return value.replaceAll("[\\p{Cntrl}&&[^\\n\\t]]+", " ")
                    .replaceAll("/[^\\s'\"]+", "[path]");
        }
    }

    private static String directDrawV60Log(Activity portal) throws IOException {
        File base = portal.getNoBackupFilesDir().getCanonicalFile();
        File log = new File(base, V60_SCRATCH + "/directdraw-v60-native.log");
        if (!log.isFile() || !log.getCanonicalFile().equals(log.getAbsoluteFile())) return "";
        try (java.io.RandomAccessFile input = new java.io.RandomAccessFile(log, "r")) {
            long size = input.length();
            byte[] tail = new byte[(int)Math.min(size, 16384L)];
            input.seek(size - tail.length);
            input.readFully(tail);
            String value = new String(tail, StandardCharsets.UTF_8);
            if (size > tail.length && value.indexOf('\n') >= 0)
                value = value.substring(value.indexOf('\n') + 1);
            return value.replaceAll("[\\p{Cntrl}&&[^\\n\\t]]+", " ")
                    .replaceAll("/[^\\s'\"]+", "[path]");
        }
    }

    private static String dragCheckpoint(int code) {
        switch (code) {
            case 171: return "No Windows button down";
            case 181: return "Window focus failed";
            case 182: case 183: return "Cursor bounds failed";
            case 184: case 185: return "Capture unavailable or lost";
            case 187: return "Press outside diamond";
            case 191: return "Cancelled or lost focus";
            case 192: return "Windows processed press and release less than 300 ms apart";
            case 193: return "Released outside goal";
            case 194: return "Timed out while held";
            case 195: return "Missed held frame";
            case 196: return "Missed first movement band";
            case 197: return "Missed second movement band";
            case 113: case 114: case 115: return "DC readback or window geometry failed";
            default: return "DirectDraw setup or rendering failed";
        }
    }

    public static void showDirectDrawV59(Activity portal) { showDragReport(portal, 59); }
    public static void showDirectDrawV62(Activity portal) { showDragReport(portal, 62); }
    public static void showDirectDrawV61(Activity portal) { showDragReport(portal, 61); }
    public static void showDirectDrawV60(Activity portal) { showDragReport(portal, 60); }

    private static String keysCheckpoint(int status) {
        switch (status) {
            case 201: return "Waiting for D down";
            case 202: return "Waiting for Z down with D held";
            case 203: return "Waiting for Z up";
            case 204: return "Waiting for D up";
            case 205: return "Focus or input cancelled";
            case 206: return "Unexpected virtual key";
            case 207: return "Unexpected key order";
            case 208: return "GetKeyState mismatch";
            case 181: return "Focus unavailable";
            case 113: case 114: case 115: return "DC readback or geometry failed";
            default: return "Setup or rendering failed";
        }
    }

    private static String switchCheckpoint(int status) {
        switch (status) {
            case 211: return "Waiting for ACTION down";
            case 212: return "Waiting for RIGHT down";
            case 213: return "Waiting for RIGHT up";
            case 214: return "Waiting for LEFT down";
            case 215: return "Waiting for LEFT up";
            case 216: return "Waiting for ACTION up";
            case 217: return "Focus lost or cancelled";
            case 218: return "Unexpected key or order";
            case 219: return "A/D/Z key state mismatch";
            case 221: return "Key activity or stuck key after release";
            default: return keysCheckpoint(status);
        }
    }

    private static String driftCheckpoint(int status) {
        switch (status) {
            case 222: return "No target hit";
            case 223: return "Need more movement while firing";
            case 224: return "Still waiting for key release";
            case 225: return "Window lost focus";
            case 226: return "Unexpected key during final readback";
            default: return keysCheckpoint(status);
        }
    }

    private static String enduranceCheckpoint(int status) {
        switch (status) {
            case 241: return "Cannot create private PCM stream";
            case 242: return "PCM stream write failed";
            case 243: return "PCM stream size limit";
            case 231: return "Waiting for movement and a hit while firing";
            case 232: return "Keys did not clear during pause";
            case 233: return "No new hit after pause";
            case 234: return "Incomplete duration or movement after pause";
            case 235: return "Waiting for final release";
            case 236: return "Focus lost";
            case 237: return "Extra key activity at finish";
            default: return driftCheckpoint(status);
        }
    }

    public static void showDirectDrawV67(Activity portal) { showDriftReport(portal,true,true); }

    public static void showDirectDrawV66(Activity portal) { showDriftReport(portal,true,false); }

    public static void showDirectDrawV65(Activity portal) { showDriftReport(portal,false,false); }

    private static void showDriftReport(Activity portal,boolean endurance,boolean audio) {
        showDriftReport(portal,endurance,audio,false);
    }

    private static void showDriftReport(Activity portal,boolean endurance,boolean audio,boolean original) {
        showDriftReport(portal,endurance,audio,original,false);
    }

    private static void showDriftReport(Activity portal,boolean endurance,boolean audio,boolean original,boolean stream) {
        showDriftReport(portal,endurance,audio,original,stream,false);
    }

    private static void showDriftReport(Activity portal,boolean endurance,boolean audio,boolean original,boolean stream,boolean lifecycle) {
        showDriftReport(portal,endurance,audio,original,stream,lifecycle,false);
    }

    private static void showDriftReport(Activity portal,boolean endurance,boolean audio,boolean original,boolean stream,boolean lifecycle,boolean live) {
        showDriftReport(portal,endurance,audio,original,stream,lifecycle,live,false);
    }

    private static void showDriftReport(Activity portal,boolean endurance,boolean audio,boolean original,boolean stream,boolean lifecycle,boolean live,boolean surfaceTest) {
        showDriftReport(portal,endurance,audio,original,stream,lifecycle,live,surfaceTest ? 73 : 0);
    }

    private static void showDriftReport(Activity portal,boolean endurance,boolean audio,boolean original,boolean stream,boolean lifecycle,boolean live,int recoveryVersion) {
        boolean twice=recoveryVersion==76, combined=twice || recoveryVersion==75, heldTest=combined || recoveryVersion==74, surfaceTest=recoveryVersion==73;
        String version=twice ? "v76 double recovery" : combined ? "v75 combined recovery" : heldTest ? "v74 background FIRE" : surfaceTest ? "v73 surface recovery" : live ? (original ? "v72 live recovery" : "v72 live recovery retry") : lifecycle ? (original ? "v71 original" : "v71 retry") : stream ? "v69 waveOut" : audio ? (original ? "v67" : "v67 recheck") : endurance ? "v66" : "v65";
        StringBuilder report=new StringBuilder("Charoite Portal — Meteorite Alpha\nDirectDraw test ")
                .append(version).append(" — Crystal Drift").append(audio ? " Audio\n" : endurance ? " Endurance\n" : "\n");
        report.append("Package: ").append(portal.getPackageName()).append("\nAndroid API: ").append(Build.VERSION.SDK_INT).append('\n');
        try {
            org.json.JSONObject row = twice ? readV76(portal) : combined ? readV75(portal) : heldTest ? readV74(portal) : surfaceTest ? readV73(portal) : live ? readV71(original ? v72Original(portal) : v72Checkpoint(portal)) : lifecycle ? readV71(original ? v71FirstCheckpoint(portal) : v71Checkpoint(portal)) : stream ? readV69(portal) : audio ? readV67(original ? originalV67(portal) : v67Checkpoint(portal)) : endurance ? readV66(portal) : readV65(portal);
            String phase = row.getString("phase");
            report.append("Recorded build: ").append(row.getLong("build")).append("\nPhase: ").append(phase)
                    .append("\n").append(row.getString("detail")).append('\n');
            int frames = row.getInt("frames");
            int sent = row.optInt("sent",0);
            boolean cancelled = row.optBoolean("cancelled");
            int shots=row.optInt("shots"), hits=row.optInt("hits");
            long elapsed=row.optLong("elapsed"), response=row.optLong("response",-1);
            int intervals=row.optInt("intervals");
            report.append("Shots / hits: ").append(shots).append(" / ").append(hits)
                    .append("\nKey transitions / directions observed: ").append(sent).append(" / ").append(row.optInt("directions")).append(" of 8")
                    .append("\nMovement while firing / released / final frame: ").append(row.optBoolean("overlap"))
                    .append(" / ").append(row.optBoolean("released")).append(" / ").append(row.optBoolean("complete"))
                    .append("\nDistinct Android frames / span ms: ").append(frames).append(" / ").append(elapsed)
                    .append("\nWindow: ").append(Integer.toHexString(row.getInt("hwnd")));
            if (elapsed>0) report.append(String.format(java.util.Locale.US,
                    "\nWindows frame sequence / Android sampled FPS: %.1f / %.1f",
                    intervals*1000.0/elapsed,(frames-1)*1000.0/elapsed));
            report.append("\nFIRE touch to first observed key echo ms (-1 unavailable): ").append(response)
                    .append("\nCancelled: ").append(cancelled).append(" ").append(row.optString("reason")).append('\n');
            report.append(com.charoitegames.core.CharoiteNextInstallStatusReceiver.returnReport(portal,row.getLong("build"))).append('\n');
            int expected=endurance ? 240 : 230;
            if (audio) expected=250;
            if (stream) expected=253;
            boolean lifecycleOK=true;
            if(lifecycle) {
                expected=254;
                long stop=row.optLong("stopped",-1), resume=row.optLong("resumedAt",-1), fresh=row.optLong("freshAt",-1);
                lifecycleOK=stop>=0 && resume>stop && fresh>=resume && row.optBoolean("signal") && row.optBoolean("running");
                if (live) {
                    long request=row.optLong("requestedAt",-1);
                    lifecycleOK &= request>=0 && stop>=request;
                    if (!original && !surfaceTest && !heldTest) report.append("FIRE at Home: ").append(row.optString("fireState","unknown")).append('\n');
                    report.append("Live pause requested / FIRE automatically released: ")
                          .append(request>=0).append(" / ").append((row.optInt("pauseRelease")&16)!=0).append('\n');
                }
                if (twice) {
                    org.json.JSONObject first=row.optJSONObject("firstRecovery");
                    boolean verified=first!=null && first.optBoolean("signal") && first.optBoolean("running")
                            && first.optBoolean("neutral") && first.optBoolean("freshFire") && first.optBoolean("freshMove")
                            && first.optInt("hits")>first.optInt("pauseHits") && first.optInt("hwnd")==row.optInt("hwnd")
                            && first.optInt("pid")==row.optInt("pid") && first.optInt("hits")<=row.optInt("pauseHits")
                            && first.optLong("freshAt")<row.optLong("requestedAt") && first.optInt("freshSerial")<row.optInt("lastSerial")
                            && ReturnCycle.verified(first.optInt("heldMask"),first.optInt("pauseRelease"),first.optLong("requestedAt",-1),
                                first.optLong("releasedAt",-1),first.optLong("pausedAt",-1),first.optLong("stopped",-1),
                                first.optLong("resumedAt",-1),first.optInt("lastSerial"),first.optInt("freshSerial"),first.optString("releaseRoute"))
                            && ReturnCycle.replacementVerified(first.optBoolean("newTexture"),first.optInt("lost"),first.optInt("restored"),
                                first.optLong("stopped",-1),first.optLong("lostAt",-1),first.optLong("resumedAt",-1),
                                first.optLong("boundAt",-1),first.optLong("freshAt",-1));
                    lifecycleOK &= verified;
                    report.append("First recovery verified before second: ").append(verified).append('\n');
                    if (first!=null) report.append("First release / background / fresh frame ms: ")
                            .append(first.optLong("releasedAt")-first.optLong("requestedAt")).append(" / ")
                            .append(first.optLong("resumedAt")-first.optLong("stopped")).append(" / ")
                            .append(first.optLong("freshAt")-first.optLong("resumedAt")).append('\n')
                            .append("Projectile hits before / between / after returns: ").append(first.optInt("pauseHits"))
                            .append(" / ").append(row.optInt("pauseHits")-first.optInt("pauseHits"))
                            .append(" / ").append(hits-row.optInt("pauseHits")).append("\nSecond return\n");
                }
                if (heldTest) {
                    String route=row.optString("releaseRoute","none");
                    long request=row.optLong("requestedAt",-1), release=row.optLong("releasedAt",-1);
                    int before=row.optInt("lastSerial"), after=row.optInt("freshSerial");
                    lifecycleOK &= ReturnCycle.verified(row.optInt("heldMask"),row.optInt("pauseRelease"),request,
                            release,row.optLong("pausedAt",-1),stop,resume,before,after,route);
                    report.append("Held mask / release event / delay ms: ").append(row.optInt("heldMask"))
                          .append(" / ").append(route).append(" / ").append(release>=0 ? release-request : -1)
                          .append("\nWindows frame before stop / first fresh: ").append(before).append(" / ").append(after).append('\n');
                }
                if (combined) {
                    long lost=row.optLong("lostAt",-1), bound=row.optLong("boundAt",-1);
                    lifecycleOK &= ReturnCycle.replacementVerified(row.optBoolean("newTexture"),row.optInt("lost"),
                            row.optInt("restored"),stop,lost,resume,bound,fresh);
                    report.append("Distinct replacement texture: ").append(row.optBoolean("newTexture"))
                          .append("\nResume to rebind / rebind to fresh frame ms: ")
                          .append(bound>=0 ? bound-resume : -1).append(" / ").append(fresh>=0 ? fresh-bound : -1).append('\n');
                }
                if (surfaceTest) {
                    boolean replaced=row.optBoolean("newTexture") && row.optInt("lost")==1 && row.optInt("restored")==1;
                    lifecycleOK &= replaced && (row.optInt("pauseRelease")&16)!=0
                            && row.optInt("freshSerial")>row.optInt("lastSerial") && row.optInt("lastSerial")>0;
                    report.append("Distinct replacement texture: ").append(replaced)
                        .append("\nWindows frame before loss / first fresh: ").append(row.optInt("lastSerial"))
                        .append(" / ").append(row.optInt("freshSerial")).append('\n');
                }
                report.append(surfaceTest ? "Surface lost / restored / fresh frame: " : "Android stop / resume / fresh frame: ").append(stop>=0).append(" / ").append(resume>=0)
                      .append(" / ").append(fresh>=0).append(surfaceTest ? "\nSurface gap / first fresh frame after rebind ms: " : "\nBackground / first frame after resume ms: ")
                      .append(resume>=0 ? resume-stop : -1).append(" / ").append(fresh>=0 ? fresh-resume : -1)
                      .append("\nTexture losses / restorations: ").append(row.optInt("lost")).append(" / ").append(row.optInt("restored"))
                      .append("\nForeground signal / resumed game: ").append(row.optBoolean("signal")).append(" / ").append(row.optBoolean("running"))
                      .append(surfaceTest ? "\nOverall FPS includes surface replacement.\n" : "\nOverall FPS and longest gap include time away.\n");
            }
            boolean pcmVerified=stream || !audio || CrystalDriftAudio.report(row,report);
            boolean recovered=false;
            if (endurance) {
                double early=row.optDouble("early",0), late=row.optDouble("late",0);
                boolean slowdown=early>0 && late>0 && late<early*.8;
                report.append("Play seconds: ").append(row.optInt("seconds")).append(audio ? "/40" : "/90")
                        .append("\nPause / neutral / new fire / new movement: ").append(row.optBoolean("pause"))
                        .append(" / ").append(row.optBoolean("neutral")).append(" / ").append(row.optBoolean("freshFire"))
                        .append(" / ").append(row.optBoolean("freshMove"))
                        .append("\nReleased mask / neutral echo ms: ").append(row.optInt("pauseRelease"))
                        .append(" / ").append(row.optLong("neutralMs",-1))
                        .append("\nHits at pause: ").append(row.optInt("pauseHits"))
                        .append(String.format(java.util.Locale.US,audio ? "\nSampled FPS 5–10s / 30–40s: %.1f / %.1f" : "\nSampled FPS 5–20s / 75–90s: %.1f / %.1f",early,late))
                        .append("\nFPS drop over 20%: ").append(early<=0 || late<=0 ? "unavailable" : String.valueOf(slowdown))
                        .append("\nLongest frame gap ms: ").append(row.optLong("gap"))
                        .append("\nDisplay process PSS KiB first / last / sampled peak: ").append(row.optLong("firstPss"))
                        .append(" / ").append(row.optLong("lastPss")).append(" / ").append(row.optLong("peakPss")).append('\n');
                recovered=(audio ? row.optInt("seconds")==40 : row.optInt("seconds")==90) && row.optBoolean("pause") && row.optBoolean("neutral")
                        && (live || (row.optInt("pauseRelease")&16)!=0)
                        && row.optBoolean("freshFire") && row.optBoolean("freshMove") && hits>row.optInt("pauseHits")
                        && early>0 && late>0 && row.optLong("firstPss")>0 && (audio ? elapsed>=40000 : elapsed>=90000);
            }
            boolean normalExit = false;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !"reserved".equals(phase)) {
                ActivityManager manager = portal.getSystemService(ActivityManager.class);
                if (manager != null) {
                    for (ApplicationExitInfo exit : manager.getHistoricalProcessExitReasons(
                            portal.getPackageName(), row.getInt("pid"), 20)) {
                        if (!((portal.getPackageName() + ":wine29_display").equals(exit.getProcessName()))
                                || exit.getPid() != row.getInt("pid")
                                || exit.getTimestamp() < row.getLong("timestamp")) continue;
                        report.append("Android exit reason: ").append(exit.getReason())
                                .append(", status: ").append(exit.getStatus()).append('\n');
                        if (exit.getReason() == ApplicationExitInfo.REASON_EXIT_SELF && exit.getStatus() != expected)
                            report.append("Windows checkpoint: ").append(stream ? streamFailure(exit.getStatus()) : endurance ? enduranceCheckpoint(exit.getStatus()) : driftCheckpoint(exit.getStatus())).append('\n');
                        normalExit = exit.getReason() == ApplicationExitInfo.REASON_EXIT_SELF && exit.getStatus() == expected;
                        break;
                    }
                }
            }
            String log = lifecycle ? directDrawV71Log(portal,original,live,recoveryVersion) : stream ? directDrawV69Log(portal) : audio ? directDrawV67Log(portal,original) : endurance ? directDrawV66Log(portal) : directDrawV65Log(portal);
            boolean marker = java.util.Arrays.asList(log.split("\\r?\\n")).contains(V49_MARKER);
            report.append("Isolated JNI exit marker: ").append(marker).append('\n');
            boolean windowsVerified = "fixture".equals(phase) && normalExit && marker;
            report.append("Win32 projectile hits, motion while firing, all keys up and readback: ").append(windowsVerified ? "VERIFIED" : "NOT VERIFIED").append('\n');
            if (windowsVerified && pcmVerified && (!endurance || recovered) && lifecycleOK && sent>=4 && !cancelled && frames>=3 && elapsed>0 && intervals>=frames-1
                    && response>=0 && shots>=3 && hits>0 && row.optBoolean("overlap") && row.optBoolean("moved")
                    && row.optBoolean("released") && row.optBoolean("complete") && row.getInt("hwnd")!=0)
                report.append(twice ? "RESULT: PASS — both background releases, replacement textures, renewed input, projectile hits and waveOut restarts verified. Confirm sound by ear.\n" : combined ? "RESULT: PASS — background FIRE release, replacement texture, fresh frames, new input, hit and waveOut completion verified. Confirm sound by ear.\n" : heldTest ? "RESULT: PASS — held FIRE released on background transition, fresh frames, new input, hit and waveOut completion verified. Confirm sound by ear.\n" : surfaceTest ? "RESULT: PASS — held FIRE released, new texture, fresh frames, resumed movement, new hit and waveOut completion verified. Confirm sound by ear.\n" : lifecycle ? "RESULT: PASS — Android stopped and resumed, fresh frame and input, new hit and waveOut completion verified. Confirm sound by ear.\n" : stream ? "RESULT: PASS — waveOut streamed at least 1600 blocks, paused, restarted, drained and closed. Gameplay recovery verified. Confirm sound by ear.\n" : audio ? "RESULT: PASS — Win32 PCM generation, Android playback counters, pause recovery and fresh hit verified.\n" : endurance ? "RESULT: PASS — 90 seconds, pause recovery, fresh hit and final release verified.\n" : "RESULT: PASS — Crystal Drift motion, firing, collision and release verified.\n");
            else report.append(combined ? "RESULT: NOT VERIFIED — require held release, stop, distinct replacement, fresh input and frames, new hit and exit 254 with JNI marker.\n" : surfaceTest ? "RESULT: NOT VERIFIED — require held FIRE release, one replacement, fresh frames, resumed gameplay and exit 254 with JNI marker.\n" : lifecycle ? "RESULT: NOT VERIFIED — require Home and Recents, fresh frame, resumed gameplay and audio exit 254 with JNI marker.\n" : stream ? "RESULT: NOT VERIFIED — require 40 seconds, recovery, release, exit 253 and JNI marker.\n" : audio ? "RESULT: NOT VERIFIED — require 40 seconds, PCM playback, pause recovery, fresh hit, release, exit 250 and JNI marker.\n" : endurance ? "RESULT: NOT VERIFIED — require 90 seconds, pause recovery, fresh hit, telemetry, final release, exit 240 and JNI marker.\n" : "RESULT: NOT VERIFIED — require movement while firing, hit, release, final frame, exit 230 and JNI marker.\n");
            report.append("CPU fixture only. No GPU or external game claim.\nBounded native log (last 16 KiB, paths redacted):\n").append(log);
        } catch (Exception failure) {
            report.append("RESULT: NOT VERIFIED — ").append(failure.getClass().getSimpleName());
        }
        String body = report.toString();
        new AlertDialog.Builder(portal).setTitle("Wine29 DirectDraw " + version + " report")
                .setMessage(body).setNegativeButton("Close", null)
                .setPositiveButton("Copy report", (dialog, which) -> copyReportText(portal, "DirectDraw " + version, body)).show();
    }

    public static void showDirectDrawV64(Activity portal) {
        String version = "v64";
        StringBuilder report = new StringBuilder("Charoite Portal — Meteorite Alpha\nDirectDraw test v64 — Direction switch\n");
        report.append("Package: ").append(portal.getPackageName()).append("\nAndroid API: ").append(Build.VERSION.SDK_INT).append('\n');
        try {
            org.json.JSONObject row = readV64(portal);
            String phase = row.getString("phase");
            report.append("Recorded build: ").append(row.getLong("build")).append("\nPhase: ").append(phase)
                    .append("\n").append(row.getString("detail")).append('\n');
            int frames = row.getInt("frames");
            int sent = row.optInt("sent",0);
            boolean cancelled = row.optBoolean("cancelled");
            long right = row.optLong("rightMs",-1), left = row.optLong("leftMs",-1);
            long overlap = row.optLong("overlap",-1);
            report.append("Forwarded Z down, D down/up, A down/up, Z up: ").append(sent).append("/6")
                    .append("\nACTION hold (ms, -1 incomplete): ").append(overlap)
                    .append("\nRIGHT / LEFT overlap ms: ").append(right).append(" / ").append(left)
                    .append("\nCancelled: ").append(cancelled).append(" ").append(row.optString("reason"))
                    .append("\nAndroid key scenes: ").append(frames).append("/7, hwnd ")
                    .append(Integer.toHexString(row.getInt("hwnd"))).append('\n');
            report.append(com.charoitegames.core.CharoiteNextInstallStatusReceiver.returnReport(portal,row.getLong("build"))).append('\n');
            boolean normal220 = false;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !"reserved".equals(phase)) {
                ActivityManager manager = portal.getSystemService(ActivityManager.class);
                if (manager != null) {
                    for (ApplicationExitInfo exit : manager.getHistoricalProcessExitReasons(
                            portal.getPackageName(), row.getInt("pid"), 20)) {
                        if (!((portal.getPackageName() + ":wine29_display").equals(exit.getProcessName()))
                                || exit.getPid() != row.getInt("pid")
                                || exit.getTimestamp() < row.getLong("timestamp")) continue;
                        report.append("Android exit reason: ").append(exit.getReason())
                                .append(", status: ").append(exit.getStatus()).append('\n');
                        if (exit.getReason() == ApplicationExitInfo.REASON_EXIT_SELF && exit.getStatus() != 220)
                            report.append("Windows checkpoint: ").append(switchCheckpoint(exit.getStatus())).append('\n');
                        normal220 = exit.getReason() == ApplicationExitInfo.REASON_EXIT_SELF && exit.getStatus() == 220;
                        break;
                    }
                }
            }
            String log = directDrawV64Log(portal);
            boolean marker = java.util.Arrays.asList(log.split("\\r?\\n")).contains(V49_MARKER);
            report.append("Isolated JNI exit marker: ").append(marker).append('\n');
            boolean windowsVerified = "fixture".equals(phase) && normal220 && marker;
            report.append("Win32 direction switch, all keys up and readback: ").append(windowsVerified ? "VERIFIED" : "NOT VERIFIED").append('\n');
            if (windowsVerified && sent == 6 && right > 0 && left > 0 && overlap >= right + left && !cancelled && frames == 7 && row.getInt("hwnd") != 0)
                report.append("RESULT: PASS — held action, direction switch, all keys released and seven Android scenes.\n");
            else report.append("RESULT: NOT VERIFIED — require six transitions, both overlaps, seven scenes, normal exit 220 and JNI marker.\n");
            report.append("No GPU or gameplay claim.\nBounded native log (last 16 KiB, paths redacted):\n").append(log);
        } catch (Exception failure) {
            report.append("RESULT: NOT VERIFIED — ").append(failure.getClass().getSimpleName());
        }
        String body = report.toString();
        new AlertDialog.Builder(portal).setTitle("Wine29 DirectDraw " + version + " report")
                .setMessage(body).setNegativeButton("Close", null)
                .setPositiveButton("Copy report", (dialog, which) -> copyReportText(portal, "DirectDraw " + version, body)).show();
    }

    public static void showDirectDrawV63(Activity portal) {
        String version = "v63";
        StringBuilder report = new StringBuilder("Charoite Portal — Meteorite Alpha\nDirectDraw test v63 — Two-button control\n");
        report.append("Package: ").append(portal.getPackageName()).append("\nAndroid API: ").append(Build.VERSION.SDK_INT).append('\n');
        try {
            org.json.JSONObject row = readV63(portal);
            String phase = row.getString("phase");
            report.append("Recorded build: ").append(row.getLong("build")).append("\nPhase: ").append(phase)
                    .append("\n").append(row.getString("detail")).append('\n');
            int frames = row.getInt("frames");
            int sent = row.optInt("sent",0);
            boolean cancelled = row.optBoolean("cancelled");
            long overlap = row.optLong("overlap",-1);
            report.append("Forwarded D down, Z down, Z up, D up: ").append(sent).append("/4")
                    .append("\nOverlap (ms, -1 incomplete): ").append(overlap)
                    .append("\nCancelled: ").append(cancelled).append(" ").append(row.optString("reason"))
                    .append("\nAndroid key scenes: ").append(frames).append("/5, hwnd ")
                    .append(Integer.toHexString(row.getInt("hwnd"))).append('\n');
            report.append(com.charoitegames.core.CharoiteNextInstallStatusReceiver.returnReport(portal,row.getLong("build"))).append('\n');
            boolean normal210 = false;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !"reserved".equals(phase)) {
                ActivityManager manager = portal.getSystemService(ActivityManager.class);
                if (manager != null) {
                    for (ApplicationExitInfo exit : manager.getHistoricalProcessExitReasons(
                            portal.getPackageName(), row.getInt("pid"), 20)) {
                        if (!((portal.getPackageName() + ":wine29_display").equals(exit.getProcessName()))
                                || exit.getPid() != row.getInt("pid")
                                || exit.getTimestamp() < row.getLong("timestamp")) continue;
                        report.append("Android exit reason: ").append(exit.getReason())
                                .append(", status: ").append(exit.getStatus()).append('\n');
                        if (exit.getReason() == ApplicationExitInfo.REASON_EXIT_SELF && exit.getStatus() != 210)
                            report.append("Windows checkpoint: ").append(keysCheckpoint(exit.getStatus())).append('\n');
                        normal210 = exit.getReason() == ApplicationExitInfo.REASON_EXIT_SELF && exit.getStatus() == 210;
                        break;
                    }
                }
            }
            String log = directDrawV63Log(portal);
            boolean marker = java.util.Arrays.asList(log.split("\\r?\\n")).contains(V49_MARKER);
            report.append("Isolated JNI exit marker: ").append(marker).append('\n');
            boolean windowsVerified = "fixture".equals(phase) && normal210 && marker;
            report.append("Win32 D/Z overlap, key state and readback: ").append(windowsVerified ? "VERIFIED" : "NOT VERIFIED").append('\n');
            if (windowsVerified && sent == 4 && overlap > 0 && !cancelled && frames == 5 && row.getInt("hwnd") != 0)
                report.append("RESULT: PASS — simultaneous direction and action, separate releases and five Android scenes.\n");
            else report.append("RESULT: NOT VERIFIED — require four transitions, overlap, five scenes, normal exit 210 and JNI marker.\n");
            report.append("No GPU or gameplay claim.\nBounded native log (last 16 KiB, paths redacted):\n").append(log);
        } catch (Exception failure) {
            report.append("RESULT: NOT VERIFIED — ").append(failure.getClass().getSimpleName());
        }
        String body = report.toString();
        new AlertDialog.Builder(portal).setTitle("Wine29 DirectDraw " + version + " report")
                .setMessage(body).setNegativeButton("Close", null)
                .setPositiveButton("Copy report", (dialog, which) -> copyReportText(portal, "DirectDraw " + version, body)).show();
    }

    private static void showDragReport(Activity portal, int revision) {
        String version = "v" + revision;
        boolean guided = revision >= 60;
        StringBuilder report = new StringBuilder("Charoite Portal — Meteorite Alpha\nDirectDraw test " + (revision == 62 ? "v62 — Precision drag" : revision == 61 ? "v61 — Rail drag" : guided ? "v60 — Guided drag" : "v59 — Drag control") + "\n");
        report.append("Package: ").append(portal.getPackageName()).append("\nAndroid API: ").append(Build.VERSION.SDK_INT).append('\n');
        try {
            org.json.JSONObject row = revision == 62 ? readV62(portal) : revision == 61 ? readV61(portal) : guided ? readV60(portal) : readV59(portal);
            String phase = row.getString("phase");
            report.append("Recorded build: ").append(row.getLong("build")).append("\nPhase: ").append(phase)
                    .append("\n").append(row.getString("detail")).append('\n');
            int frames = row.getInt("frames");
            boolean down = row.optBoolean("down"), up = row.optBoolean("up");
            boolean cancelled = row.optBoolean("cancelled");
            int moves = row.optInt("moves",0);
            report.append("Forwarded down / moves / up: ").append(down).append(" / ").append(moves)
                    .append(" / ").append(up).append(", cancelled: ").append(cancelled)
                    .append("\nAndroid drag checkpoints: ").append(frames).append("/5, hwnd ")
                    .append(Integer.toHexString(row.getInt("hwnd"))).append('\n');
            if (guided) {
                int zones = row.optInt("zones");
                report.append("Android gesture / dispatch / first move ms (-1 unavailable): ")
                        .append(row.optLong("gestureMs",-1)).append(" / ").append(row.optLong("dispatchMs",-1))
                        .append(" / ").append(row.optLong("firstMoveMs",-1))
                        .append("\nForwarded through zones 1 / 2: ").append((zones & 1) != 0)
                        .append(" / ").append((zones & 2) != 0)
                        .append("\nLast forwarded point: ").append(row.optInt("x",-1)).append(",")
                        .append(row.optInt("y",-1)).append('\n');
            }
            if (revision >= 61) report.append("Window excursions: ").append(row.optInt("edgeTrips"))
                    .append("\nGesture end: ").append(row.optString("dragEnd", "pending")).append('\n');
            if (revision == 62) {
                report.append("Green prompts / last cue green: ").append(row.optInt("greenCount"))
                        .append(" / ").append(row.optBoolean("greenBeforeEnd")).append('\n');
                if (up) report.append("Release offset from center (x,y): ")
                        .append(row.getInt("x")-540).append(",").append(row.getInt("y")-204).append('\n');
            }
            boolean normal200 = false;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !"reserved".equals(phase)) {
                ActivityManager manager = portal.getSystemService(ActivityManager.class);
                if (manager != null) {
                    for (ApplicationExitInfo exit : manager.getHistoricalProcessExitReasons(
                            portal.getPackageName(), row.getInt("pid"), 20)) {
                        if (!((portal.getPackageName() + ":wine29_display").equals(exit.getProcessName()))
                                || exit.getPid() != row.getInt("pid")
                                || exit.getTimestamp() < row.getLong("timestamp")) continue;
                        report.append("Android exit reason: ").append(exit.getReason())
                                .append(", status: ").append(exit.getStatus()).append('\n');
                        if (exit.getReason() == ApplicationExitInfo.REASON_EXIT_SELF && exit.getStatus() != 200)
                            report.append("Windows checkpoint: ").append(dragCheckpoint(exit.getStatus())).append('\n');
                        normal200 = exit.getReason() == ApplicationExitInfo.REASON_EXIT_SELF && exit.getStatus() == 200;
                        break;
                    }
                }
            }
            String log = revision == 62 ? directDrawV62Log(portal) : revision == 61 ? directDrawV61Log(portal) : guided ? directDrawV60Log(portal) : directDrawV59Log(portal);
            boolean marker = java.util.Arrays.asList(log.split("\\r?\\n")).contains(V49_MARKER);
            report.append("Isolated JNI exit marker: ").append(marker).append('\n');
            boolean windowsVerified = "fixture".equals(phase) && normal200 && marker;
            report.append("Win32 captured drag and readback: ").append(windowsVerified ? "VERIFIED" : "NOT VERIFIED").append('\n');
            if (windowsVerified && down && moves >= 2 && up && !cancelled && frames == 5 && row.getInt("hwnd") != 0)
                report.append("RESULT: PASS — captured Win32 drag and five ordered Android checkpoints.\n");
            else report.append("RESULT: NOT VERIFIED — require press, movement, release, five checkpoints, fixture exit 200 and JNI marker.\n");
            report.append("No GPU or gameplay claim.\nBounded native log (last 16 KiB, paths redacted):\n").append(log);
        } catch (Exception failure) {
            report.append("RESULT: NOT VERIFIED — ").append(failure.getClass().getSimpleName());
        }
        String body = report.toString();
        new AlertDialog.Builder(portal).setTitle("Wine29 DirectDraw " + version + " report")
                .setMessage(body).setNegativeButton("Close", null)
                .setPositiveButton("Copy report", (dialog, which) -> copyReportText(portal, "DirectDraw " + version, body)).show();
    }

    private static final String V58_SCRATCH = "charoite-next-wine29-directdraw-v58";

    private static AtomicFile v58Checkpoint(Context context) {
        return new AtomicFile(new File(context.getFilesDir(), "wine29-directdraw-v58-report.json"));
    }

    private static org.json.JSONObject readV58(Context context) throws Exception {
        AtomicFile file = v58Checkpoint(context);
        if (!file.getBaseFile().isFile() || file.getBaseFile().length() > 32768)
            throw new IOException("No bounded v58 report");
        return new org.json.JSONObject(new String(file.readFully(), StandardCharsets.UTF_8));
    }

    private static void writeV58(Context context, org.json.JSONObject row) throws IOException {
        AtomicFile file = v58Checkpoint(context);
        FileOutputStream output = file.startWrite();
        try {
            output.write(row.toString().getBytes(StandardCharsets.UTF_8));
            file.finishWrite(output);
        } catch (IOException failure) {
            file.failWrite(output);
            throw failure;
        }
    }

    private static void recordV58(Context context, String phase, String detail) throws Exception {
        org.json.JSONObject row = new org.json.JSONObject();
        row.put("phase", phase);
        row.put("pid", android.os.Process.myPid());
        row.put("timestamp", System.currentTimeMillis());
        row.put("build", context.getPackageManager().getPackageInfo(context.getPackageName(), 0).getLongVersionCode());
        row.put("frames", 0);
        row.put("hwnd", 0);
        String safe = detail.replaceAll("/[^\\s'\"]+", "[path]");
        row.put("detail", safe.substring(0, Math.min(safe.length(), 10000)));
        writeV58(context, row);
    }

    public static boolean v58Consumed(Activity portal) {
        return v58Checkpoint(portal).getBaseFile().exists()
                || new File(portal.getNoBackupFilesDir(), V58_SCRATCH).exists();
    }

    public static void openTouchTest(Activity portal) {
        if (!"com.charoitx".equals(portal.getPackageName())) return;
        if (v58Consumed(portal)) { showDirectDrawV58(portal); return; }
        new AlertDialog.Builder(portal).setTitle("Run DirectDraw v58 once?")
                .setMessage("Tap the white circle on the RIGHT. When the diamond moves, tap the white circle on the LEFT. Tap each target within 25 seconds. After exit, open Saved test reports. Uses a new private prefix. No games or saves are used.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Run once", (dialog, which) -> {
                    if (v58Consumed(portal)) { showDirectDrawV58(portal); return; }
                    try {
                        recordV58(portal, "reserved", "Owner consent received; reserved one shot.");
                        portal.startActivity(new Intent(portal, WineActivity.class).putExtra("directDrawV58", true));
                    } catch (Exception failure) {
                        new AlertDialog.Builder(portal).setTitle("Could not start v58")
                                .setMessage("One-shot reservation preserved. " + failure.getClass().getSimpleName())
                                .setPositiveButton("Close", null).show();
                    }
                }).show();
    }

    private static String directDrawV58Log(Activity portal) throws IOException {
        File base = portal.getNoBackupFilesDir().getCanonicalFile();
        File log = new File(base, V58_SCRATCH + "/directdraw-v58-native.log");
        if (!log.isFile() || !log.getCanonicalFile().equals(log.getAbsoluteFile())) return "";
        try (java.io.RandomAccessFile input = new java.io.RandomAccessFile(log, "r")) {
            long size = input.length();
            byte[] tail = new byte[(int)Math.min(size, 16384L)];
            input.seek(size - tail.length);
            input.readFully(tail);
            String value = new String(tail, StandardCharsets.UTF_8);
            if (size > tail.length && value.indexOf('\n') >= 0)
                value = value.substring(value.indexOf('\n') + 1);
            return value.replaceAll("[\\p{Cntrl}&&[^\\n\\t]]+", " ")
                    .replaceAll("/[^\\s'\"]+", "[path]");
        }
    }

    private static String touchCheckpoint(int code) {
        switch (code) {
            case 181: return "Could not activate or focus the Windows target";
            case 182: return "Cursor bounds reset failed";
            case 183: return "Cursor bounds unavailable or smaller than the target window";
            case 184: return "Windows did not grant pointer capture";
            case 185: case 186: return "Capture lost on " + (code == 185 ? "right" : "left") + " target";
            case 187: case 188: return "Button down outside " + (code == 187 ? "right" : "left") + " target";
            case 171: case 174: return "No button down on " + (code == 171 ? "right" : "left") + " target";
            case 172: case 175: return "No button up on " + (code == 172 ? "right" : "left") + " target";
            case 173: case 176: return "Incomplete click on " + (code == 173 ? "right" : "left") + " target";
            default: return "Fixture exited at status " + code;
        }
    }

    public static void showDirectDrawV58(Activity portal) {
        StringBuilder report = new StringBuilder("Charoite Portal — Meteorite Alpha\nDirectDraw test v58 — Touch routing\n");
        report.append("Package: ").append(portal.getPackageName()).append("\nAndroid API: ").append(Build.VERSION.SDK_INT).append('\n');
        try {
            org.json.JSONObject row = readV58(portal);
            String phase = row.getString("phase");
            report.append("Recorded build: ").append(row.getLong("build")).append("\nPhase: ").append(phase)
                    .append("\n").append(row.getString("detail")).append('\n');
            int frames = row.getInt("frames");
            int downMask = row.optInt("downMask",0);
            report.append("Targets with forwarded down: ").append(Integer.bitCount(downMask)).append("/2\n");
            int releases = row.optInt("releases",0);
            report.append("Target taps forwarded: ").append(releases).append("/2\nAndroid scenes: ")
                    .append(frames).append("/3, hwnd ").append(Integer.toHexString(row.getInt("hwnd"))).append('\n');
            boolean normal190 = false;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !"reserved".equals(phase)) {
                ActivityManager manager = portal.getSystemService(ActivityManager.class);
                if (manager != null) {
                    for (ApplicationExitInfo exit : manager.getHistoricalProcessExitReasons(
                            portal.getPackageName(), row.getInt("pid"), 20)) {
                        if (!((portal.getPackageName() + ":wine29_display").equals(exit.getProcessName()))
                                || exit.getPid() != row.getInt("pid")
                                || exit.getTimestamp() < row.getLong("timestamp")) continue;
                        report.append("Android exit reason: ").append(exit.getReason())
                                .append(", status: ").append(exit.getStatus()).append('\n');
                        if (exit.getReason() == ApplicationExitInfo.REASON_EXIT_SELF && exit.getStatus() != 190)
                            report.append("Windows checkpoint: ").append(touchCheckpoint(exit.getStatus())).append('\n');
                        normal190 = exit.getReason() == ApplicationExitInfo.REASON_EXIT_SELF && exit.getStatus() == 190;
                        break;
                    }
                }
            }
            String log = directDrawV58Log(portal);
            boolean marker = java.util.Arrays.asList(log.split("\\r?\\n")).contains(V49_MARKER);
            report.append("Isolated JNI exit marker: ").append(marker).append('\n');
            boolean windowsVerified = "fixture".equals(phase) && normal190 && marker;
            report.append("Win32 target clicks and readback: ").append(windowsVerified ? "VERIFIED" : "NOT VERIFIED").append('\n');
            if (downMask == 3 && windowsVerified && releases == 2 && frames == 3 && row.getInt("hwnd") != 0)
                report.append("RESULT: PASS — two target taps, Win32 clicks and three ordered Android scenes.\n");
            else report.append("RESULT: NOT VERIFIED — require both taps, all three scenes, fixture exit 190 and JNI marker.\n");
            report.append("No GPU or gameplay claim.\nBounded native log (last 16 KiB, paths redacted):\n").append(log);
        } catch (Exception failure) {
            report.append("RESULT: NOT VERIFIED — ").append(failure.getClass().getSimpleName());
        }
        String body = report.toString();
        new AlertDialog.Builder(portal).setTitle("Wine29 DirectDraw v58 report")
                .setMessage(body).setNegativeButton("Close", null)
                .setPositiveButton("Copy report", (dialog, which) -> copyReportText(portal, "DirectDraw v58", body)).show();
    }

    private static final String V57_SCRATCH = "charoite-next-wine29-directdraw-v57";

    private static AtomicFile v57Checkpoint(Context context) {
        return new AtomicFile(new File(context.getFilesDir(), "wine29-directdraw-v57-report.json"));
    }

    private static org.json.JSONObject readV57(Context context) throws Exception {
        AtomicFile file = v57Checkpoint(context);
        if (!file.getBaseFile().isFile() || file.getBaseFile().length() > 32768)
            throw new IOException("No bounded v57 report");
        return new org.json.JSONObject(new String(file.readFully(), StandardCharsets.UTF_8));
    }

    private static String directDrawV57Log(Activity portal) throws IOException {
        File base = portal.getNoBackupFilesDir().getCanonicalFile();
        File log = new File(base, V57_SCRATCH + "/directdraw-v57-native.log");
        if (!log.isFile() || !log.getCanonicalFile().equals(log.getAbsoluteFile())) return "";
        try (java.io.RandomAccessFile input = new java.io.RandomAccessFile(log, "r")) {
            long size = input.length();
            byte[] tail = new byte[(int)Math.min(size, 16384L)];
            input.seek(size - tail.length);
            input.readFully(tail);
            String value = new String(tail, StandardCharsets.UTF_8);
            if (size > tail.length && value.indexOf('\n') >= 0)
                value = value.substring(value.indexOf('\n') + 1);
            return value.replaceAll("[\\p{Cntrl}&&[^\\n\\t]]+", " ")
                    .replaceAll("/[^\\s'\"]+", "[path]");
        }
    }

    public static void showDirectDrawV57(Activity portal) {
        StringBuilder report = new StringBuilder("Charoite Portal — Meteorite Alpha\nDirectDraw test v57 — Touch control\n");
        report.append("Package: ").append(portal.getPackageName()).append("\nAndroid API: ").append(Build.VERSION.SDK_INT).append('\n');
        try {
            org.json.JSONObject row = readV57(portal);
            String phase = row.getString("phase");
            report.append("Recorded build: ").append(row.getLong("build")).append("\nPhase: ").append(phase)
                    .append("\n").append(row.getString("detail")).append('\n');
            int frames = row.getInt("frames");
            int releases = row.optInt("releases",0);
            report.append("Target taps forwarded: ").append(releases).append("/2\nAndroid scenes: ")
                    .append(frames).append("/3, hwnd ").append(Integer.toHexString(row.getInt("hwnd"))).append('\n');
            boolean normal180 = false;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !"reserved".equals(phase)) {
                ActivityManager manager = portal.getSystemService(ActivityManager.class);
                if (manager != null) {
                    for (ApplicationExitInfo exit : manager.getHistoricalProcessExitReasons(
                            portal.getPackageName(), row.getInt("pid"), 20)) {
                        if (!((portal.getPackageName() + ":wine29_display").equals(exit.getProcessName()))
                                || exit.getPid() != row.getInt("pid")
                                || exit.getTimestamp() < row.getLong("timestamp")) continue;
                        report.append("Android exit reason: ").append(exit.getReason())
                                .append(", status: ").append(exit.getStatus()).append('\n');
                        normal180 = exit.getReason() == ApplicationExitInfo.REASON_EXIT_SELF && exit.getStatus() == 180;
                        break;
                    }
                }
            }
            String log = directDrawV57Log(portal);
            boolean marker = java.util.Arrays.asList(log.split("\\r?\\n")).contains(V49_MARKER);
            report.append("Isolated JNI exit marker: ").append(marker).append('\n');
            boolean windowsVerified = "fixture".equals(phase) && normal180 && marker;
            report.append("Win32 target clicks and readback: ").append(windowsVerified ? "VERIFIED" : "NOT VERIFIED").append('\n');
            if (windowsVerified && releases == 2 && frames == 3 && row.getInt("hwnd") != 0)
                report.append("RESULT: PASS — two target taps, Win32 clicks and three ordered Android scenes.\n");
            else report.append("RESULT: NOT VERIFIED — require both taps, all three scenes, fixture exit 180 and JNI marker.\n");
            report.append("No GPU or gameplay claim.\nBounded native log (last 16 KiB, paths redacted):\n").append(log);
        } catch (Exception failure) {
            report.append("RESULT: NOT VERIFIED — ").append(failure.getClass().getSimpleName());
        }
        String body = report.toString();
        new AlertDialog.Builder(portal).setTitle("Wine29 DirectDraw v57 report")
                .setMessage(body).setNegativeButton("Close", null)
                .setPositiveButton("Copy report", (dialog, which) -> copyReportText(portal, "DirectDraw v57", body)).show();
    }

    private static final String V56_SCRATCH = "charoite-next-wine29-directdraw-v56";

    private static AtomicFile v56Checkpoint(Context context) {
        return new AtomicFile(new File(context.getFilesDir(), "wine29-directdraw-v56-report.json"));
    }

    private static org.json.JSONObject readV56(Context context) throws Exception {
        AtomicFile file = v56Checkpoint(context);
        if (!file.getBaseFile().isFile() || file.getBaseFile().length() > 32768)
            throw new IOException("No bounded v56 report");
        return new org.json.JSONObject(new String(file.readFully(), StandardCharsets.UTF_8));
    }

    private static void writeV56(Context context, org.json.JSONObject row) throws IOException {
        AtomicFile file = v56Checkpoint(context);
        FileOutputStream output = file.startWrite();
        try {
            output.write(row.toString().getBytes(StandardCharsets.UTF_8));
            file.finishWrite(output);
        } catch (IOException failure) {
            file.failWrite(output);
            throw failure;
        }
    }

    private static void recordV56(Context context, String phase, String detail) throws Exception {
        org.json.JSONObject row = new org.json.JSONObject();
        row.put("phase", phase);
        row.put("pid", android.os.Process.myPid());
        row.put("timestamp", System.currentTimeMillis());
        row.put("build", context.getPackageManager().getPackageInfo(context.getPackageName(), 0).getLongVersionCode());
        row.put("frames", 0);
        row.put("hwnd", 0);
        String safe = detail.replaceAll("/[^\\s'\"]+", "[path]");
        row.put("detail", safe.substring(0, Math.min(safe.length(), 10000)));
        writeV56(context, row);
    }

    public static boolean v56Consumed(Activity portal) {
        return v56Checkpoint(portal).getBaseFile().exists()
                || new File(portal.getNoBackupFilesDir(), V56_SCRATCH).exists();
    }

    public static void openIndexedMotion(Activity portal) {
        if (!"com.charoitx".equals(portal.getPackageName())) return;
        if (v56Consumed(portal)) { showDirectDrawV56(portal); return; }
        new AlertDialog.Builder(portal).setTitle("Run DirectDraw v56 once?")
                .setMessage("Creates a new private Wine29 test prefix. Watch a diamond travel across three rows and swap colors. Wait without tapping, then copy the report. No GPU, game, existing prefix or saves are used.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Run once", (dialog, which) -> {
                    if (v56Consumed(portal)) { showDirectDrawV56(portal); return; }
                    try {
                        recordV56(portal, "reserved", "Owner consent received; reserved one shot.");
                        portal.startActivity(new Intent(portal, WineActivity.class).putExtra("directDrawV56", true));
                    } catch (Exception failure) {
                        new AlertDialog.Builder(portal).setTitle("Could not start v56")
                                .setMessage("One-shot reservation preserved. " + failure.getClass().getSimpleName())
                                .setPositiveButton("Close", null).show();
                    }
                }).show();
    }

    private static String directDrawV56Log(Activity portal) throws IOException {
        File base = portal.getNoBackupFilesDir().getCanonicalFile();
        File log = new File(base, V56_SCRATCH + "/directdraw-v56-native.log");
        if (!log.isFile() || !log.getCanonicalFile().equals(log.getAbsoluteFile())) return "";
        try (java.io.RandomAccessFile input = new java.io.RandomAccessFile(log, "r")) {
            long size = input.length();
            byte[] tail = new byte[(int)Math.min(size, 16384L)];
            input.seek(size - tail.length);
            input.readFully(tail);
            String value = new String(tail, StandardCharsets.UTF_8);
            if (size > tail.length && value.indexOf('\n') >= 0)
                value = value.substring(value.indexOf('\n') + 1);
            return value.replaceAll("[\\p{Cntrl}&&[^\\n\\t]]+", " ")
                    .replaceAll("/[^\\s'\"]+", "[path]");
        }
    }

    public static void showDirectDrawV56(Activity portal) {
        StringBuilder report = new StringBuilder("Charoite Portal — Meteorite Alpha\nDirectDraw test v56 — Indexed motion\n");
        report.append("Package: ").append(portal.getPackageName()).append("\nAndroid API: ").append(Build.VERSION.SDK_INT).append('\n');
        try {
            org.json.JSONObject row = readV56(portal);
            String phase = row.getString("phase");
            report.append("Recorded build: ").append(row.getLong("build")).append("\nPhase: ").append(phase)
                    .append("\n").append(row.getString("detail")).append('\n');
            int frames = row.getInt("frames");
            long mask = row.optLong("mask", 0);
            int reversed = row.optInt("reversed", 0);
            int unmatched = row.optInt("unmatched", 0);
            report.append("Android ordered motion frames: ").append(frames).append("/48, hwnd ")
                    .append(Integer.toHexString(row.getInt("hwnd"))).append('\n');
            report.append("First to last matched update (ms): ").append(row.optLong("spanMs", 0))
                    .append("\nReversed updates: ").append(reversed)
                    .append("\nUnmatched updates after first frame: ").append(unmatched).append('\n');
            if (frames < 48) {
                report.append("Unobserved positions (1–48):");
                for (int i = 0; i < 48; ++i) if ((mask & (1L << i)) == 0) report.append(' ').append(i+1);
                report.append('\n');
            }
            boolean normal170 = false;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !"reserved".equals(phase)) {
                ActivityManager manager = portal.getSystemService(ActivityManager.class);
                if (manager != null) {
                    for (ApplicationExitInfo exit : manager.getHistoricalProcessExitReasons(
                            portal.getPackageName(), row.getInt("pid"), 20)) {
                        if (!((portal.getPackageName() + ":wine29_display").equals(exit.getProcessName()))
                                || exit.getPid() != row.getInt("pid")
                                || exit.getTimestamp() < row.getLong("timestamp")) continue;
                        report.append("Android exit reason: ").append(exit.getReason())
                                .append(", status: ").append(exit.getStatus()).append('\n');
                        normal170 = exit.getReason() == ApplicationExitInfo.REASON_EXIT_SELF && exit.getStatus() == 170;
                        break;
                    }
                }
            }
            String log = directDrawV56Log(portal);
            boolean marker = java.util.Arrays.asList(log.split("\\r?\\n")).contains(V49_MARKER);
            report.append("Isolated JNI exit marker: ").append(marker).append('\n');
            boolean windowsVerified = "fixture".equals(phase) && normal170 && marker;
            report.append("Win32 palette conversion / DCs: ").append(windowsVerified ? "VERIFIED 48 frames" : "NOT VERIFIED").append('\n');
            if (windowsVerified && frames == 48 && mask == (1L << 48) - 1 && reversed == 0 && unmatched == 0 && row.getInt("hwnd") != 0)
                report.append("RESULT: PASS — 48 ordered Android sprite positions, palette changes and background samples verified.\n");
            else report.append("RESULT: NOT VERIFIED — require fixture phase, exit 170, JNI marker and 48 ordered Android frames without unmatched or reversed updates.\n");
            report.append("No GPU or gameplay claim.\nBounded native log (last 16 KiB, paths redacted):\n").append(log);
        } catch (Exception failure) {
            report.append("RESULT: NOT VERIFIED — ").append(failure.getClass().getSimpleName());
        }
        String body = report.toString();
        new AlertDialog.Builder(portal).setTitle("Wine29 DirectDraw v56 report")
                .setMessage(body).setNegativeButton("Close", null)
                .setPositiveButton("Copy report", (dialog, which) -> copyReportText(portal, "DirectDraw v56", body)).show();
    }

    private static final String V55_SCRATCH = "charoite-next-wine29-directdraw-v55";

    private static AtomicFile v55Checkpoint(Context context) {
        return new AtomicFile(new File(context.getFilesDir(), "wine29-directdraw-v55-report.json"));
    }

    private static org.json.JSONObject readV55(Context context) throws Exception {
        AtomicFile file = v55Checkpoint(context);
        if (!file.getBaseFile().isFile() || file.getBaseFile().length() > 32768)
            throw new IOException("No bounded v55 report");
        return new org.json.JSONObject(new String(file.readFully(), StandardCharsets.UTF_8));
    }

    private static void writeV55(Context context, org.json.JSONObject row) throws IOException {
        AtomicFile file = v55Checkpoint(context);
        FileOutputStream output = file.startWrite();
        try {
            output.write(row.toString().getBytes(StandardCharsets.UTF_8));
            file.finishWrite(output);
        } catch (IOException failure) {
            file.failWrite(output);
            throw failure;
        }
    }

    private static void recordV55(Context context, String phase, String detail) throws Exception {
        org.json.JSONObject row = new org.json.JSONObject();
        row.put("phase", phase);
        row.put("pid", android.os.Process.myPid());
        row.put("timestamp", System.currentTimeMillis());
        row.put("build", context.getPackageManager().getPackageInfo(context.getPackageName(), 0).getLongVersionCode());
        row.put("frames", 0);
        row.put("hwnd", 0);
        String safe = detail.replaceAll("/[^\\s'\"]+", "[path]");
        row.put("detail", safe.substring(0, Math.min(safe.length(), 10000)));
        writeV55(context, row);
    }

    public static boolean v55Consumed(Activity portal) {
        return v55Checkpoint(portal).getBaseFile().exists()
                || new File(portal.getNoBackupFilesDir(), V55_SCRATCH).exists();
    }

    public static void openPalettePresentation(Activity portal) {
        if (!"com.charoitx".equals(portal.getPackageName())) return;
        if (v55Consumed(portal)) { showDirectDrawV55(portal); return; }
        new AlertDialog.Builder(portal).setTitle("Run DirectDraw v55 once?")
                .setMessage("Creates a new private Wine29 test prefix. Watch the orange and purple panels swap colors inside a teal border. Wait without tapping, then copy the report. No GPU, game, existing prefix or saves are used.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Run once", (dialog, which) -> {
                    if (v55Consumed(portal)) { showDirectDrawV55(portal); return; }
                    try {
                        recordV55(portal, "reserved", "Owner consent received; reserved one shot.");
                        portal.startActivity(new Intent(portal, WineActivity.class).putExtra("directDrawV55", true));
                    } catch (Exception failure) {
                        new AlertDialog.Builder(portal).setTitle("Could not start v55")
                                .setMessage("One-shot reservation preserved. " + failure.getClass().getSimpleName())
                                .setPositiveButton("Close", null).show();
                    }
                }).show();
    }

    private static String directDrawV55Log(Activity portal) throws IOException {
        File base = portal.getNoBackupFilesDir().getCanonicalFile();
        File log = new File(base, V55_SCRATCH + "/directdraw-v55-native.log");
        if (!log.isFile() || !log.getCanonicalFile().equals(log.getAbsoluteFile())) return "";
        try (java.io.RandomAccessFile input = new java.io.RandomAccessFile(log, "r")) {
            long size = input.length();
            byte[] tail = new byte[(int)Math.min(size, 16384L)];
            input.seek(size - tail.length);
            input.readFully(tail);
            String value = new String(tail, StandardCharsets.UTF_8);
            if (size > tail.length && value.indexOf('\n') >= 0)
                value = value.substring(value.indexOf('\n') + 1);
            return value.replaceAll("[\\p{Cntrl}&&[^\\n\\t]]+", " ")
                    .replaceAll("/[^\\s'\"]+", "[path]");
        }
    }

    public static void showDirectDrawV55(Activity portal) {
        StringBuilder report = new StringBuilder("Charoite Portal — Meteorite Alpha\nDirectDraw test v55 — Indexed palette presentation\n");
        report.append("Package: ").append(portal.getPackageName()).append("\nAndroid API: ").append(Build.VERSION.SDK_INT).append('\n');
        try {
            org.json.JSONObject row = readV55(portal);
            String phase = row.getString("phase");
            report.append("Recorded build: ").append(row.getLong("build")).append("\nPhase: ").append(phase)
                    .append("\n").append(row.getString("detail")).append('\n');
            int frames = row.getInt("frames");
            report.append("Android ordered palette frames: ").append(frames).append("/2, hwnd ")
                    .append(Integer.toHexString(row.getInt("hwnd"))).append('\n');
            boolean normal160 = false;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !"reserved".equals(phase)) {
                ActivityManager manager = portal.getSystemService(ActivityManager.class);
                if (manager != null) {
                    for (ApplicationExitInfo exit : manager.getHistoricalProcessExitReasons(
                            portal.getPackageName(), row.getInt("pid"), 20)) {
                        if (!((portal.getPackageName() + ":wine29_display").equals(exit.getProcessName()))
                                || exit.getPid() != row.getInt("pid")
                                || exit.getTimestamp() < row.getLong("timestamp")) continue;
                        report.append("Android exit reason: ").append(exit.getReason())
                                .append(", status: ").append(exit.getStatus()).append('\n');
                        normal160 = exit.getReason() == ApplicationExitInfo.REASON_EXIT_SELF && exit.getStatus() == 160;
                        break;
                    }
                }
            }
            String log = directDrawV55Log(portal);
            boolean marker = java.util.Arrays.asList(log.split("\\r?\\n")).contains(V49_MARKER);
            report.append("Isolated JNI exit marker: ").append(marker).append('\n');
            boolean windowsVerified = "fixture".equals(phase) && normal160 && marker;
            report.append("Win32 palette conversion / DCs: ").append(windowsVerified ? "VERIFIED both frames" : "NOT VERIFIED").append('\n');
            if (windowsVerified && frames == 2 && row.getInt("hwnd") != 0)
                report.append("RESULT: PASS — DirectDraw indexed conversion, palette swap, primary Blt and two ordered Android frames.\n");
            else report.append("RESULT: NOT VERIFIED — require fixture phase, exit 160, JNI marker and both Android frames.\n");
            report.append("No GPU or gameplay claim.\nBounded native log (last 16 KiB, paths redacted):\n").append(log);
        } catch (Exception failure) {
            report.append("RESULT: NOT VERIFIED — ").append(failure.getClass().getSimpleName());
        }
        String body = report.toString();
        new AlertDialog.Builder(portal).setTitle("Wine29 DirectDraw v55 report")
                .setMessage(body).setNegativeButton("Close", null)
                .setPositiveButton("Copy report", (dialog, which) -> copyReportText(portal, "DirectDraw v55", body)).show();
    }

    public static void launchCheck(Activity portal) {
        launch(portal, false);
    }

    public static void launchWindow(Activity portal) {
        launch(portal, true);
    }

    private static void launch(Activity portal, boolean window) {
        if (window && new File(portal.getNoBackupFilesDir(), "charoite-next-wine29-x64-window-v48").exists()) {
            if (checkpoint(portal).getBaseFile().isFile()) showLastCheck(portal);
            else {
                String prior = loadLastWindowReport(portal);
                if (prior == null || recordedWindowVersion(prior) != 48) {
                    showWindowLog(portal);
                    return;
                }
                new AlertDialog.Builder(portal).setTitle(reportStamp(prior))
                        .setMessage(prior).setNegativeButton("Close", null)
                        .setNeutralButton("Summary", (d, w) -> showSummary(portal, prior))
                        .setPositiveButton("Copy report", (dialog, which) ->
                                copyCompleteWindowReport(portal, prior)).show();
            }
            return;
        }
        try {
            record(portal, "Interrupted before the Wine29 display activity started.");
            portal.startActivity(new Intent(portal, WineActivity.class).putExtra("window", window));
        } catch (IOException | RuntimeException failure) {
            checkpoint(portal).delete();
            new AlertDialog.Builder(portal).setTitle("Wine29 display check")
                    .setMessage("Could not start the check. " + failure.getClass().getSimpleName())
                    .setPositiveButton("OK", null).show();
        }
    }

    public static void showLastCheck(Activity portal) {
        android.content.SharedPreferences pending93=portal.getSharedPreferences("gui93-return",MODE_PRIVATE);
        if(pending93.getBoolean("pending",false)) {
            pending93.edit().remove("pending").apply();
            portal.getWindow().getDecorView().postDelayed(()->offer93(portal),1100);
            return;
        }
        AtomicFile file = checkpoint(portal);
        if (!file.getBaseFile().isFile()) return;
        try {
            long recordedAt = file.getBaseFile().lastModified();
            String report = new String(file.readFully(), StandardCharsets.UTF_8);
            if (report.startsWith("Interrupted")) {
                String exitDescription = describeExit(portal, recordedAt);
                // A deliberate Wine fixture ExitProcess (15/16/17/42) ends the
                // one-shot check, it does not mean Android interrupted it.
                // Keep "Interrupted" for crashes, missing process evidence,
                // and incomplete launch paths; never infer graphics success.
                if (exitDescription.startsWith("\nAndroid reports process exit (status ") &&
                        report.startsWith("Interrupted during Wine29 x64 window test;")) {
                    report = "Wine29 x64 window test ended; Android frame checkpoints:\n" +
                            report.substring(report.indexOf('\n') + 1);
                }
                report += exitDescription;
            }
            // Save the finalized exit reason and bounded frame history before
            // consuming the one-shot checkpoint. Never alter historical scratch.
            try {
                // Library checks and failed repeat launches have no window stamp.
                // They can be copied directly but must not displace a recorded run.
                if (recordedWindowVersion(report) > 0) saveLastWindowReport(portal, report);
                file.delete();
            } catch (IOException failure) {
                android.util.Log.w("Wine29Display", "Could not retain finalized display report", failure);
            }
            final String displayedReport = report;
            new AlertDialog.Builder(portal).setTitle(reportStamp(displayedReport))
                    .setMessage(displayedReport)
                    .setNeutralButton("Summary", (d, w) -> showSummary(portal, displayedReport))
                    .setNegativeButton("Close", null)
                    .setPositiveButton("Copy report", (dialog, which) ->
                            copyCompleteWindowReport(portal, displayedReport)).show();
        } catch (IOException failure) {
            android.util.Log.w("Wine29Display", "Could not read display checkpoint", failure);
            new AlertDialog.Builder(portal).setTitle("Cannot read pending report")
                    .setMessage("No text was copied. The earlier saved report is unchanged.")
                    .setPositiveButton("Close", null).show();
        }
    }

    private static String describeExit(Activity portal, long recordedAt) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return "";
        ActivityManager manager = portal.getSystemService(ActivityManager.class);
        if (manager == null) return "";
        String processName = portal.getPackageName() + ":wine29_display";
        try {
            for (ApplicationExitInfo exit : manager.getHistoricalProcessExitReasons(
                    portal.getPackageName(), 0, 20)) {
                if (!processName.equals(exit.getProcessName()) || exit.getTimestamp() < recordedAt) {
                    continue;
                }
                String reason;
                switch (exit.getReason()) {
                    case ApplicationExitInfo.REASON_CRASH_NATIVE: reason = "native crash"; break;
                    case ApplicationExitInfo.REASON_CRASH: reason = "Java crash"; break;
                    case ApplicationExitInfo.REASON_SIGNALED: reason = "signal"; break;
                    case ApplicationExitInfo.REASON_EXIT_SELF: reason = "process exit"; break;
                    case ApplicationExitInfo.REASON_ANR: reason = "process did not respond"; break;
                    default: reason = "reason " + exit.getReason(); break;
                }
                String report = "\nAndroid reports " + reason + " (status " + exit.getStatus() + ").";
                // v17 exit codes are diagnostic, never count a single pixel
                // as Windows/Android graphics success.
                if (exit.getReason() == ApplicationExitInfo.REASON_EXIT_SELF) {
                    switch (exit.getStatus()) {
                        case 15: return report + "\nNeither Windows client nor screen pixel matched.";
                        case 16: return report + "\nWindows client pixel matched; screen readback did not.";
                        case 17: return report + "\nWindows screen pixel matched; client readback did not.";
                        case 67: return report + "\nWindows could not restore the edit procedure or destroy every test window.";
                        case 68: return report + "\nWindows verified 42, 1, popup OK, focus return, 2 and both teal pixels.";
                        case 74: return report + "\nWindows verified 42, two owned popup confirmations and focus returns, final 2 and both teal pixels.";
                        case 75: return report + "\nWindows move or resize geometry failed.";
                        case 76: return report + "\nWindows resized but new-region or teal readback failed.";
                        case 77: return report + "\nWindows verified both popups, teal, moved/resized owner and both DCs at new-region orange and teal pixels.";
                        case 78: return report + "\nWindows animation sequence did not verify all six live frames.";
                        case 79: return report + "\nWindows verified popups, resize and six ordered animated frames in both DCs.";
                        case 69: return report + "\nWindows could not create the owned popup or OK button.";
                        case 70: return report + "\nWindows could not focus the popup button.";
                        case 71: return report + "\nWindows did not receive a complete popup OK click.";
                        case 72: return report + "\nWindows could not close the popup.";
                        case 73: return report + "\nWindows did not restore focus to the original window.";
                        case 62: return report + "\nWindows verified 42 and routed clicks to 1 then 2 without prior capture. Both pixels turned teal.";
                        case 63: return report + "\nMouse capture was already active before a button press.";
                        case 64: return report + "\nWindows routed pointer input outside both buttons.";
                        case 65: return report + "\nWindows accepted button 1, awaiting a valid click on 2.";
                        case 66: return report + "\nWindows received button 2 before button 1.";
                        case 53: return report + "\nWindows verified 42 via the numeric edit subclass and button. Both pixels turned teal. Check Android input response separately.";
                        case 54: return report + "\nWindows could not create the text box or Verify button.";
                        case 55: return report + "\nWindows text box received no digit key press.";
                        case 56: return report + "\nWindows did not receive both matching digit releases.";
                        case 57: return report + "\nWindows text box did not contain 42.";
                        case 58: return report + "\nWindows target button received no in-bounds press.";
                        case 59: return report + "\nWindows target button received no matching release.";
                        case 60: return report + "\nWindows received the pointer events but no button command.";
                        case 61: return report + "\nWindows did not verify the text and click together.";
                        case 43: return report + "\nWindows received a click and both pixels changed to teal. Check Android input response separately.";
                        case 46: return report + "\nWindows could not acquire mouse capture and received no complete click.";
                        case 47: return report + "\nWindows lost mouse capture before a complete click.";
                        case 48: return report + "\nWindows received only out-of-bounds presses.";
                        case 49: return report + "\nWindows received only out-of-bounds releases.";
                        case 50: return report + "\nWindows received a press but no release.";
                        case 51: return report + "\nWindows received a release but no press.";
                        case 52: return report + "\nWindows received unpaired button messages.";
                        case 44: return report + "\nGraphics passed. No complete Windows click within 20 seconds.";
                        case 45: return report + "\nWindows received a click but the teal pixel checks failed.";
                        case 42: return report + "\nWindows dual-pixel fixture passed; Android visible frame still separate.";
                        default: break;
                    }
                }
                return exit.getReason() == ApplicationExitInfo.REASON_CRASH_NATIVE
                        || exit.getReason() == ApplicationExitInfo.REASON_SIGNALED
                        ? report + readAbortMessage(exit) : report;
            }
        } catch (RuntimeException failure) {
            android.util.Log.w("Wine29Display", "Could not read process exit reason", failure);
        }
        return "\nAndroid has no matching process-exit record yet.";
    }

    private static String readAbortMessage(ApplicationExitInfo exit) {
        // Android tombstone.proto: the top-level abort_message is string field 14.
        try (InputStream trace = exit.getTraceInputStream()) {
            if (trace == null) return "\nAndroid has no native abort detail.";
            DataInputStream input = new DataInputStream(new BufferedInputStream(trace));
            int remaining = 128 * 1024;
            while (remaining > 0) {
                long tag = readVarint(input);
                remaining -= 10;
                int wire = (int) (tag & 7);
                if (wire == 0) {
                    readVarint(input);
                    remaining -= 10;
                    continue;
                }
                long length;
                switch (wire) {
                    case 1: length = 8; break;
                    case 2: length = readVarint(input); remaining -= 10; break;
                    case 5: length = 4; break;
                    default: return "\nAndroid returned an unreadable abort detail.";
                }
                if (length < 0 || length > remaining) break;
                if (tag == ((14 << 3) | 2)) {
                    byte[] bytes = new byte[(int) Math.min(length, 768)];
                    input.readFully(bytes);
                    String detail = new String(bytes, StandardCharsets.UTF_8)
                            .replaceAll("[\\p{Cntrl}]+", " ")
                            .replaceAll("/[^\\s'\"]+", "[path]").trim();
                    if (!detail.isEmpty()) return "\nNative abort: " + detail;
                    break;
                }
                if (input.skipBytes((int) length) != length) break;
                remaining -= (int) length;
            }
        } catch (IOException | RuntimeException failure) {
            android.util.Log.w("Wine29Display", "Could not read native abort detail", failure);
        }
        return "\nAndroid has no readable native abort detail.";
    }

    private static long readVarint(DataInputStream input) throws IOException {
        long value = 0;
        for (int shift = 0; shift < 64; shift += 7) {
            int next = input.readUnsignedByte();
            if (shift == 63 && next > 1) throw new IOException("Invalid tombstone varint");
            value |= (long) (next & 127) << shift;
            if ((next & 128) == 0) return value;
        }
        throw new IOException("Invalid tombstone varint");
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        gui93=getIntent().getIntExtra("gui93",0);
        if(gui93!=0) {
            if(state!=null || gui93<11 || gui93>12 || !"com.charoitx".equals(getPackageName())
                    || checkpoint93(this,gui93).getBaseFile().exists()) {finish();return;}
            start93();
            return;
        }
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        int inset = Math.round(20 * getResources().getDisplayMetrics().density);
        layout.setPadding(inset, inset, inset, inset);
        TextView result = new TextView(this);
        boolean window = getIntent().getBooleanExtra("window", false);
        directDrawV49 = getIntent().getBooleanExtra("directDrawV49", false);
        directDrawV50 = getIntent().getBooleanExtra("directDrawV50", false);
        directDrawV51 = getIntent().getBooleanExtra("directDrawV51", false);
        directDrawV52 = getIntent().getBooleanExtra("directDrawV52", false);
        directDrawV54 = getIntent().getBooleanExtra("directDrawV54", false);
        directDrawV53 = getIntent().getBooleanExtra("directDrawV53", false);
        directDrawV55 = getIntent().getBooleanExtra("directDrawV55", false);
        directDrawV56 = getIntent().getBooleanExtra("directDrawV56", false);
        directDrawV58 = getIntent().getBooleanExtra("directDrawV58", false);
        directDrawV62 = getIntent().getBooleanExtra("directDrawV62", false);
        directDrawV63 = getIntent().getBooleanExtra("directDrawV63", false);
        directDrawV64 = getIntent().getBooleanExtra("directDrawV64", false);
        directDrawV65 = getIntent().getBooleanExtra("directDrawV65", false);
        directDrawV66 = getIntent().getBooleanExtra("directDrawV66", false);
        directDrawV76 = getIntent().getBooleanExtra("directDrawV76", false);
        session86=getIntent().getIntExtra("installed86",0);
        if (session86<0 || session86>9) { finish(); return; }
        directDrawV69 = session86!=0 || getIntent().getBooleanExtra("directDrawV69", false);
        directDrawV67 = getIntent().getBooleanExtra("directDrawV67", false);
        waveOutV68 = getIntent().getBooleanExtra("waveOutV68",false);
        if (waveOutV68) {
            if (state != null || window || directDrawV76 || directDrawV69 || directDrawV67 || directDrawV66 || directDrawV65 || directDrawV64 || directDrawV63 || directDrawV62 || directDrawV58 || directDrawV56 || directDrawV55 || directDrawV51 || directDrawV52 || directDrawV53 || directDrawV54 || directDrawV49 || directDrawV50 || !"com.charoitx".equals(getPackageName())) {
                finish(); return;
            }
            try {
                if (!"reserved".equals(readV68(this).getString("phase"))) { finish(); return; }
                recordV68(this, "preparing", "Preparing only the new v68 private prefix.");
            } catch (Exception failure) { finish(); return; }
            result.setText("Preparing Windows audio… Listen for three rising tones.");
            layout.addView(result);
            setContentView(layout);
            new Thread(() -> {
                String checked = com.charoitegames.core.CharoiteWine29V28FocusedInfProbe.runWaveOutV68(this, this::launchWaveOutV68Fixture);
                runOnUiThread(() -> {
                    try {
                        org.json.JSONObject row = readV68(this);
                        row.put("phase", "returned");
                        String safe = checked.replaceAll("/[^\\s'\"]+", "[path]");
                        row.put("detail", safe.substring(0, Math.min(safe.length(), 10000)));
                        writeV68(this, row);
                    } catch (Exception failure) { android.util.Log.w("Wine29Display", "Could not record v68 result", failure); }
                    if (!isDestroyed()) finish();
                });
            }, "Wine29WaveOutV68").start();
            return;
        }
        if (directDrawV76) {
            if (state != null || window || directDrawV69 || directDrawV67 || directDrawV66 || directDrawV65 || directDrawV64 || directDrawV63 || directDrawV62 || directDrawV58 || directDrawV56 || directDrawV55 || directDrawV51 || directDrawV52 || directDrawV53 || directDrawV54 || directDrawV49 || directDrawV50 || !"com.charoitx".equals(getPackageName())) {
                finish(); return;
            }
            try {
                if (!"reserved".equals(readV76(this).getString("phase"))) { finish(); return; }
                recordV76(this, "preparing", "Preparing only the new v76 private prefix.");
            } catch (Exception failure) { finish(); return; }
            result.setText("Preparing private DirectDraw v76 test… wait for the arrows and FIRE.");
            layout.addView(result);
            setContentView(layout);
            new Thread(() -> {
                String checked = com.charoitegames.core.CharoiteWine29V28FocusedInfProbe.runDirectDrawV76(this, this::launchDirectDrawV76Fixture);
                runOnUiThread(() -> {
                    try {
                        org.json.JSONObject row = readV76(this);
                        row.put("phase", "returned");
                        String safe = checked.replaceAll("/[^\\s'\"]+", "[path]");
                        row.put("detail", safe.substring(0, Math.min(safe.length(), 10000)));
                        writeV76(this, row);
                    } catch (Exception failure) { android.util.Log.w("Wine29Display", "Could not record v76 result", failure); }
                    if (!isDestroyed()) finish();
                });
            }, "Wine29DirectDrawV76").start();
            return;
        }
        if (directDrawV69) {
            if (state != null || window || directDrawV67 || directDrawV66 || directDrawV65 || directDrawV64 || directDrawV63 || directDrawV62 || directDrawV58 || directDrawV56 || directDrawV55 || directDrawV51 || directDrawV52 || directDrawV53 || directDrawV54 || directDrawV49 || directDrawV50 || !"com.charoitx".equals(getPackageName())) {
                finish(); return;
            }
            try {
                if (!"reserved".equals(readV69(this).getString("phase"))) { finish(); return; }
                recordV69(this, "preparing", "Preparing only the new v69 private prefix.");
            } catch (Exception failure) { finish(); return; }
            result.setText(session86>=6 ? "Reopening Crystal Drift · wait for arrows and FIRE…" : session86==5 ? "Preparing alignment patch…" : session86==4 ? "Preparing display retry…" : session86==3 ? "Upgrading Crystal Drift · checking saves…" : session86!=0 ? "Preparing installed Crystal Drift · session "+session86+"…" : "Preparing private DirectDraw v69 test… wait for the arrows and FIRE.");
            layout.addView(result);
            setContentView(layout);
            new Thread(() -> {
                String checked = session86==9
                        ? com.charoitegames.core.CharoiteWine29V28FocusedInfProbe.runLibrary89(this,this::launchDirectDrawV69Fixture)
                        : session86>=7
                        ? com.charoitegames.core.CharoiteWine29V28FocusedInfProbe.runResume88(this,this::launchDirectDrawV69Fixture,session86==8)
                        : session86==6
                        ? com.charoitegames.core.CharoiteWine29V28FocusedInfProbe.runControls87(this,this::launchDirectDrawV69Fixture)
                        : session86==5
                        ? com.charoitegames.core.CharoiteWine29V28FocusedInfProbe.runAlign87(this,this::launchDirectDrawV69Fixture)
                        : session86==4
                        ? com.charoitegames.core.CharoiteWine29V28FocusedInfProbe.runRetry87(this,this::launchDirectDrawV69Fixture)
                        : session86==3
                        ? com.charoitegames.core.CharoiteWine29V28FocusedInfProbe.runUpgrade87(this,this::launchDirectDrawV69Fixture)
                        : session86!=0
                        ? com.charoitegames.core.CharoiteWine29V28FocusedInfProbe.runInstalled86(this,this::launchDirectDrawV69Fixture,session86==2)
                        : com.charoitegames.core.CharoiteWine29V28FocusedInfProbe.runDirectDrawV69(this, this::launchDirectDrawV69Fixture);
                runOnUiThread(() -> {
                    try {
                        org.json.JSONObject row = readV69(this);
                        row.put("phase", "returned");
                        String safe = checked.replaceAll("/[^\\s'\"]+", "[path]");
                        row.put("detail", safe.substring(0, Math.min(safe.length(), 10000)));
                        writeV69(this, row);
                    } catch (Exception failure) { android.util.Log.w("Wine29Display", "Could not record v69 result", failure); }
                    if (!isDestroyed()) finish();
                });
            }, "Wine29DirectDrawV69").start();
            return;
        }
        if (directDrawV67) {
            if (state != null || window || directDrawV66 || directDrawV65 || directDrawV64 || directDrawV63 || directDrawV62 || directDrawV58 || directDrawV56 || directDrawV55 || directDrawV51 || directDrawV52 || directDrawV53 || directDrawV54 || directDrawV49 || directDrawV50 || !"com.charoitx".equals(getPackageName())) {
                finish(); return;
            }
            try {
                if (!"reserved".equals(readV67(this).getString("phase"))) { finish(); return; }
                recordV67(this, "preparing", "Preparing only the new v67 private prefix.");
            } catch (Exception failure) { finish(); return; }
            result.setText("Preparing private DirectDraw v67 test… wait for the arrows and FIRE.");
            layout.addView(result);
            setContentView(layout);
            new Thread(() -> {
                String checked = com.charoitegames.core.CharoiteWine29V28FocusedInfProbe.runDirectDrawV67(this, this::launchDirectDrawV67Fixture);
                runOnUiThread(() -> {
                    try {
                        org.json.JSONObject row = readV67(this);
                        row.put("phase", "returned");
                        String safe = checked.replaceAll("/[^\\s'\"]+", "[path]");
                        row.put("detail", safe.substring(0, Math.min(safe.length(), 10000)));
                        writeV67(this, row);
                    } catch (Exception failure) { android.util.Log.w("Wine29Display", "Could not record v67 result", failure); }
                    if (!isDestroyed()) finish();
                });
            }, "Wine29DirectDrawV67").start();
            return;
        }
        if (directDrawV66) {
            if (state != null || window || directDrawV65 || directDrawV64 || directDrawV63 || directDrawV62 || directDrawV58 || directDrawV56 || directDrawV55 || directDrawV51 || directDrawV52 || directDrawV53 || directDrawV54 || directDrawV49 || directDrawV50 || !"com.charoitx".equals(getPackageName())) {
                finish(); return;
            }
            try {
                if (!"reserved".equals(readV66(this).getString("phase"))) { finish(); return; }
                recordV66(this, "preparing", "Preparing only the new v66 private prefix.");
            } catch (Exception failure) { finish(); return; }
            result.setText("Preparing private DirectDraw v66 test… wait for the arrows and FIRE.");
            layout.addView(result);
            setContentView(layout);
            new Thread(() -> {
                String checked = com.charoitegames.core.CharoiteWine29V28FocusedInfProbe.runDirectDrawV66(this, this::launchDirectDrawV66Fixture);
                runOnUiThread(() -> {
                    try {
                        org.json.JSONObject row = readV66(this);
                        row.put("phase", "returned");
                        String safe = checked.replaceAll("/[^\\s'\"]+", "[path]");
                        row.put("detail", safe.substring(0, Math.min(safe.length(), 10000)));
                        writeV66(this, row);
                    } catch (Exception failure) { android.util.Log.w("Wine29Display", "Could not record v66 result", failure); }
                    if (!isDestroyed()) finish();
                });
            }, "Wine29DirectDrawV66").start();
            return;
        }
        if (directDrawV65) {
            if (state != null || window || directDrawV64 || directDrawV63 || directDrawV62 || directDrawV58 || directDrawV56 || directDrawV55 || directDrawV51 || directDrawV52 || directDrawV53 || directDrawV54 || directDrawV49 || directDrawV50 || !"com.charoitx".equals(getPackageName())) {
                finish(); return;
            }
            try {
                if (!"reserved".equals(readV65(this).getString("phase"))) { finish(); return; }
                recordV65(this, "preparing", "Preparing only the new v65 private prefix.");
            } catch (Exception failure) { finish(); return; }
            result.setText("Preparing private DirectDraw v65 test… wait for the arrows and FIRE.");
            layout.addView(result);
            setContentView(layout);
            new Thread(() -> {
                String checked = com.charoitegames.core.CharoiteWine29V28FocusedInfProbe.runDirectDrawV65(this, this::launchDirectDrawV65Fixture);
                runOnUiThread(() -> {
                    try {
                        org.json.JSONObject row = readV65(this);
                        row.put("phase", "returned");
                        String safe = checked.replaceAll("/[^\\s'\"]+", "[path]");
                        row.put("detail", safe.substring(0, Math.min(safe.length(), 10000)));
                        writeV65(this, row);
                    } catch (Exception failure) { android.util.Log.w("Wine29Display", "Could not record v65 result", failure); }
                    if (!isDestroyed()) finish();
                });
            }, "Wine29DirectDrawV65").start();
            return;
        }
        if (directDrawV64) {
            if (state != null || window || directDrawV63 || directDrawV62 || directDrawV58 || directDrawV56 || directDrawV55 || directDrawV51 || directDrawV52 || directDrawV53 || directDrawV54 || directDrawV49 || directDrawV50 || !"com.charoitx".equals(getPackageName())) {
                finish(); return;
            }
            try {
                if (!"reserved".equals(readV64(this).getString("phase"))) { finish(); return; }
                recordV64(this, "preparing", "Preparing only the new v64 private prefix.");
            } catch (Exception failure) { finish(); return; }
            result.setText("Preparing private DirectDraw v64 test… hold ACTION first, then follow the prompts.");
            layout.addView(result);
            setContentView(layout);
            new Thread(() -> {
                String checked = com.charoitegames.core.CharoiteWine29V28FocusedInfProbe.runDirectDrawV64(this, this::launchDirectDrawV64Fixture);
                runOnUiThread(() -> {
                    try {
                        org.json.JSONObject row = readV64(this);
                        row.put("phase", "returned");
                        String safe = checked.replaceAll("/[^\\s'\"]+", "[path]");
                        row.put("detail", safe.substring(0, Math.min(safe.length(), 10000)));
                        writeV64(this, row);
                    } catch (Exception failure) { android.util.Log.w("Wine29Display", "Could not record v64 result", failure); }
                    if (!isDestroyed()) finish();
                });
            }, "Wine29DirectDrawV64").start();
            return;
        }
        if (directDrawV63) {
            if (state != null || window || directDrawV62 || directDrawV58 || directDrawV56 || directDrawV55 || directDrawV51 || directDrawV52 || directDrawV53 || directDrawV54 || directDrawV49 || directDrawV50 || !"com.charoitx".equals(getPackageName())) {
                finish(); return;
            }
            try {
                if (!"reserved".equals(readV63(this).getString("phase"))) { finish(); return; }
                recordV63(this, "preparing", "Preparing only the new v63 private prefix.");
            } catch (Exception failure) { finish(); return; }
            result.setText("Preparing private DirectDraw v63 test… wait for RIGHT and ACTION.");
            layout.addView(result);
            setContentView(layout);
            new Thread(() -> {
                String checked = com.charoitegames.core.CharoiteWine29V28FocusedInfProbe.runDirectDrawV63(this, this::launchDirectDrawV63Fixture);
                runOnUiThread(() -> {
                    try {
                        org.json.JSONObject row = readV63(this);
                        row.put("phase", "returned");
                        String safe = checked.replaceAll("/[^\\s'\"]+", "[path]");
                        row.put("detail", safe.substring(0, Math.min(safe.length(), 10000)));
                        writeV63(this, row);
                    } catch (Exception failure) { android.util.Log.w("Wine29Display", "Could not record v63 result", failure); }
                    if (!isDestroyed()) finish();
                });
            }, "Wine29DirectDrawV63").start();
            return;
        }
        if (directDrawV62) {
            if (state != null || window || directDrawV58 || directDrawV56 || directDrawV55 || directDrawV51 || directDrawV52 || directDrawV53 || directDrawV54 || directDrawV49 || directDrawV50 || !"com.charoitx".equals(getPackageName())) {
                finish(); return;
            }
            try {
                if (!"reserved".equals(readV62(this).getString("phase"))) { finish(); return; }
                recordV62(this, "preparing", "Preparing only the new v62 private prefix.");
            } catch (Exception failure) { finish(); return; }
            result.setText("Preparing private DirectDraw v62 test… follow the instructions below the diamond.");
            layout.addView(result);
            setContentView(layout);
            new Thread(() -> {
                String checked = com.charoitegames.core.CharoiteWine29V28FocusedInfProbe.runDirectDrawV62(this, this::launchDirectDrawV62Fixture);
                runOnUiThread(() -> {
                    try {
                        org.json.JSONObject row = readV62(this);
                        row.put("phase", "returned");
                        String safe = checked.replaceAll("/[^\\s'\"]+", "[path]");
                        row.put("detail", safe.substring(0, Math.min(safe.length(), 10000)));
                        writeV62(this, row);
                    } catch (Exception failure) { android.util.Log.w("Wine29Display", "Could not record v62 result", failure); }
                    if (!isDestroyed()) finish();
                });
            }, "Wine29DirectDrawV62").start();
            return;
        }
        if (directDrawV58) {
            if (state != null || window || directDrawV56 || directDrawV55 || directDrawV51 || directDrawV52 || directDrawV53 || directDrawV54 || directDrawV49 || directDrawV50 || !"com.charoitx".equals(getPackageName())) {
                finish(); return;
            }
            try {
                if (!"reserved".equals(readV58(this).getString("phase"))) { finish(); return; }
                recordV58(this, "preparing", "Preparing only the new v58 private prefix.");
            } catch (Exception failure) { finish(); return; }
            result.setText("Preparing private DirectDraw v58 test… wait for the white circle, then tap right and left.");
            layout.addView(result);
            setContentView(layout);
            new Thread(() -> {
                String checked = com.charoitegames.core.CharoiteWine29V28FocusedInfProbe.runDirectDrawV58(this, this::launchDirectDrawV58Fixture);
                runOnUiThread(() -> {
                    try {
                        org.json.JSONObject row = readV58(this);
                        row.put("phase", "returned");
                        String safe = checked.replaceAll("/[^\\s'\"]+", "[path]");
                        row.put("detail", safe.substring(0, Math.min(safe.length(), 10000)));
                        writeV58(this, row);
                    } catch (Exception failure) { android.util.Log.w("Wine29Display", "Could not record v58 result", failure); }
                    if (!isDestroyed()) finish();
                });
            }, "Wine29DirectDrawV58").start();
            return;
        }
        if (directDrawV56) {
            if (state != null || window || directDrawV55 || directDrawV51 || directDrawV52 || directDrawV53 || directDrawV54 || directDrawV49 || directDrawV50 || !"com.charoitx".equals(getPackageName())) {
                finish(); return;
            }
            try {
                if (!"reserved".equals(readV56(this).getString("phase"))) { finish(); return; }
                recordV56(this, "preparing", "Preparing only the new v56 private prefix.");
            } catch (Exception failure) { finish(); return; }
            result.setText("Preparing private DirectDraw v56 test… no taps needed.");
            layout.addView(result);
            setContentView(layout);
            new Thread(() -> {
                String checked = com.charoitegames.core.CharoiteWine29V28FocusedInfProbe.runDirectDrawV56(this, this::launchDirectDrawV56Fixture);
                runOnUiThread(() -> {
                    try {
                        org.json.JSONObject row = readV56(this);
                        row.put("phase", "returned");
                        String safe = checked.replaceAll("/[^\\s'\"]+", "[path]");
                        row.put("detail", safe.substring(0, Math.min(safe.length(), 10000)));
                        writeV56(this, row);
                    } catch (Exception failure) { android.util.Log.w("Wine29Display", "Could not record v56 result", failure); }
                    if (!isDestroyed()) finish();
                });
            }, "Wine29DirectDrawV56").start();
            return;
        }
        if (directDrawV55) {
            if (state != null || window || directDrawV51 || directDrawV52 || directDrawV53 || directDrawV54 || directDrawV49 || directDrawV50 || !"com.charoitx".equals(getPackageName())) {
                finish(); return;
            }
            try {
                if (!"reserved".equals(readV55(this).getString("phase"))) { finish(); return; }
                recordV55(this, "preparing", "Preparing only the new v55 private prefix.");
            } catch (Exception failure) { finish(); return; }
            result.setText("Preparing private DirectDraw v55 test… no taps needed.");
            layout.addView(result);
            setContentView(layout);
            new Thread(() -> {
                String checked = com.charoitegames.core.CharoiteWine29V28FocusedInfProbe.runDirectDrawV55(this, this::launchDirectDrawV55Fixture);
                runOnUiThread(() -> {
                    try {
                        org.json.JSONObject row = readV55(this);
                        row.put("phase", "returned");
                        String safe = checked.replaceAll("/[^\\s'\"]+", "[path]");
                        row.put("detail", safe.substring(0, Math.min(safe.length(), 10000)));
                        writeV55(this, row);
                    } catch (Exception failure) { android.util.Log.w("Wine29Display", "Could not record v55 result", failure); }
                    if (!isDestroyed()) finish();
                });
            }, "Wine29DirectDrawV55").start();
            return;
        }
        if (directDrawV54) {
            if (state != null || window || directDrawV53 || directDrawV49 || directDrawV50 || directDrawV51 || directDrawV52 || !"com.charoitx".equals(getPackageName())) {
                finish(); return;
            }
            try {
                if (!"reserved".equals(readDirectDrawV54Checkpoint(this).getString("phase"))) {
                    finish(); return;
                }
                recordDirectDrawV54(this, "preparing", "Preparing only the new v54 private prefix.");
            } catch (Exception failure) { finish(); return; }
            result.setText("Preparing private DirectDraw v54 test… no taps needed.");
            layout.addView(result);
            setContentView(layout);
            new Thread(() -> {
                String checked = com.charoitegames.core.CharoiteWine29V28FocusedInfProbe.runDirectDrawV54(this, this::launchDirectDrawV54Fixture);
                try { recordDirectDrawV54(this, "returned", checked); }
                catch (Exception failure) { android.util.Log.w("Wine29Display", "Could not record v54 result", failure); }
                runOnUiThread(() -> { if (!isDestroyed()) finish(); });
            }, "Wine29DirectDrawV54").start();
            return;
        }
        if (directDrawV53) {
            if (state != null || window || directDrawV49 || directDrawV50 || directDrawV51 || directDrawV52 || !"com.charoitx".equals(getPackageName())) {
                finish(); return;
            }
            try {
                if (!"reserved".equals(readDirectDrawV53Checkpoint(this).getString("phase"))) {
                    finish(); return;
                }
                recordDirectDrawV53(this, "preparing", "Preparing only the new v53 private prefix.");
            } catch (Exception failure) { finish(); return; }
            result.setText("Preparing private DirectDraw v53 test… no taps needed.");
            layout.addView(result);
            setContentView(layout);
            new Thread(() -> {
                String checked = com.charoitegames.core.CharoiteWine29V28FocusedInfProbe.runDirectDrawV53(this, this::launchDirectDrawV53Fixture);
                try { recordDirectDrawV53(this, "returned", checked); }
                catch (Exception failure) { android.util.Log.w("Wine29Display", "Could not record v53 result", failure); }
                runOnUiThread(() -> { if (!isDestroyed()) finish(); });
            }, "Wine29DirectDrawV53").start();
            return;
        }
        if (directDrawV52) {
            if (state != null || window || directDrawV49 || directDrawV50 || directDrawV51 || !"com.charoitx".equals(getPackageName())) {
                finish(); return;
            }
            try {
                if (!"reserved".equals(readDirectDrawV52Checkpoint(this).getString("phase"))) {
                    finish(); return;
                }
                recordDirectDrawV52(this, "preparing", "Preparing only the new v52 private prefix.");
            } catch (Exception failure) { finish(); return; }
            result.setText("Preparing private DirectDraw v52 test… no taps needed.");
            layout.addView(result);
            setContentView(layout);
            new Thread(() -> {
                String checked = com.charoitegames.core.CharoiteWine29V28FocusedInfProbe.runDirectDrawV52(this, this::launchDirectDrawV52Fixture);
                try { recordDirectDrawV52(this, "returned", checked); }
                catch (Exception failure) { android.util.Log.w("Wine29Display", "Could not record v52 result", failure); }
                runOnUiThread(() -> { if (!isDestroyed()) finish(); });
            }, "Wine29DirectDrawV52").start();
            return;
        }
        if (directDrawV51) {
            if (state != null || window || directDrawV49 || directDrawV50 || !"com.charoitx".equals(getPackageName())) {
                finish(); return;
            }
            try {
                if (!"reserved".equals(readV51(this).getString("phase"))) { finish(); return; }
                recordV51(this, "preparing", "Preparing only the new v51 private prefix.");
            } catch (Exception failure) { finish(); return; }
            result.setText("Preparing private DirectDraw v51 test… no taps needed.");
            layout.addView(result);
            setContentView(layout);
            new Thread(() -> {
                String checked = com.charoitegames.core.CharoiteWine29V28FocusedInfProbe.runDirectDrawV51(this, this::launchDirectDrawV51Fixture);
                runOnUiThread(() -> {
                    try {
                        org.json.JSONObject row = readV51(this);
                        row.put("phase", "returned");
                        String safe = checked.replaceAll("/[^\\s'\"]+", "[path]");
                        row.put("detail", safe.substring(0, Math.min(safe.length(), 10000)));
                        writeV51(this, row);
                    } catch (Exception failure) { android.util.Log.w("Wine29Display", "Could not record v51 result", failure); }
                    if (!isDestroyed()) finish();
                });
            }, "Wine29DirectDrawV51").start();
            return;
        }
        if (directDrawV50) {
            if (state != null || window || directDrawV49 || !"com.charoitx".equals(getPackageName())) {
                finish(); return;
            }
            try {
                if (!"reserved".equals(readV50(this).getString("phase"))) { finish(); return; }
                recordV50(this, "preparing", "Preparing only the new v50 private prefix.");
            } catch (Exception failure) { finish(); return; }
            result.setText("Preparing private DirectDraw v50 test… no taps needed.");
            layout.addView(result);
            setContentView(layout);
            new Thread(() -> {
                String checked = com.charoitegames.core.CharoiteWine29V28FocusedInfProbe.runDirectDrawV50(this, this::launchDirectDrawV50Fixture);
                runOnUiThread(() -> {
                    try {
                        org.json.JSONObject row = readV50(this);
                        row.put("phase", "returned");
                        String safe = checked.replaceAll("/[^\\s'\"]+", "[path]");
                        row.put("detail", safe.substring(0, Math.min(safe.length(), 10000)));
                        writeV50(this, row);
                    } catch (Exception failure) { android.util.Log.w("Wine29Display", "Could not record v50 result", failure); }
                    if (!isDestroyed()) finish();
                });
            }, "Wine29DirectDrawV50").start();
            return;
        }
        if (directDrawV49) {
            if (state != null || window || !"com.charoitx".equals(getPackageName())) {
                finish(); return;
            }
            try {
                if (!"reserved".equals(readDirectDrawCheckpoint(this).getString("phase"))) {
                    finish(); return;
                }
                recordDirectDraw(this, "preparing", "Preparing only the new v49 private prefix.");
            } catch (Exception failure) { finish(); return; }
            result.setText("Preparing private DirectDraw v49 test… no taps needed.");
            layout.addView(result);
            setContentView(layout);
            new Thread(() -> {
                String checked = com.charoitegames.core.CharoiteWine29V28FocusedInfProbe.runDirectDrawV49(this, this::launchDirectDrawFixture);
                try { recordDirectDraw(this, "returned", checked); }
                catch (Exception failure) { android.util.Log.w("Wine29Display", "Could not record v49 result", failure); }
                runOnUiThread(() -> { if (!isDestroyed()) finish(); });
            }, "Wine29DirectDrawV49").start();
            return;
        }
        if (window && state != null) {
            // Android may recreate the crashed Activity. Keep the original checkpoint.
            finish();
            return;
        }
        result.setText(window ? "Preparing the private Wine29 window test…" : "Checking Wine29 display libraries…");
        layout.addView(result);
        Button done = new Button(this);
        done.setText("Return to Charoite Portal");
        done.setOnClickListener(view -> finish());
        layout.addView(done);
        setContentView(layout);

        new Thread(() -> {
            String checked = window
                    ? com.charoitegames.core.CharoiteWine29V28FocusedInfProbe.runX64Window(this, this::launchFixture)
                    : checkLibraries();
            try {
                record(this, checked);
            } catch (IOException failure) {
                android.util.Log.w("Wine29Display", "Could not save display result", failure);
            }
            String report = checked;
            runOnUiThread(() -> {
                if (!isDestroyed()) result.setText(report);
            });
        }, "Wine29DisplayLibraries").start();
    }

    private void launchDirectDrawV50Fixture(File host, String[] command, String[] environment) throws Exception {
        for (String library : new String[] {"ntdll.so", "win32u.so", "wineandroid.so"}) {
            recordV50(this, "loading", "Loading v50 display host " + library);
            System.load(new File(host, "aarch64-unix/" + library).getAbsolutePath());
        }
        recordV50(this, "fixture", "Starting x64 primary fixture; renderer=no3d; expected status 99.");
        android.os.Handler timeout = new android.os.Handler(android.os.Looper.getMainLooper());
        Runnable stop = () -> android.os.Process.killProcess(android.os.Process.myPid());
        timeout.postDelayed(stop, 95000);
        try { wine_init(command, environment); }
        finally { timeout.removeCallbacks(stop); }
        throw new IOException("Wine returned without isolated exit.");
    }

    private void launchDirectDrawV51Fixture(File host, String[] command, String[] environment) throws Exception {
        for (String library : new String[] {"ntdll.so", "win32u.so", "wineandroid.so"}) {
            recordV51(this, "loading", "Loading v51 display host " + library);
            System.load(new File(host, "aarch64-unix/" + library).getAbsolutePath());
        }
        recordV51(this, "fixture", "Starting x64 sprite fixture; renderer=no3d; expected status 111.");
        android.os.Handler timeout = new android.os.Handler(android.os.Looper.getMainLooper());
        Runnable stop = () -> android.os.Process.killProcess(android.os.Process.myPid());
        timeout.postDelayed(stop, 95000);
        try { wine_init(command, environment); }
        finally { timeout.removeCallbacks(stop); }
        throw new IOException("Wine returned without isolated exit.");
    }

    private void launchWaveOutV68Fixture(File host, String[] command, String[] environment) throws Exception {
        for (String library : new String[] {"ntdll.so", "win32u.so", "wineandroid.so"}) {
            recordV68(this, "loading", "Loading v68 display host " + library);
            System.load(new File(host, "aarch64-unix/" + library).getAbsolutePath());
        }
        recordV68(this, "fixture", "Starting x64 waveOut, 48 kHz stereo, expected status 180.");
        android.os.Handler timeout = new android.os.Handler(android.os.Looper.getMainLooper());
        Runnable stop = () -> android.os.Process.killProcess(android.os.Process.myPid());
        timeout.postDelayed(stop, 30000);
        try { wine_init(command, environment); }
        finally { timeout.removeCallbacks(stop); }
        throw new IOException("Wine returned without isolated exit.");
    }

    private void launchDirectDrawV76Fixture(File host, String[] command, String[] environment) throws Exception {
        for (String library : new String[] {"ntdll.so", "win32u.so", "wineandroid.so"}) {
            recordV76(this, "loading", "Loading v76 display host " + library);
            System.load(new File(host, "aarch64-unix/" + library).getAbsolutePath());
        }
        recordV76(this, "fixture", "Starting x64 Crystal Drift double recovery, 48 kHz stereo, six buffers, expected status 254.");
        android.os.Handler timeout = new android.os.Handler(android.os.Looper.getMainLooper());
        Runnable stop = () -> android.os.Process.killProcess(android.os.Process.myPid());
        timeout.postDelayed(stop, 155000);
        try { wine_init(command, environment); }
        finally { timeout.removeCallbacks(stop); }
        throw new IOException("Wine returned without isolated exit.");
    }
    private void launchDirectDrawV69Fixture(File host, String[] command, String[] environment) throws Exception {
        for (String library : new String[] {"ntdll.so", "win32u.so", "wineandroid.so"}) {
            recordV69(this, "loading", "Loading v69 display host " + library);
            System.load(new File(host, "aarch64-unix/" + library).getAbsolutePath());
        }
        recordV69(this, "fixture", "Starting x64 Crystal Drift waveOut stream, 48 kHz stereo, six buffers, expected status 253.");
        android.os.Handler timeout = new android.os.Handler(android.os.Looper.getMainLooper());
        // A healthy Library game has no duration limit. Keep the isolated
        // host watchdog for missing frames, stalled shutdown and legacy tests.
        Runnable stop = new Runnable() {
            private int previousFrames;
            @Override public void run() {
                if (session86==9 && keysFrames>previousFrames &&
                        pad87 && !isDestroyed()) {
                    previousFrames=keysFrames;
                    timeout.postDelayed(this,30000);
                    return;
                }
                android.os.Process.killProcess(android.os.Process.myPid());
            }
        };
        timeout.postDelayed(stop, 135000);
        try { wine_init(command, environment); }
        finally { timeout.removeCallbacks(stop); }
        throw new IOException("Wine returned without isolated exit.");
    }

    private void launchDirectDrawV67Fixture(File host, String[] command, String[] environment) throws Exception {
        for (String library : new String[] {"ntdll.so", "win32u.so", "wineandroid.so"}) {
            recordV67(this, "loading", "Loading v67 display host " + library);
            System.load(new File(host, "aarch64-unix/" + library).getAbsolutePath());
        }
        recordV67(this, "fixture", "Starting x64 Crystal Drift Audio fixture; renderer=no3d; expected status 250.");
        android.os.Handler timeout = new android.os.Handler(android.os.Looper.getMainLooper());
        Runnable stop = () -> android.os.Process.killProcess(android.os.Process.myPid());
        timeout.postDelayed(stop, 135000);
        try { wine_init(command, environment); }
        finally { timeout.removeCallbacks(stop); }
        throw new IOException("Wine returned without isolated exit.");
    }

    private void launchDirectDrawV66Fixture(File host, String[] command, String[] environment) throws Exception {
        for (String library : new String[] {"ntdll.so", "win32u.so", "wineandroid.so"}) {
            recordV66(this, "loading", "Loading v66 display host " + library);
            System.load(new File(host, "aarch64-unix/" + library).getAbsolutePath());
        }
        recordV66(this, "fixture", "Starting x64 Crystal Drift Endurance fixture; renderer=no3d; expected status 240.");
        android.os.Handler timeout = new android.os.Handler(android.os.Looper.getMainLooper());
        Runnable stop = () -> android.os.Process.killProcess(android.os.Process.myPid());
        timeout.postDelayed(stop, 185000);
        try { wine_init(command, environment); }
        finally { timeout.removeCallbacks(stop); }
        throw new IOException("Wine returned without isolated exit.");
    }

    private void launchDirectDrawV65Fixture(File host, String[] command, String[] environment) throws Exception {
        for (String library : new String[] {"ntdll.so", "win32u.so", "wineandroid.so"}) {
            recordV65(this, "loading", "Loading v65 display host " + library);
            System.load(new File(host, "aarch64-unix/" + library).getAbsolutePath());
        }
        recordV65(this, "fixture", "Starting x64 Crystal Drift fixture; renderer=no3d; expected status 230.");
        android.os.Handler timeout = new android.os.Handler(android.os.Looper.getMainLooper());
        Runnable stop = () -> android.os.Process.killProcess(android.os.Process.myPid());
        timeout.postDelayed(stop, 95000);
        try { wine_init(command, environment); }
        finally { timeout.removeCallbacks(stop); }
        throw new IOException("Wine returned without isolated exit.");
    }

    private void launchDirectDrawV64Fixture(File host, String[] command, String[] environment) throws Exception {
        for (String library : new String[] {"ntdll.so", "win32u.so", "wineandroid.so"}) {
            recordV64(this, "loading", "Loading v64 display host " + library);
            System.load(new File(host, "aarch64-unix/" + library).getAbsolutePath());
        }
        recordV64(this, "fixture", "Starting x64 direction switch fixture; renderer=no3d; expected status 220.");
        android.os.Handler timeout = new android.os.Handler(android.os.Looper.getMainLooper());
        Runnable stop = () -> android.os.Process.killProcess(android.os.Process.myPid());
        timeout.postDelayed(stop, 95000);
        try { wine_init(command, environment); }
        finally { timeout.removeCallbacks(stop); }
        throw new IOException("Wine returned without isolated exit.");
    }

    private void launchDirectDrawV63Fixture(File host, String[] command, String[] environment) throws Exception {
        for (String library : new String[] {"ntdll.so", "win32u.so", "wineandroid.so"}) {
            recordV63(this, "loading", "Loading v63 display host " + library);
            System.load(new File(host, "aarch64-unix/" + library).getAbsolutePath());
        }
        recordV63(this, "fixture", "Starting x64 two-key fixture; renderer=no3d; expected status 210.");
        android.os.Handler timeout = new android.os.Handler(android.os.Looper.getMainLooper());
        Runnable stop = () -> android.os.Process.killProcess(android.os.Process.myPid());
        timeout.postDelayed(stop, 95000);
        try { wine_init(command, environment); }
        finally { timeout.removeCallbacks(stop); }
        throw new IOException("Wine returned without isolated exit.");
    }

    private void launchDirectDrawV62Fixture(File host, String[] command, String[] environment) throws Exception {
        for (String library : new String[] {"ntdll.so", "win32u.so", "wineandroid.so"}) {
            recordV62(this, "loading", "Loading v62 display host " + library);
            System.load(new File(host, "aarch64-unix/" + library).getAbsolutePath());
        }
        recordV62(this, "fixture", "Starting x64 captured drag fixture; renderer=no3d; expected status 200.");
        android.os.Handler timeout = new android.os.Handler(android.os.Looper.getMainLooper());
        Runnable stop = () -> android.os.Process.killProcess(android.os.Process.myPid());
        timeout.postDelayed(stop, 95000);
        try { wine_init(command, environment); }
        finally { timeout.removeCallbacks(stop); }
        throw new IOException("Wine returned without isolated exit.");
    }

    private void launchDirectDrawV58Fixture(File host, String[] command, String[] environment) throws Exception {
        for (String library : new String[] {"ntdll.so", "win32u.so", "wineandroid.so"}) {
            recordV58(this, "loading", "Loading v58 display host " + library);
            System.load(new File(host, "aarch64-unix/" + library).getAbsolutePath());
        }
        recordV58(this, "fixture", "Starting x64 interactive touch fixture; renderer=no3d; expected status 190.");
        android.os.Handler timeout = new android.os.Handler(android.os.Looper.getMainLooper());
        Runnable stop = () -> android.os.Process.killProcess(android.os.Process.myPid());
        timeout.postDelayed(stop, 95000);
        try { wine_init(command, environment); }
        finally { timeout.removeCallbacks(stop); }
        throw new IOException("Wine returned without isolated exit.");
    }

    private void launchDirectDrawV56Fixture(File host, String[] command, String[] environment) throws Exception {
        for (String library : new String[] {"ntdll.so", "win32u.so", "wineandroid.so"}) {
            recordV56(this, "loading", "Loading v56 display host " + library);
            System.load(new File(host, "aarch64-unix/" + library).getAbsolutePath());
        }
        recordV56(this, "fixture", "Starting x64 indexed motion fixture; renderer=no3d; expected status 170.");
        android.os.Handler timeout = new android.os.Handler(android.os.Looper.getMainLooper());
        Runnable stop = () -> android.os.Process.killProcess(android.os.Process.myPid());
        timeout.postDelayed(stop, 95000);
        try { wine_init(command, environment); }
        finally { timeout.removeCallbacks(stop); }
        throw new IOException("Wine returned without isolated exit.");
    }

    private void launchDirectDrawV55Fixture(File host, String[] command, String[] environment) throws Exception {
        for (String library : new String[] {"ntdll.so", "win32u.so", "wineandroid.so"}) {
            recordV55(this, "loading", "Loading v55 display host " + library);
            System.load(new File(host, "aarch64-unix/" + library).getAbsolutePath());
        }
        recordV55(this, "fixture", "Starting x64 palette presentation fixture; renderer=no3d; expected status 160.");
        android.os.Handler timeout = new android.os.Handler(android.os.Looper.getMainLooper());
        Runnable stop = () -> android.os.Process.killProcess(android.os.Process.myPid());
        timeout.postDelayed(stop, 95000);
        try { wine_init(command, environment); }
        finally { timeout.removeCallbacks(stop); }
        throw new IOException("Wine returned without isolated exit.");
    }

    private void launchDirectDrawFixture(File host, String[] command, String[] environment) throws Exception {
        for (String library : new String[] {"ntdll.so", "win32u.so", "wineandroid.so"}) {
            recordDirectDraw(this, "loading", "Loading v49 display host " + library);
            System.load(new File(host, "aarch64-unix/" + library).getAbsolutePath());
        }
        // Wine resolves its opengl32 Unix companion when the actual builtin is loaded.
        recordDirectDraw(this, "fixture", "Starting x64 offscreen fixture; renderer=no3d; expected status 88.");
        android.os.Handler timeout = new android.os.Handler(android.os.Looper.getMainLooper());
        Runnable stop = () -> android.os.Process.killProcess(android.os.Process.myPid());
        timeout.postDelayed(stop, 95000);
        try { wine_init(command, environment); }
        finally { timeout.removeCallbacks(stop); }
        throw new IOException("Wine returned without isolated exit.");
    }

    private void launchDirectDrawV52Fixture(File host, String[] command, String[] environment) throws Exception {
        for (String library : new String[] {"ntdll.so", "win32u.so", "wineandroid.so"}) {
            recordDirectDrawV52(this, "loading", "Loading v52 display host " + library);
            System.load(new File(host, "aarch64-unix/" + library).getAbsolutePath());
        }
        // Wine resolves its opengl32 Unix companion when the actual builtin is loaded.
        recordDirectDrawV52(this, "fixture", "Starting x64 indexed palette fixture; renderer=no3d; expected status 130.");
        android.os.Handler timeout = new android.os.Handler(android.os.Looper.getMainLooper());
        Runnable stop = () -> android.os.Process.killProcess(android.os.Process.myPid());
        timeout.postDelayed(stop, 95000);
        try { wine_init(command, environment); }
        finally { timeout.removeCallbacks(stop); }
        throw new IOException("Wine returned without isolated exit.");
    }

    private void launchDirectDrawV54Fixture(File host, String[] command, String[] environment) throws Exception {
        for (String library : new String[] {"ntdll.so", "win32u.so", "wineandroid.so"}) {
            recordDirectDrawV54(this, "loading", "Loading v54 display host " + library);
            System.load(new File(host, "aarch64-unix/" + library).getAbsolutePath());
        }
        // Wine resolves its opengl32 Unix companion when the actual builtin is loaded.
        recordDirectDrawV54(this, "fixture", "Starting x64 indexed-to-RGB conversion fixture; renderer=no3d; expected status 150.");
        android.os.Handler timeout = new android.os.Handler(android.os.Looper.getMainLooper());
        Runnable stop = () -> android.os.Process.killProcess(android.os.Process.myPid());
        timeout.postDelayed(stop, 95000);
        try { wine_init(command, environment); }
        finally { timeout.removeCallbacks(stop); }
        throw new IOException("Wine returned without isolated exit.");
    }

    private void launchDirectDrawV53Fixture(File host, String[] command, String[] environment) throws Exception {
        for (String library : new String[] {"ntdll.so", "win32u.so", "wineandroid.so"}) {
            recordDirectDrawV53(this, "loading", "Loading v53 display host " + library);
            System.load(new File(host, "aarch64-unix/" + library).getAbsolutePath());
        }
        // Wine resolves its opengl32 Unix companion when the actual builtin is loaded.
        recordDirectDrawV53(this, "fixture", "Starting x64 indexed-to-RGB conversion fixture; renderer=no3d; expected status 150.");
        android.os.Handler timeout = new android.os.Handler(android.os.Looper.getMainLooper());
        Runnable stop = () -> android.os.Process.killProcess(android.os.Process.myPid());
        timeout.postDelayed(stop, 95000);
        try { wine_init(command, environment); }
        finally { timeout.removeCallbacks(stop); }
        throw new IOException("Wine returned without isolated exit.");
    }

    private void launchFixture(File host, String[] command, String[] environment) throws IOException {
        for (String library : new String[] {"ntdll.so", "win32u.so", "wineandroid.so"}) {
            record(this, "Interrupted while loading window-test " + library + ".");
            System.load(new File(host, "aarch64-unix/" + library).getAbsolutePath());
        }
        record(this, "Interrupted while running the x64 window fixture.");
        android.os.Handler timeout = new android.os.Handler(android.os.Looper.getMainLooper());
        Runnable stop = () -> android.os.Process.killProcess(android.os.Process.myPid());
        timeout.postDelayed(stop, 95000);
        try {
            wine_init(command, environment);
        } finally {
            timeout.removeCallbacks(stop);
        }
        throw new IOException("Wine returned to Java before the test process exited.");
    }

    private String checkLibraries() {
        String[] libraries = {"ntdll.so", "win32u.so", "wineandroid.so"};
        File directory = null;
        String current = "staging";
        try {
            record(this, "Interrupted while preparing the Wine29 display libraries.");
            directory = Files.createTempDirectory(getCacheDir().toPath(), "wine29-display-").toFile();
            for (String library : libraries) {
                current = library;
                File file = new File(directory, library);
                try (InputStream asset = getAssets().open("wine29-java-host/" + library)) {
                    Files.copy(asset, file.toPath());
                }
                record(this, "Interrupted while loading " + library + ".");
                System.load(file.getAbsolutePath());
                record(this, "Interrupted after loading " + library + ".");
            }
            return "PASS — Android loaded all three Wine29 display libraries.";
        } catch (IOException | LinkageError failure) {
            return "FAIL — " + current + " — " + failure.getMessage();
        } finally {
            if (directory != null) {
                for (String library : libraries) new File(directory, library).delete();
                directory.delete();
            }
        }
    }
}


