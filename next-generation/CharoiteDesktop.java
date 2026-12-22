package com.winlator;

import android.app.Activity;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.*;
import android.widget.*;

/** A single workspace window within Portal. No Android task or display operations. */
final class CharoiteDesktop {
    static final class Bounds {
        int x,y,w,h;
        boolean maximized;
        static int clamp(int n,int low,int high){return Math.max(low,Math.min(n,high));}
        void fit(int width,int height,int minW,int minH,int idealW,int idealH) {
            if(width<=0 || height<=0)return;
            if(w==0) {
                w=Math.min(idealW,Math.max(minW,width*77/100));
                h=Math.min(idealH,Math.max(minH,height*83/100));
                x=(width-w)/2; y=(height-h)/2;
            }
            w=clamp(w,Math.min(minW,width),width);
            h=clamp(h,Math.min(minH,height),height);
            x=clamp(x,0,width-w); y=clamp(y,0,height-h);
        }
    }
    private final Activity a;
    private final FrameLayout host;
    private final ScrollView scroll;
    private final LinearLayout panel,body,nav;
    private final ScrollView rail;
    private final TextView title,zoom,grip,task;
    private final Bounds box=new Bounds();
    private final boolean dark;
    private final String[] names={"Desktop","Display","Environments","Files","Game engine","Updates","Diagnostics"};
    private final String[] symbols={"✦","▣","◇","▤","⚙","↓","≡"};
    private final TextView[] links=new TextView[names.length];
    private final View[] pages=new View[names.length];
    private int category;
    private boolean compact;

    private int d(int n){return Math.round(n*a.getResources().getDisplayMetrics().density);}
    private GradientDrawable shape(int color,int radius,int edge){
        GradientDrawable g=new GradientDrawable();
        g.setColor(color);g.setCornerRadius(d(radius));if(edge!=0)g.setStroke(d(1),edge);
        return g;
    }
    private TextView text(String label,int size,int color,boolean bold) {
        TextView t=new TextView(a);
        t.setText(label);t.setTextSize(size);t.setTextColor(color);
        if(bold)t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setGravity(Gravity.CENTER_VERTICAL);t.setSingleLine();
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        return t;
    }
    private TextView tool(String glyph,String hint,Runnable command) {
        TextView t=text(glyph,19,0xfff5efff,false);
        t.setGravity(Gravity.CENTER);t.setContentDescription(hint);
        t.setFocusable(true);
        t.setOnClickListener(v->command.run());
        t.setOnHoverListener((v,e)->{
            v.setBackgroundColor(e.getAction()==MotionEvent.ACTION_HOVER_EXIT?0:
                    "Close".equals(hint)?0xffb6355d:0x38dbc5ff);
            return false;
        });
        return t;
    }

    CharoiteDesktop(Activity a,FrameLayout host,ScrollView scroll,TextView task,boolean dark,Runnable minimize,Runnable reopen,Runnable close) {
        this.a=a;this.host=host;this.scroll=scroll;this.dark=dark;this.task=task;
        panel=new LinearLayout(a);panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackground(shape(0xf01c142f,14,0x998f76bf));panel.setClipToOutline(true);
        panel.setElevation(d(14));panel.setClickable(true);
        LinearLayout caption=new LinearLayout(a);
        caption.setBackgroundColor(0xee302047);
        title=text("",15,0xfffaf5ff,true);
        title.setPadding(d(16),0,d(6),0);
        caption.addView(title,new LinearLayout.LayoutParams(0,-1,1));
        caption.addView(tool("—","Minimize",minimize),d(44),-1);
        zoom=tool("□","Maximize",()->{box.maximized=!box.maximized;layout();});
        caption.addView(zoom,d(44),-1);
        caption.addView(tool("×","Close",close),d(44),-1);
        panel.addView(caption,-1,d(44));
        body=new LinearLayout(a);
        rail=new ScrollView(a);nav=new LinearLayout(a);nav.setOrientation(LinearLayout.VERTICAL);
        nav.setPadding(d(8),d(13),d(8),d(8));rail.addView(nav);
        body.addView(rail,d(194),-1);
        for(int i=0;i<names.length;i++){
            final int n=i;
            TextView item=links[i]=text("",14,0xffeee5ff,false);
            item.setContentDescription(names[i]);item.setFocusable(true);
            item.setOnClickListener(v->select(n));
            item.setOnHoverListener((v,e)->{
                if(n!=category)v.setBackground(shape(e.getAction()==MotionEvent.ACTION_HOVER_EXIT?0:0x26ccafff,8,0));
                return false;
            });
            nav.addView(item,-1,d(44));
        }
        body.addView(scroll,new LinearLayout.LayoutParams(0,-1,1));
        scroll.setBackgroundColor(dark?0xe71b1828:0xf2f6f2fc);
        panel.addView(body,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout foot=new LinearLayout(a);
        TextView brand=text("    CHAROITE    /    METEORITE ALPHA",10,0xffc9b7df,true);
        foot.addView(brand,new LinearLayout.LayoutParams(0,-1,1));
        grip=text("◢",19,0xffdbc3ff,false);
        grip.setGravity(Gravity.CENTER);grip.setContentDescription("Drag to resize");
        foot.addView(grip,d(40),-1);panel.addView(foot,-1,d(28));
        panel.setVisibility(View.GONE);
        host.addView(panel,new FrameLayout.LayoutParams(1,1));
        drag(title,false);drag(grip,true);
        host.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{
            if(r-l!=or-ol || b-t!=ob-ot)layout();
        });
        task.setOnClickListener(v->{if(panel.isShown())minimize.run();else reopen.run();});
    }

    void settings(LinearLayout system,View[][] groups) {
        system.removeAllViews();
        for(int i=0;i<groups.length;i++) {
            LinearLayout group=new LinearLayout(a);
            group.setOrientation(LinearLayout.VERTICAL);
            group.addView(text(names[i],25,dark?0xfff6efff:0xff312042,true));
            for(View card:groups[i]){
                if(card.getParent() instanceof ViewGroup)((ViewGroup)card.getParent()).removeView(card);
                LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);
                lp.topMargin=d(12);group.addView(card,lp);
            }
            group.setVisibility(View.GONE);system.addView(group);pages[i]=group;
        }
        select(0);
    }
    private void select(int n){
        category=n;
        for(int i=0;i<links.length;i++) {
            pages[i].setVisibility(i==n?View.VISIBLE:View.GONE);
            links[i].setSelected(i==n);
            links[i].setBackground(shape(i==n?0x885f458f:0,8,i==n?0x997f65b6:0));
        }
        scroll.scrollTo(0,0);
    }
    void section(int index){

        String name=index==2?"System":index==1?"Setup":"Library";
        title.setText("✦   Charoite   /   "+name);
        task.setText("  "+name+"  ");
        rail.setVisibility(index==2?View.VISIBLE:View.GONE);
        layout();
    }
    void restore(){
        panel.setVisibility(View.VISIBLE);task.setVisibility(View.VISIBLE);task.setAlpha(1);
        layout();
    }
    void hide(boolean close){
        panel.setVisibility(View.GONE);
        task.setAlpha(.65f);
        if(close){task.setVisibility(View.GONE);select(0);box.maximized=false;box.w=0;}
    }
    private void layout(){
        int w=host.getWidth(),h=host.getHeight();
        if(w<=0 || h<=0)return;
        box.fit(w,h,d(440),d(310),d(1000),d(740));
        int width=box.maximized?w:box.w;
        FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(width,box.maximized?h:box.h,Gravity.TOP|Gravity.LEFT);
        lp.leftMargin=box.maximized?0:box.x;lp.topMargin=box.maximized?0:box.y;
        panel.setLayoutParams(lp);
        zoom.setText(box.maximized?"❐":"□");
        zoom.setContentDescription(box.maximized?"Restore":"Maximize");
        grip.setVisibility(box.maximized?View.INVISIBLE:View.VISIBLE);
        boolean small=width<d(670);
        if(small!=compact || links[0].length()==0){
            compact=small;rail.setLayoutParams(new LinearLayout.LayoutParams(d(small?60:194),-1));
            for(int i=0;i<links.length;i++) {
                links[i].setText(small?symbols[i]:symbols[i]+"    "+names[i]);
                links[i].setGravity(small?Gravity.CENTER:Gravity.CENTER_VERTICAL);
                links[i].setPadding(small?0:d(14),0,0,0);
                if(android.os.Build.VERSION.SDK_INT>=26)links[i].setTooltipText(names[i]);
            }
        }
    }
    private void drag(View v,boolean resize){
        if(android.os.Build.VERSION.SDK_INT>=24)
            v.setPointerIcon(PointerIcon.getSystemIcon(a,resize?PointerIcon.TYPE_TOP_LEFT_DIAGONAL_DOUBLE_ARROW:PointerIcon.TYPE_ALL_SCROLL));
        v.setOnTouchListener(new View.OnTouchListener(){
            float sx,sy;int x,y,w,h;
            public boolean onTouch(View target,MotionEvent e){
                if(box.maximized)return false;
                switch(e.getActionMasked()){
                    case MotionEvent.ACTION_DOWN:
                        sx=e.getRawX();sy=e.getRawY();x=box.x;y=box.y;w=box.w;h=box.h;return true;
                    case MotionEvent.ACTION_MOVE:
                        int dx=Math.round(e.getRawX()-sx),dy=Math.round(e.getRawY()-sy);
                        if(resize){
                            box.w=Math.max(1,Math.min(host.getWidth()-x,w+dx));
                            box.h=Math.max(1,Math.min(host.getHeight()-y,h+dy));
                        }else{box.x=x+dx;box.y=y+dy;}
                        layout();return true;
                    default:return true;
                }
            }
        });
    }
}
