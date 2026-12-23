package ir.varizban.app;

import android.app.*;
import android.content.*;
import android.content.res.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.util.*;

abstract class Ui extends Activity {
    static final int PAPER=0xfff5f6fb, WHITE=0xffffffff, INK=0xff191c36, DIM=0xff606680, EDGE=0xffe4e6f0;
    static final int BRAND=0xff5042cd, WASH=0xffefedff, MINT=0xffb3f8dc, GREEN=0xff08735f,
      PALE=0xffe0f8ef, RED=0xffb13247, PINK=0xffffe8ee, GOLD=0xff905200, SAND=0xfffff1d9;
    static final int FILL=-1, WRAP=-2;
    static final int[] NAV={R.drawable.i_home,R.drawable.i_filter,R.drawable.i_history,R.drawable.i_gear};
    static final String[] TABS={"خانه","فیلترها","تاریخچه","تنظیمات"};
    Typeface normal,bold;
    LinearLayout root,content,toolbar,nav;
    ScrollView scroll;
    int dp(int n){return Math.round(getResources().getDisplayMetrics().density*n);}
    int size(int n){return n<0?n:dp(n);}
    static String fa(Object value) {
        String s=String.valueOf(value);
        StringBuilder out=new StringBuilder();
        for(char c:s.toCharArray())out.append(c>='0'&&c<='9'?(char)(c-'0'+'۰'):c==','?'٬':c);
        return out.toString();
    }
    static String money(long amount){return fa(String.format(Locale.US,"%,d",amount))+" ریال";}
    static String clock(int time){return fa(String.format(Locale.US,"%02d:%02d",time/60,time%60));}
    static String span(int start,int end){return start==end?"شبانه‌روز":clock(start)+" تا "+clock(end);}
    static String sim(int slot){return slot==0?"هر دو سیم‌کارت":"سیم‌کارت "+fa(slot);}
    void pad(View v,int h,int y){v.setPadding(dp(h),dp(y),dp(h),dp(y));}
    LinearLayout box(boolean horizontal) {
        LinearLayout l=new LinearLayout(this);
        l.setOrientation(horizontal?LinearLayout.HORIZONTAL:LinearLayout.VERTICAL);
        l.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        if(horizontal)l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }
    <V extends View> V add(LinearLayout parent,V v,int w,int h,int top,float weight){
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(size(w),size(h),weight);
        lp.topMargin=dp(top);parent.addView(v,lp);return v;
    }
    <V extends View> V block(LinearLayout parent,V v,int top){return add(parent,v,FILL,WRAP,top,0);}
    void gap(LinearLayout p,int n){add(p,new Space(this),n,n,0,0);}
    View line(LinearLayout parent){View v=add(parent,new View(this),FILL,1,0,0);v.setBackgroundColor(EDGE);return v;}
    GradientDrawable bg(int color,int radius){
        GradientDrawable g=new GradientDrawable();g.setColor(color);g.setCornerRadius(dp(radius));return g;
    }
    RippleDrawable press(Drawable base,int radius){
        return new RippleDrawable(ColorStateList.valueOf(0x250e0c52),base,bg(WHITE,radius));
    }
    void tap(View v,Runnable r){
        v.setClickable(true); v.setFocusable(true);
        v.setOnClickListener(x->r.run());
        v.setForeground(press(null,15));
    }
    TextView txt(String text,int sp,int color,boolean strong){
        TextView t=new TextView(this); t.setText(text); t.setTypeface(strong?bold:normal);
        t.setTextColor(color); t.setTextSize(sp); t.setIncludeFontPadding(false);
        t.setTextDirection(View.TEXT_DIRECTION_FIRST_STRONG_RTL);
        t.setGravity(Gravity.RIGHT|Gravity.CENTER_VERTICAL);t.setLineSpacing(0,1.08f);return t;
    }
    TextView label(LinearLayout p,String text,int sp,int color,boolean strong,int top){
        return block(p,txt(text,sp,color,strong),top);
    }
    TextView caption(LinearLayout p,String text,int top){return label(p,text,13,DIM,false,top);}
    TextView title(String text){return label(content,text,17,INK,true,21);}
    ImageView icon(int id,int color){
        ImageView i=new ImageView(this); i.setImageResource(id);
        i.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        if(color!=0)i.setColorFilter(color);
        return i;
    }
    ImageView square(int id,int color,int bgColor,int side) {
        ImageView i=icon(id,color);i.setBackground(bg(bgColor,13));pad(i,(side-22)/2,(side-22)/2);return i;
    }
    TextView badge(String text,int color,int b){
        TextView t=txt(text,12,color,true);t.setBackground(bg(b,10));pad(t,10,4);
        t.setGravity(Gravity.CENTER);return t;
    }
    LinearLayout card(LinearLayout target,int top,int padding) {
        LinearLayout c=block(target,box(false),top);
        GradientDrawable g=bg(WHITE,20);g.setStroke(dp(1),EDGE);
        c.setBackground(g);pad(c,padding,padding);return c;
    }
    LinearLayout button(String title,int ic,int color,int fill,Runnable action){
        LinearLayout b=box(true); b.setBackground(bg(fill,15));b.setGravity(Gravity.CENTER);pad(b,13,9);b.setMinimumHeight(dp(50));
        if(ic!=0){add(b,icon(ic,color),20,20,0,0);gap(b,7);}
        TextView t=txt(title,15,color,true);t.setGravity(Gravity.CENTER);add(b,t,WRAP,WRAP,0,0);
        tap(b,action);return b;
    }
    void primary(LinearLayout p,String title,int ic,Runnable action){block(p,button(title,ic,WHITE,BRAND,action),16);}
    LinearLayout row(LinearLayout p,int image,String h,String sub,int tint,int fill,Runnable click) {
        LinearLayout l=block(p,box(true),0);pad(l,14,13);l.setMinimumHeight(dp(68));
        add(l,square(image,tint,fill,42),42,42,0,0);gap(l,12);
        LinearLayout text=add(l,box(false),0,WRAP,0,1);
        label(text,h,15,INK,true,0);
        if(!sub.isEmpty())caption(text,sub,2);
        if(click!=null){
            gap(l,6);add(l,icon(R.drawable.i_left,DIM),17,17,0,0);tap(l,click);
        }
        return l;
    }
    void note(String text,int icon){
        LinearLayout l=block(content,box(true),14);pad(l,3,3);
        add(l,icon(icon,DIM),19,19,0,0);gap(l,9);
        add(l,txt(text,13,DIM,false),0,WRAP,0,1);
    }
    void toast(String message){Toast.makeText(this,message,Toast.LENGTH_LONG).show();}
    void ask(String title,String message,String positive,Runnable ok){
        AlertDialog a=new AlertDialog.Builder(this).setTitle(title).setMessage(message)
            .setPositiveButton(positive,(d,i)->ok.run()).setNegativeButton("انصراف",null).create();
        a.getWindow().getDecorView().setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        a.show();
    }
    EditText input(LinearLayout p,String label,String hint,String value,boolean ltr,boolean multiple,int limit) {
        if(!label.isEmpty())label(p,label,14,INK,true,13);
        EditText t=block(p,new EditText(this),7);
        t.setTextSize(15); t.setSingleLine(!multiple); t.setTextColor(INK); t.setHintTextColor(DIM);
        t.setTypeface(normal);t.setIncludeFontPadding(false); t.setText(value);t.setHint(hint);
        t.setTextDirection(ltr?View.TEXT_DIRECTION_LTR:View.TEXT_DIRECTION_FIRST_STRONG_RTL);
        t.setGravity((ltr?Gravity.LEFT:Gravity.RIGHT)|Gravity.CENTER_VERTICAL);
        t.setContentDescription(label);t.setMinHeight(dp(51)); t.setSaveEnabled(false);
        t.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        t.setFilters(new InputFilter[]{new InputFilter.LengthFilter(limit)});
        GradientDrawable g=bg(PAPER,13);g.setStroke(dp(1),EDGE);t.setBackground(g);pad(t,13,12);
        return t;
    }
    void segments(LinearLayout p,String[] options,int active,java.util.function.IntConsumer listener) {
        LinearLayout bar=block(p,box(true),10);bar.setBackground(bg(EDGE,15));pad(bar,4,4);
        TextView[] buttons=new TextView[options.length];
        for(int i=0;i<options.length;i++){
            int index=i;
            TextView t=add(bar,txt(options[i],13,INK,true),0,WRAP,0,1);buttons[i]=t;
            t.setMinHeight(dp(48));pad(t,2,6);t.setGravity(Gravity.CENTER);
            t.setBackground(i==active?bg(WHITE,12):null);t.setSelected(i==active);
            t.setTextColor(i==active?BRAND:DIM);
            tap(t,()->{
                for(int n=0;n<buttons.length;n++) {
                    buttons[n].setSelected(n==index);buttons[n].setTextColor(n==index?BRAND:DIM);
                    buttons[n].setBackground(n==index?bg(WHITE,12):null);
                }
                listener.accept(index);
            });
        }
    }
    void setup(){
        normal=getResources().getFont(R.font.vazir_regular);
        bold=getResources().getFont(R.font.vazir_bold);
        root=box(false);root.setBackgroundColor(PAPER);
        root.setOnApplyWindowInsetsListener((v,insets)->{
            int inset=insets.getSystemWindowInsetBottom();
            if(android.os.Build.VERSION.SDK_INT>=30)
                inset=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.ime()).bottom;
            int side=Math.max(0,(v.getWidth()-dp(620))/2);
            v.setPadding(Math.max(side,insets.getSystemWindowInsetLeft()),insets.getSystemWindowInsetTop(),
                Math.max(side,insets.getSystemWindowInsetRight()),inset);
            return insets;
        });
        if(android.os.Build.VERSION.SDK_INT>=30)getWindow().setDecorFitsSystemWindows(false);
        else getWindow().getDecorView().setSystemUiVisibility(0x00002000|0x10|0x400|0x100);
        setContentView(root);
        toolbar=block(root,box(true),0);pad(toolbar,18,9);toolbar.setMinimumHeight(dp(68));
        scroll=add(root,new ScrollView(this),FILL,0,0,1);
        scroll.setVerticalScrollBarEnabled(false);
        content=box(false);content.setPadding(dp(18),dp(5),dp(18),dp(26));scroll.addView(content);
        line(root); nav=block(root,box(true),0);nav.setBackgroundColor(WHITE);pad(nav,4,5);
    }
    abstract void go(int page);
    abstract void navigateBack();
    void screen(int page,String name) {
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN|WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        content.removeAllViews();toolbar.removeAllViews();nav.removeAllViews();
        content.setFocusableInTouchMode(true);content.requestFocus();
        if(page>=4){
            ImageView back=add(toolbar,icon(R.drawable.i_back,INK),48,48,0,0);
            pad(back,10,10);back.setContentDescription("بازگشت");tap(back,this::navigateBack);
        }else if(page==0){
            add(toolbar,icon(R.drawable.brand,0),40,40,0,0);gap(toolbar,10);
        }
        add(toolbar,txt(name,page==0?23:21,INK,true),0,WRAP,0,1);
        if(page==0||page==1)add(toolbar,button("آزمون",R.drawable.i_flask,BRAND,WASH,()->go(4)),WRAP,WRAP,0,0);
        nav.setVisibility(page>=4?View.GONE:View.VISIBLE);
        if(page<4)for(int i=0;i<TABS.length;i++){
            int n=i,c=i==page?BRAND:DIM;
            LinearLayout b=add(nav,box(false),0,WRAP,0,1);b.setGravity(Gravity.CENTER);b.setMinimumHeight(dp(59));
            ImageView img=add(b,icon(NAV[i],c),53,30,0,0);
            if(i==page)img.setBackground(bg(WASH,15));
            pad(img,0,4); TextView t=label(b,TABS[i],12,c,i==page,2);t.setGravity(Gravity.CENTER);
            b.setSelected(i==page);tap(b,()->go(n));
        }
        scroll.scrollTo(0,0);
    }
}
