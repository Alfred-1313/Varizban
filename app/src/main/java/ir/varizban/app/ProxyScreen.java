package ir.varizban.app;

import android.os.*;
import android.text.*;
import android.text.method.PasswordTransformationMethod;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.net.*;
import java.util.concurrent.*;

public final class ProxyScreen extends Ui {
    private static final ExecutorService SETTINGS=Executors.newSingleThreadExecutor();
    private final Handler timer=new Handler(Looper.getMainLooper());
    private boolean busy,checking,editing,resumed;
    private ProxySettings config;
    private TextView status,detail;
    private String result="";
    private boolean ok;
    private final Runnable tick=new Runnable(){
        public void run(){
            if(!editing&&status!=null&&!isFinishing()){
                boolean vpn=ProxySettings.vpn(ProxyScreen.this);
                status.setText(ProxySettings.status(ProxyScreen.this));
                detail.setText(vpn?"پروکسی‌های فهرست موقتاً کنار گذاشته می‌شوند. بعد از قطع VPN، حالت انتخابی برمی‌گردد.":
                    XRoutes.enabled(ProxyScreen.this)?"تا زمان قطع Xray، این فهرست برای ارسال استفاده نمی‌شود.":
                    "وقتی VPN مسیر این برنامه باشد، اتصال از همان VPN و بدون پروکسی فهرست انجام می‌شود.");
            }
            if(resumed&&!isFinishing()&&!isDestroyed())timer.postDelayed(this,2000);
        }
    };
    public void onCreate(Bundle b){
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        setup();screen(6,"پروکسی‌ها و VPN");
        caption(content,"در حال خواندن تنظیمات…",15);load();
    }
    protected void onResume(){super.onResume();resumed=true;timer.removeCallbacks(tick);timer.post(tick);}
    protected void onPause(){resumed=false;timer.removeCallbacks(tick);super.onPause();}
    public void onBackPressed(){navigateBack();}
    void navigateBack(){
        if(busy)return;
        if(editing)draw();else finish();
    }
    void go(int n){navigateBack();}
    private void hideKeys(){
        if(getCurrentFocus()!=null)getSystemService(android.view.inputmethod.InputMethodManager.class)
                .hideSoftInputFromWindow(getCurrentFocus().getWindowToken(),0);
    }
    private void load(){
        busy=true;
        SETTINGS.execute(()->{
            try{
                ProxySettings loaded=ProxySettings.load(this);
                runOnUiThread(()->{
                    busy=false;if(isDestroyed()||isFinishing())return;
                    config=loaded;draw();
                });
            }catch(Exception e){
                runOnUiThread(()->{
                    busy=false;if(isDestroyed()||isFinishing())return;
                    screen(6,"پروکسی‌ها و VPN");
                    caption(content,"فهرست رمزگذاری‌شده باز نشد. تنظیمات ربات جداگانه نگهداری می‌شود.",10);
                    primary(content,"تلاش دوباره",R.drawable.i_history,this::load);
                    block(content,button("پاک کردن فهرست پروکسی",R.drawable.i_trash,RED,PINK,()->
                        ask("بازنشانی پروکسی‌ها","فقط پروکسی‌ها حذف و اتصال مستقیم فعال شود؟","بازنشانی",()->{
                            ProxySettings.reset(this);load();
                        })),12);
                });
            }
        });
    }
    private void save(String message){
        busy=true;result="";hideKeys();
        SETTINGS.execute(()->{
            try{
                config.save(this);
                runOnUiThread(()->{
                    busy=false;if(isFinishing()||isDestroyed())return;draw();if(!message.isEmpty())toast(message);
                });
            }catch(Exception e){
                runOnUiThread(()->{if(isFinishing()||isDestroyed())return;toast("فهرست ذخیره نشد.");load();});
            }
        });
    }
    private boolean locked(){
        if(busy||checking){toast("کمی صبر کن تا عملیات تمام شود.");return true;}return false;
    }
    private void draw(){
        hideKeys();editing=false;screen(6,"پروکسی‌ها و VPN");
        LinearLayout banner=block(content,box(false),2);banner.setBackground(bg(BRAND,22));pad(banner,17,17);
        LinearLayout head=block(banner,box(true),0);
        add(head,icon(R.drawable.i_shield,MINT),25,25,0,0);gap(head,8);
        status=add(head,txt("",17,WHITE,true),0,WRAP,0,1);
        detail=label(banner,"",13,0xfff0efff,false,8);
        timer.removeCallbacks(tick);tick.run();
        LinearLayout mode=card(content,14,14);
        label(mode,"روش اتصال وب‌هوک",16,INK,true,0);
        segments(mode,ProxySettings.NAMES,config.mode,n->{
            if(locked()){draw();return;}
            if(n!=0&&config.nodes.isEmpty()){toast("اول یک پروکسی اضافه کن.");draw();return;}
            if(n==config.mode)return;
            config.mode=n;save("");
        });
        String hint=config.mode==0?"از مسیر پیش‌فرض گوشی استفاده می‌شود. پروکسی‌های ذخیره‌شده خاموش‌اند.":
            config.mode==1?"فقط پروکسی انتخاب‌شده استفاده می‌شود. برای تعویض خودکار، «گروهی» را بزن.":
            "از گزینهٔ انتخاب‌شده شروع می‌شود. اگر اتصال برقرار نشود، بقیهٔ فهرست به‌ترتیب امتحان می‌شود و گزینهٔ موفق انتخاب می‌ماند.";
        caption(mode,hint,9);
        if(config.mode!=0){
            label(mode,"مهلت اتصال هر پروکسی",14,INK,true,12);
            int i=config.timeout==3000?0:config.timeout==6000?1:2;
            segments(mode,new String[]{"۳ ثانیه","۶ ثانیه","۱۰ ثانیه"},i,n->{
                if(locked()){draw();return;}
                config.timeout=ProxySettings.TIMES[n];save("");
            });
        }
        LinearLayout buttons=block(content,box(true),14);
        add(buttons,button("افزودن",R.drawable.i_plus,WHITE,BRAND,()->{if(!locked())editor(null);}),0,WRAP,0,1);
        gap(buttons,10);
        add(buttons,button(checking?"در حال آزمون…":"آزمون مسیر",R.drawable.i_flask,BRAND,WASH,this::test),0,WRAP,0,1);
        if(!result.isEmpty()){
            TextView t=label(content,result,14,ok?GREEN:RED,true,11);t.setBackground(bg(ok?PALE:PINK,13));pad(t,12,10);
        }
        title("فهرست پروکسی‌ها  ·  "+fa(config.nodes.size()));
        if(config.nodes.isEmpty()){
            LinearLayout empty=card(content,11,15);
            label(empty,"یک یا چند پروکسی اضافه کن",15,INK,true,0);
            caption(empty,"نشانی‌های SOCKS5 یا HTTP CONNECT را در خط‌های جدا وارد کن. لینک t.me/socks هم پذیرفته می‌شود.",5);
        }
        for(int i=0;i<config.nodes.size();i++)entry(config.nodes.get(i),i);
        note("لینک‌های t.me/proxy مخصوص MTProxy هستند و برای ارسال وب‌هوک HTTPS کار نمی‌کنند.",R.drawable.i_link);
        note("اگر پاسخ بعد از ارسال مبلغ نامعلوم باشد، همان پرداخت تکرار نمی‌شود. نتیجه را در ربات بررسی کن.",R.drawable.i_shield);
    }
    private void entry(ProxyNode node,int n){
        boolean selected=config.active.equals(node.id);
        LinearLayout c=card(content,11,14);
        LinearLayout h=block(c,box(true),0);
        add(h,txt("پروکسی "+fa(n+1),15,INK,true),0,WRAP,0,1);
        add(h,badge(node.kind(),BRAND,WASH),WRAP,WRAP,0,0);
        if(selected){gap(h,5);add(h,badge("منتخب",GREEN,PALE),WRAP,WRAP,0,0);}
        TextView address=label(c,node.endpoint(),15,DIM,false,9);
        address.setTextDirection(View.TEXT_DIRECTION_LTR);address.setGravity(Gravity.LEFT);
        if(!node.user.isEmpty())caption(c,"دارای نام کاربری و رمز",4);
        LinearLayout a=block(c,box(true),9);
        add(a,button(selected?"انتخاب شده":"انتخاب",selected?R.drawable.i_ok:0,
              selected?GREEN:BRAND,selected?PALE:WASH,()->{
            if(locked())return;
            config.active=node.id;
            if(config.mode==0)config.mode=1;
            save(config.mode==1?"حالت تکی انتخاب شد":"اولویت گروه تغییر کرد");
        }),0,WRAP,0,1);
        gap(a,7);add(a,button("ویرایش",0,INK,PAPER,()->{if(!locked())editor(node);}),0,WRAP,0,1);
        gap(a,7);
        ImageView del=add(a,square(R.drawable.i_trash,RED,PINK,49),49,49,0,0);
        del.setContentDescription("حذف پروکسی "+fa(n+1));
        tap(del,()->{
            if(locked())return;
            ask("حذف پروکسی "+fa(n+1),config.nodes.size()==1?"آخرین پروکسی حذف و حالت مستقیم انتخاب می‌شود.":"این پروکسی از فهرست حذف شود؟",
               "حذف",()->{config.nodes.remove(node);save("پروکسی حذف شد");});
        });
    }
    private void editor(ProxyNode edit){
        editing=true;screen(6,edit==null?"افزودن پروکسی":"ویرایش پروکسی");
        LinearLayout c=card(content,2,15);
        label(c,"نوع پروکسی",16,INK,true,0);
        boolean[] socks={edit==null||edit.socks};
        segments(c,new String[]{"SOCKS5","HTTP CONNECT"},socks[0]?0:1,n->socks[0]=n==0);
        EditText lines=input(c,edit==null?"یک آدرس در هر خط":"میزبان و پورت",
          "host:port",edit==null?"":edit.endpoint(),true,edit==null,26000);
        lines.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS|
            (edit==null?InputType.TYPE_TEXT_FLAG_MULTI_LINE:0));lines.setTypeface(normal);
        if(edit==null){lines.setMinLines(3);lines.setMaxLines(6);}
        caption(c,"می‌توانی لینک t.me/socks یا نشانی‌های socks5:// و http:// وارد کنی. نوع داخل لینک بر انتخاب بالا اولویت دارد.",8);
        EditText user=input(c,"نام کاربری اختیاری","",edit==null?"":edit.user,true,false,255);
        EditText pass=input(c,"رمز اختیاری","",edit==null?"":edit.pass,true,false,255);
        pass.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        pass.setTransformationMethod(PasswordTransformationMethod.getInstance());pass.setTypeface(normal);
        caption(c,"برای یک آدرس می‌توانی نام کاربری و رمز را جدا بنویسی. فهرست با کلید همین گوشی رمزگذاری می‌شود و در پشتیبان قرار نمی‌گیرد.",9);
        TextView err=label(c,"",14,RED,true,8);err.setVisibility(View.GONE);
        java.util.function.Consumer<Boolean> process=preview->{
            if(locked())return;
            try{
                String raw=lines.getText().toString().trim();
                String u=user.getText().toString(),p=pass.getText().toString();
                List<ProxyNode> items=ProxyNode.batch(Collections.emptyList(),raw,socks[0]?"socks5":"http");
                if((edit!=null||!u.isEmpty()||!p.isEmpty())&&items.size()!=1)throw new IllegalArgumentException("اطلاعات ورود جداگانه فقط برای یک آدرس است.");
                if(edit!=null||!u.isEmpty()||!p.isEmpty()){
                    ProxyNode first=items.get(0);
                    if(!first.user.isEmpty()&&(!u.isEmpty()||!p.isEmpty()))throw new IllegalArgumentException("اطلاعات ورود را فقط در لینک یا فقط در کادرها وارد کن.");
                    items.set(0,new ProxyNode(edit==null?first.id:edit.id,first.socks,first.host,first.port,
                        first.user.isEmpty()?u:first.user,first.user.isEmpty()?p:first.pass));
                }
                if(preview){hideKeys();test(items,err);return;}
                List<ProxyNode> merged=new ArrayList<>(config.nodes);
                if(edit!=null)merged.set(merged.indexOf(edit),items.get(0));else merged.addAll(items);
                if(merged.size()>ProxyNode.LIMIT)throw new IllegalArgumentException("حداکثر ۱۲ پروکسی قابل ذخیره است.");
                Set<String> seen=new HashSet<>();
                for(ProxyNode node:merged)if(!seen.add(node.unique()))throw new IllegalArgumentException("این نشانی قبلاً ثبت شده است.");
                config.nodes.clear();config.nodes.addAll(merged);
                save(edit==null?fa(items.size())+" پروکسی اضافه شد":"تغییرات ذخیره شد");
            }catch(IllegalArgumentException ex){
                err.setTextColor(RED);err.setText(fa(ex.getMessage()));err.setVisibility(View.VISIBLE);hideKeys();
                scroll.post(()->scroll.fullScroll(View.FOCUS_DOWN));
            }
        };
        primary(c,edit==null?"ذخیره در فهرست":"ذخیرهٔ تغییرات",R.drawable.i_ok,()->process.accept(false));
        block(c,button("آزمون بدون ذخیره",R.drawable.i_flask,BRAND,WASH,()->process.accept(true)),8);
        note("فقط از پروکسی مورد اعتماد استفاده کن. نام کاربری و رمز پروکسی ممکن است بین گوشی و پروکسی بدون رمزگذاری منتقل شوند.",R.drawable.i_lock);
    }
    private void test(){test(null,null);}
    private void test(List<ProxyNode> preview,TextView feedback){
        if(locked())return;
        String target="";
        for(Rule r:new Store(this).rules())if(r.enabled&&!r.domain.isEmpty()){target=r.domain;break;}
        if(target.isEmpty()){toast("برای آزمون ابتدا یک مقصد HTTPS روشن لازم است.");return;}
        String dest=target;
        String scope=preview==null?"":"نشانی‌های واردشده به ترتیب و تا اولین اتصال موفق بررسی می‌شوند. اگر VPN فعال باشد، آزمون از همان مسیر انجام می‌شود. تنظیمات تغییر نمی‌کند.\n\n";
        ask("آزمون مسیر",scope+"فقط ارتباط امن با میزبان مقصد اول بررسی می‌شود. متن پیامک، مسیر خصوصی و مبلغ ارسال نمی‌شوند.\n\n"+dest,"شروع آزمون",()->{
            if(locked())return;
            checking=true;
            if(feedback==null){result="";draw();}
            else{
                feedback.setTextColor(BRAND);feedback.setText("در حال آزمون…");
                feedback.setVisibility(View.VISIBLE);
                scroll.post(()->scroll.fullScroll(View.FOCUS_DOWN));
            }
            SETTINGS.execute(()->{
                long before=SystemClock.elapsedRealtime();
                boolean connected=false;
                String message="مسیر در دسترس نبود. اینترنت و تنظیمات را بررسی کن.";
                try{
                    ProxyTransport plan=ProxySettings.route(getApplicationContext(),()->!isFinishing()&&!isDestroyed(),preview);
                    plan.request(new URL("https://"+dest+"/"),0,null,null);
                    connected=true;
                    String path=plan.usedVpn?"VPN گوشی":plan.usedXray?"Xray":plan.used.isEmpty()?"مستقیم":"پروکسی";
                    for(int i=0;i<plan.nodes.size();i++)if(plan.nodes.get(i).id.equals(plan.used))path+=" "+fa(i+1);
                    message="ارتباط امن برقرار شد  •  "+path+"\n"+fa(SystemClock.elapsedRealtime()-before)+" میلی‌ثانیه"+
                        (plan.attempts>0?"  •  "+fa(plan.attempts)+" تلاش":"");
                }catch(NoRouteToHostException e){message="هیچ‌کدام از پروکسی‌های انتخابی به مقصد وصل نشدند.";}
                 catch(Exception ignored){}
                String text=message;boolean passed=connected;
                runOnUiThread(()->{
                    if(isFinishing()||isDestroyed())return;
                    checking=false;
                    if(feedback!=null){
                        feedback.setTextColor(passed?GREEN:RED);feedback.setText(text);
                        return;
                    }
                    result=text;ok=passed;load();
                });
            });
        });
    }
}
