package ir.varizban.app;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.*;
import android.graphics.drawable.*;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import org.json.*;

public final class MainActivity extends Ui {
    private Store store;
    private List<Rule> rules;
    private int page,previous;
    private Rule draft;
    private boolean busy;
    private String proposedUrl="";
    private boolean checking;
    private int historyMode;
    private static final String[] MODES={"همه","واریز عادی","بلو"};
    private final Handler timer=new Handler(Looper.getMainLooper());
    private final Runnable refresh=()->{
        if(!isFinishing() && page<4 && !busy){
            int pos=scroll.getScrollY();go(page);scroll.post(()->scroll.scrollTo(0,pos));
        }
    };
    private final SharedPreferences.OnSharedPreferenceChangeListener observer=(prefs,k)->{
        if("events".equals(k) || "receiveError".equals(k) || "on".equals(k)){
            timer.removeCallbacks(refresh);timer.postDelayed(refresh,350);
        }
    };
    @Override public void onCreate(Bundle b){
        super.onCreate(b);
        store=new Store(this);setup();go(0);
        if(MonitoringNotice.STOP.equals(getIntent().getAction())&&store.on())toggle();
        if(Intent.ACTION_SEND.equals(getIntent().getAction())){
            String incoming="";
            try{
                if("text/plain".equals(getIntent().getType()))
                    incoming=Delivery.sharedLink(getIntent().getStringExtra(Intent.EXTRA_TEXT));
            }catch(RuntimeException ignored){}
            setIntent(new Intent(this,MainActivity.class));
            if(incoming.isEmpty()){
                toast("یک لینک وب‌هوک الفی با HTTPS بفرست یا آدرس را در فیلتر وارد کن.");
            }else{
                getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
                final String candidate=incoming;
                ask("لینک از برنامهٔ دیگر","فقط اگر این دامنه متعلق به ربات خودت است، ادامه بده.\n\n"+Delivery.host(candidate)+"\n\nتا وقتی خودت تأیید نکنی، اتصالی برقرار نمی‌شود.",
                  "ساخت پیش‌نویس",()->{proposedUrl=candidate;newRule();});
            }
        }
    }
    @Override protected void onNewIntent(Intent i){
        super.onNewIntent(i);
        if(MonitoringNotice.STOP.equals(i.getAction())&&store.on()&&!busy)toggle();
    }
    private void showNoticeOptions(){
        if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED
            &&(!store.p.getBoolean("noticeAsked",false)||shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS))){
            store.p.edit().putBoolean("noticeAsked",true).apply();
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},73);
            return;
        }
        try{startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,getPackageName()));}
        catch(Exception ignored){appInfo();}
    }
    private void offerNotice(){
        if(store.on()&&page==0&&Build.VERSION.SDK_INT>=33&&!store.p.getBoolean("noticeAsked",false)
              &&checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED
              &&!MonitoringNotice.STOP.equals(getIntent().getAction()))showNoticeOptions();
    }
    @Override protected void onResume(){
        super.onResume();store.p.registerOnSharedPreferenceChangeListener(observer);
        if(!store.permission() && store.p.getBoolean("on",false)){
            Store.IO.execute(()->{try{store.setOn(false);}catch(Exception ignored){}});
        }
        if(page<4)refresh.run();
        Store.IO.execute(()->{MonitorService.ensure(store);store.schedule();});
        offerNotice();
    }
    @Override protected void onPause(){
        store.p.unregisterOnSharedPreferenceChangeListener(observer);timer.removeCallbacks(refresh);super.onPause();
    }
    @Override public void onBackPressed(){navigateBack();}
    @Override void navigateBack(){
        if(busy)return;
        if(page==5)ask("بستن ویرایشگر","تغییرات ذخیره‌نشده کنار گذاشته می‌شن.","خروج",()->go(previous));
        else if(page>=4)go(previous);
        else if(page!=0)go(0);else finish();
    }
    @Override void go(int n) {
        if(busy)return;
        if(getCurrentFocus()!=null)getSystemService(android.view.inputmethod.InputMethodManager.class)
            .hideSoftInputFromWindow(getCurrentFocus().getWindowToken(),0);
        if(n>=4&&page<4)previous=page;
        if(n>=4||n==2||n==1||store.events().length()!=0)getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SECURE);
        page=n;rules=store.rules();
        screen(n,new String[]{"واریزبان","فیلترها","تاریخچه","تنظیمات","آزمون محلی",draft==null?"اتصال جدید":"ویرایش اتصال"}[n]);
        switch(n){
            case 0:home();break;
            case 1:filters();break;
            case 2:history();break;
            case 3:settings();break;
            case 4:lab();break;
            case 5:editor();break;
        }
    }
    interface Task {void run() throws Exception;}
    void work(Task task,String success,int after) {
        if(busy)return;
        busy=true;
        Store.IO.execute(()->{
            boolean done=false;
            try{task.run();done=true;}catch(Exception ignored){}
            boolean ok=done;
            runOnUiThread(()->{
                busy=false;if(isFinishing()||isDestroyed())return;
                if(ok){if(after>=0)go(after);if(!success.isEmpty())toast(success);if(hasWindowFocus())offerNotice();}
                else toast("عملیات انجام نشد. ورودی و دسترسی فایل را بررسی کن.");
            });
        });
    }
    void newRule(){draft=null;go(5);}
    int active(){
        int count=0;for(Rule r:rules)if(r.enabled)count++;return count;
    }
    void home(){
        boolean alerts=AlertJob.enabled(this);
        boolean on=store.on(), allowed=store.permission(), have=active()>0||alerts;
        int connected=0;
        for(Rule r:rules)if(r.enabled&&!r.encrypted.isEmpty())connected++;
        boolean remote=connected>0||alerts;
        boolean direct=have&&rules.stream().filter(r->r.enabled).allMatch(r->r.direct);
        int ready=(allowed?1:0)+(have?1:0)+(remote?1:0);
        LinearLayout hero=block(content,box(false),2);pad(hero,18,18);
        GradientDrawable g=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{0xff6453dd,0xff4334bb,0xff302689});
        g.setCornerRadius(dp(25));hero.setBackground(g);
        LinearLayout h=block(hero,box(true),0);
        LinearLayout t=add(h,box(false),0,WRAP,0,1);
        LinearLayout status=block(t,box(true),0);
        View dot=add(status,new View(this),8,8,0,0);dot.setBackground(bg(on?MINT:0xffffd78b,5));gap(status,7);
        add(status,txt(on?(remote?"ارسال خودکار":"ثبت محلی"):"پایش واریزها",13,0xffefebff,false),WRAP,WRAP,0,0);
        label(t,on?"پایش فعال است":"پایش خاموش است",21,WHITE,true,5);
        String msg=!have?"اولین مقصد را انتخاب کن.":!allowed?"دسترسی دریافت پیامک لازم است.":on?
            (direct?"بدون فیلتر":fa(active())+" مسیر فعال")+"  ·  "+fa(connected)+" مقصد":"آمادهٔ شروع پایش";
        if(on&&alerts)msg=(active()==0?"":msg+"  •  ")+(MonitoringNotice.allowed(this)?"اس ام اس فوروارد تلگرام":"اس ام اس فوروارد تلگرام متوقف است");
        label(t,msg,13,0xffefebff,false,3);
        add(h,new Ticket(this),getResources().getConfiguration().screenWidthDp<360?77:104,106,0,0);
        String cta=on?"توقف پایش":!have?(rules.isEmpty()?"افزودن مقصد":"انتخاب مقصد"):!allowed?"بررسی مجوز پیامک":"شروع پایش";
        block(hero,button(cta,on?R.drawable.i_pause:!have?R.drawable.i_plus:!allowed?R.drawable.i_shield:R.drawable.i_play,
            on?BRAND:0xff152556,on?WHITE:MINT,this::toggle),13);
        JSONArray events=store.events();
        int sent=0,waiting=0,attention=0;
        for(int i=0;i<events.length();i++){
            String state=Store.state(events.optJSONObject(i));
            if(state.equals("ok"))sent++;else if(state.matches("queued|sending"))waiting++;
            else if(!state.matches("cancelled|local"))attention++;
        }
        LinearLayout stats=block(content,box(true),13);stats.setBackground(bg(WHITE,19));pad(stats,3,14);
        String[] names={"تحویل به سرور","در صف","نیاز به بررسی"};int[] counts={sent,waiting,attention};
        for(int i=0;i<3;i++){
            if(i>0)add(stats,new View(this),1,36,0,0).setBackgroundColor(EDGE);
            LinearLayout col=add(stats,box(false),0,WRAP,0,1);
            label(col,fa(counts[i]),21,new int[]{GREEN,BRAND,GOLD}[i],true,0).setGravity(Gravity.CENTER);
            label(col,names[i],12,DIM,false,2).setGravity(Gravity.CENTER);
        }
        tap(stats,()->go(2));
        LinearLayout head=block(content,box(true),22);
        add(head,txt("راه‌اندازی ربات",17,INK,true),0,WRAP,0,1);
        add(head,badge(fa(ready)+" از ۳",BRAND,WASH),WRAP,WRAP,0,0);
        LinearLayout list=card(content,11,0);
        row(list,have?R.drawable.i_check:R.drawable.i_filter,"روش بررسی",alerts&&active()==0?"اس ام اس فوروارد تلگرام":direct?"بدون فیلتر • همهٔ فرستنده‌ها":have?fa(active())+" مسیر روشن":"بدون فیلتر یا با شرط دلخواه",
            have?GREEN:BRAND,have?PALE:WASH,()->go(1));line(list);
        row(list,remote?R.drawable.i_check:R.drawable.i_link,"اتصال به ربات",alerts&&connected==0?"اس ام اس فوروارد تلگرام":remote?fa(connected)+" آدرس ثبت شده":"ثبت آدرس خصوصی وب‌هوک",
            remote?GREEN:BRAND,remote?PALE:WASH,()->{if(alerts&&rules.stream().noneMatch(r->r.enabled&&!r.encrypted.isEmpty()))startActivity(new Intent(this,AlertScreen.class));else if(rules.isEmpty()||rules.stream().allMatch(r->r.anySender))newRule();else if(rules.size()==1){draft=rules.get(0);go(5);}else go(1);});line(list);
        row(list,allowed?R.drawable.i_check:R.drawable.i_sms,"دسترسی پیامک",allowed?"مجاز برای پیامک‌های جدید":"در انتظار تأیید شما",allowed?GREEN:BRAND,allowed?PALE:WASH,this::permission);
        if(on&&!MonitoringNotice.allowed(this)){
            line(list);
            row(list,R.drawable.i_eye,"اعلان وضعیت پایش","برای نمایش وضعیت، اعلان را مجاز کن",BRAND,WASH,this::showNoticeOptions);
        }
        if(store.p.getBoolean("receiveError",false))
            label(content,"پردازش یک واریز کامل نشد. فیلتر و آدرس مقصد را بررسی کن.",14,RED,true,14);
        if(events.length()==0)note("متن کامل پیامک روی گوشی پردازش می‌شود و در تاریخچه ذخیره نمی‌شود.",R.drawable.i_lock);
        else {title("آخرین واریز");entry(events.optJSONObject(events.length()-1));}
    }
    void toggle(){
        if(store.on()){
            ask("توقف پایش","پیامک‌های بعدی بررسی نمی‌شن و موارد در صف لغو می‌شن. ارسال در حال انجام ممکنه کامل بشه.","توقف",()->work(()->store.setOn(false),"پایش متوقف شد",0));
            return;
        }
        if(active()==0&&!AlertJob.enabled(this)){if(rules.isEmpty())newRule();else go(1);return;}
        if(!store.permission()){permission();return;}
        StringBuilder dest=new StringBuilder();
        if(AlertJob.enabled(this))dest.append("\n• اس ام اس فوروارد تلگرام طبق تنظیمات انتخابی؛ متن پیامک ارسال نمی‌شود.");
        for(Rule r:rules)if(r.enabled)dest.append("\n• ").append(r.name).append(" — ").append(r.domain.isEmpty()?"فقط روی گوشی":r.domain).append("\n").append(r.direct?"بدون فیلتر • همهٔ فرستنده‌ها":r.anySender?"بررسی محلی":r.senders);
        ask("تأیید شروع پایش","وب‌هوک فقط خلاصهٔ واریزها را می‌گیرد. قالب الفی مبلغ، شناسهٔ فرستنده و زمان را می‌فرستد. در حالت بدون فیلتر شمارهٔ فرستنده محدود نیست.\n"+dest+
            "\n\nپایش با اعلان وضعیت در پس‌زمینه ادامه پیدا می‌کند. پیامک به‌تنهایی اثبات واریز نیست. سرور باید تراکنش را بررسی کند.","شروع پایش",()->work(()->{store.setOn(true);MonitorService.ensure(store);},"پایش فعال شد",0));
    }
    void permission(){
        if(store.permission()){appInfo();return;}
        ask("دریافت پیامک جدید","اندروید پیامک‌های ورودی رو در اختیار برنامه می‌ذاره. فقط هنگام روشن بودن پایش، واریزهای مطابق فیلتر بررسی می‌شن. برنامه به پیامک‌های قبلی و اعلان‌ها دسترسی نداره. دادن این مجوز به‌تنهایی ارسال رو فعال نمی‌کنه.",
            "درخواست مجوز",()->requestPermissions(new String[]{Manifest.permission.RECEIVE_SMS},72));
    }
    void appInfo(){
        try{startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+getPackageName())));}
        catch(Exception e){toast("صفحهٔ اطلاعات برنامه در دسترس نیست.");}
    }
    @Override public void onRequestPermissionsResult(int code,String[] permissions,int[] results){
        super.onRequestPermissionsResult(code,permissions,results);
        if(code==73){
            Store.IO.execute(()->MonitorService.ensure(store));
            if(page<4)go(page);
            if(!MonitoringNotice.allowed(this))toast("اعلان مجاز نیست. وضعیت پایش را در خانه ببین.");
            return;
        }
        if(code!=72)return;
        go(page);
        if(!store.permission())ask("مجوز صادر نشد","ممکنه نصب‌کننده یا نسخهٔ اندروید این دسترسی رو محدود کرده باشه. آزمون محلی همچنان در دسترسه.","اطلاعات برنامه",this::appInfo);
        else toast("مجوز دریافت شد. پایش را جداگانه روشن کن.");
    }
    void filters(){
        block(content,button("افزودن مقصد",R.drawable.i_plus,WHITE,BRAND,this::newRule),3);
        if(rules.size()<30&&rules.stream().noneMatch(r->r.anySender)){
            block(content,button("فقط بازبینی محلی",R.drawable.i_eye,BRAND,WASH,()->{
                ask("بررسی روی همین گوشی","یک فیلتر شبانه‌روزی برای هر دو سیم‌کارت ساخته می‌شود. هر پیامک جدید از نظر قالب واریز بررسی می‌شود. فقط مبلغ و زمان موارد منطبق برای بازبینی در تاریخچه می‌ماند. این فیلتر هیچ پیامی به ربات نمی‌فرستد.","ساخت فیلتر",()->{
                    Rule local=new Rule();local.name="بررسی همهٔ فرستنده‌ها";local.anySender=true;
                    change(()->{List<Rule> fresh=store.rules();fresh.add(local);store.save(fresh);},"فیلتر محلی ذخیره شد");
                });
            }),10);
        }
        if(rules.isEmpty()){
            empty(R.drawable.i_filter,"هنوز مقصدی نداری","برای دریافت خلاصهٔ واریزها فقط آدرس ربات لازم است. محدود کردن شماره و سایر شرط‌ها اختیاری است.");
        }
        for(Rule r:rules){
            LinearLayout c=card(content,14,15);LinearLayout h=block(c,box(true),0);
            add(h,square(R.drawable.i_bank,BRAND,WASH,42),42,42,0,0);gap(h,9);
            add(h,txt(r.name,16,INK,true),0,WRAP,0,1);
            add(h,badge(r.enabled?"روشن":"خاموش",r.enabled?GREEN:DIM,r.enabled?PALE:PAPER),WRAP,WRAP,0,0);
            caption(c,r.direct?"بدون فیلتر • همهٔ فرستنده‌ها":r.anySender?"همهٔ فرستنده‌ها  •  فقط برای بازبینی":"فرستنده  "+r.senders,11);
            caption(c,r.direct?"هر دو سیم‌کارت  •  شبانه‌روز  •  همهٔ مبلغ‌ها":sim(r.sim)+"  •  "+span(r.start,r.end)+"  •  "+MODES[r.mode],4);
            if(!r.direct&&(!r.include.isEmpty()||!r.exclude.isEmpty()))caption(c,"شرط کلمهٔ کلیدی دارد",5);
            label(c,r.domain.isEmpty()?"فقط ثبت محلی":r.domain,14,BRAND,true,7);
            if(!r.encrypted.isEmpty()&&!r.anySender)
                block(c,button("آزمون اتصال",R.drawable.i_link,GREEN,PALE,()->probe("",r,r.format)),9);
            LinearLayout actions=block(c,box(true),11);
            add(actions,button("ویرایش",R.drawable.i_filter,BRAND,WASH,()->{draft=r;go(5);}),0,WRAP,0,1);
            gap(actions,8);
            add(actions,button(r.enabled?"خاموش":"روشن",0,INK,PAPER,()->{
                change(()->{r.enabled=!r.enabled;store.save(rules);},"وضعیت فیلتر تغییر کرد");
            }),0,WRAP,0,1);
            gap(actions,8);
            ImageView copy=add(actions,square(R.drawable.i_copy,BRAND,WASH,50),50,50,0,0);
            copy.setContentDescription("کپی فیلتر بدون آدرس");
            tap(copy,()->{try{
                draft=Rule.read(r.json(true),true);draft.name="کپی "+r.name;draft.enabled=true;go(5);
            }catch(Exception e){toast("کپی فیلتر ممکن نشد.");}});
        }
        note("اگر چند فیلتر با یک واریز منطبق بشن، هر آدرس دقیق فقط یک بار درخواست می‌گیره.",R.drawable.i_shield);
        if(!store.on()&&active()>0)primary(content,"بررسی و شروع پایش",R.drawable.i_play,()->go(0));
    }
    void change(Task task,String message){
        if(!store.on())work(task,message,1);
        else ask("تغییر فیلتر","با تغییر فیلتر، پایش متوقف و صف قبلی لغو می‌شه. بعد از مرور مقصدها، پایش رو دوباره روشن کن.","ادامه",()->work(task,message+"، پایش متوقف شد",1));
    }
    void empty(int icon,String heading,String message){
        LinearLayout c=card(content,17,22);c.setGravity(Gravity.CENTER);
        add(c,square(icon,BRAND,WASH,54),54,54,0,0);
        label(c,heading,17,INK,true,13).setGravity(Gravity.CENTER);
        caption(c,message,7).setGravity(Gravity.CENTER);
    }

    int indexOf(String id){
        for(int i=0;i<rules.size();i++)if(rules.get(i).id.equals(id))return i;
        return -1;
    }
    void timePicker(TextView t,int minutes,java.util.function.IntConsumer listener) {
        t.setText(clock(minutes));t.setGravity(Gravity.CENTER);t.setBackground(bg(WASH,13));t.setMinimumHeight(dp(50));
        tap(t,()->{
            String[] v=Deposit.latin(t.getText().toString()).split(":");
            TimePickerDialog d=new TimePickerDialog(this,(view,h,m)->{int a=h*60+m;listener.accept(a);t.setText(clock(a));},Integer.parseInt(v[0]),Integer.parseInt(v[1]),true);
            d.setButton(DialogInterface.BUTTON_POSITIVE,"تأیید",d);
            d.setButton(DialogInterface.BUTTON_NEGATIVE,"انصراف",d);
            d.show();
        });
    }
    static String value(EditText v){return v.getText().toString().trim();}
    static long amount(EditText v) {
        String text=Deposit.latin(value(v));if(text.isEmpty())return 0;
        if(!text.matches("[0-9]{1,15}|[0-9]{1,3}(?:,[0-9]{3}){1,4}"))return -1;
        return Long.parseLong(text.replace(",",""));
    }
    void error(EditText v,String message){v.requestFocus();v.setError(message);toast(message);}
    void probe(String value,Rule rule,int format){
        if(checking)return;
        String domain=value.isEmpty()?rule.domain:Delivery.host(value);
        if(domain.isEmpty()){toast("ابتدا آدرس HTTPS رباتت را وارد کن.");return;}
        ask("آزمون اتصال",domain+"\n\nیک درخواست آزمایشی بدون مبلغ، فرستنده یا متن پیامک به این سرور فرستاده شود؟ این آزمون فاکتوری را شبیه‌سازی نمی‌کند.","آزمون اتصال",()->{
            if(checking)return;
            checking=true;
            toast("در حال بررسی ارتباط با سرور…");
            new Thread(()->{
                int status=-1;
                try {
                    String target=value.isEmpty()?Vault.open(rule.encrypted):value;
                    if(Delivery.host(target).equals(domain))status=Delivery.probe(ProxySettings.route(getApplicationContext(),()->true),target,format);
                } catch(Exception ignored){}
                int http=status;
                runOnUiThread(()->{
                    checking=false;
                    if(isDestroyed()||isFinishing()||!hasWindowFocus())return;
                    boolean success=http>=200&&http<300;
                    String note=http<=0?"اتصال کامل نشد. اینترنت، آدرس و گواهی سرور را بررسی کن.":
                        success?"سرور پاسخ موفق داد. این پاسخ تأیید پرداخت یا معتبر بودن کلید را ثابت نمی‌کند.":
                        http==401||http==403?"سرور دسترسی نداد. نشانی وب‌هوک و اعتبار آن را در پنل ربات بررسی کن.":
                        http>=300&&http<400?"سرور تغییر مسیر خواست. آدرس نهایی HTTPS را وارد کن.":
                        "سرور پاسخ داد، اما درخواست آزمایشی را نپذیرفت. ممکن است سرور فقط رویداد واریز را بپذیرد.";
                    AlertDialog result=new AlertDialog.Builder(this).setTitle(success?"ارتباط برقرار شد":"نتیجهٔ آزمون")
                        .setMessage((http>0?"HTTP "+http+"\n\n":"")+note).setPositiveButton("بستن",null).create();
                    result.getWindow().getDecorView().setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
                    result.show();
                });
            },"WebhookCheck").start();
        });
    }
    void editor() {
        Rule item=draft==null?new Rule():draft;
        String shared=proposedUrl;proposedUrl="";
        if(!shared.isEmpty())item.name="الفی بات";
        int idx=indexOf(item.id);
        LinearLayout c=card(content,2,15);
        if(draft==null){item.direct=true;if(item.name.isEmpty())item.name="الفی بات";}
        label(c,"روش بررسی واریزها",16,BRAND,true,0);
        EditText name=input(c,"نام اتصال","مثلاً واریزهای فروشگاه",item.name,false,false,40);
        LinearLayout explicit=box(false),localHint=box(false),route=box(false),routeNote=box(false);
        LinearLayout advanced=box(false),conditions=box(false),simpleHint=box(false);
        Runnable showMode=()->{
            simpleHint.setVisibility(item.direct?View.VISIBLE:View.GONE);
            advanced.setVisibility(item.direct?View.GONE:View.VISIBLE);
            conditions.setVisibility(item.direct?View.GONE:View.VISIBLE);
            explicit.setVisibility(item.anySender?View.GONE:View.VISIBLE);
            localHint.setVisibility(item.anySender?View.VISIBLE:View.GONE);
            route.setVisibility(item.anySender?View.GONE:View.VISIBLE);
            routeNote.setVisibility(item.anySender?View.VISIBLE:View.GONE);
        };
        segments(c,new String[]{"بدون فیلتر","با فیلتر","فقط محلی"},item.direct?0:item.anySender?2:1,x->{item.direct=x==0;item.anySender=x==2;showMode.run();});
        block(c,simpleHint,0);
        caption(simpleHint,"شمارهٔ بانک لازم نیست. هر پیامک جدید از هر دو سیم بررسی می‌شود. فقط خلاصهٔ واریزهای شناسایی‌شده به مقصد انتخابی می‌رود. تصمیم تأیید پرداخت با ربات است.",9);
        block(c,advanced,0);
        c=advanced;
        block(c,explicit,0);block(c,localHint,0);
        caption(localHint,"واریزها فقط برای بازبینی روی گوشی می‌مانند.",7);
        EditText ids=input(explicit,"سرشماره یا نام دقیق بانک","TejaratBank",item.senders,true,true,512);
        caption(explicit,"چند فرستنده را با ویرگول جدا کن. نام یا شماره باید دقیقاً با پیام بانک یکی باشد.",7);
        block(explicit,button("افزودن فرستندهٔ بانک تجارت",R.drawable.i_bank,BRAND,WASH,()->{
            String old=value(ids);
            if(!old.toLowerCase(Locale.ROOT).contains("tejaratbank"))ids.setText(old.isEmpty()?"TejaratBank":old+",TejaratBank");
        }),8);
        label(c,"قالب تشخیص واریز",14,INK,true,13);
        segments(c,MODES,item.mode,x->item.mode=x);
        LinearLayout words=box(false);
        boolean expanded=!item.include.isEmpty()||!item.exclude.isEmpty();
        block(c,button("شرط کلمهٔ کلیدی",R.drawable.i_filter,BRAND,WASH,()->{
            words.setVisibility(words.getVisibility()==View.GONE?View.VISIBLE:View.GONE);
        }),12);
        block(c,words,0);words.setVisibility(expanded?View.VISIBLE:View.GONE);
        EditText includes=input(words,"شامل عبارت‌های اختیاری","مثلاً بلو، تجارت",item.include,false,false,180);
        segments(words,new String[]{"یکی از عبارت‌ها","همهٔ عبارت‌ها"},item.allWords?1:0,x->item.allWords=x==1);
        EditText excludes=input(words,"به‌جز عبارت‌های اختیاری","مثلاً آزمایشی، هدیه",item.exclude,false,false,180);
        caption(words,"عبارت‌ها را با ویرگول جدا کن. شرط‌ها فقط واریزهای معتبر را محدود می‌کنند. برای حذف شرط، کادر را خالی کن.",8);
        block(content,conditions,0);
        c=card(conditions,14,15);label(c,"شرایط دریافت",16,BRAND,true,0);
        segments(c,new String[]{"هر دو سیم","سیم ۱","سیم ۲"},item.sim,x->item.sim=x);
        caption(c,"اگر گوشی شمارهٔ سیم‌کارت را گزارش نکند، فقط گزینهٔ «هر دو سیم» کار می‌کند.",9);
        LinearLayout limits=block(c,box(true),0);
        LinearLayout a=add(limits,box(false),0,WRAP,0,1);gap(limits,10);
        LinearLayout b=add(limits,box(false),0,WRAP,0,1);
        EditText min=input(a,"حداقل ریال","بدون حد",item.min==0?"":fa(item.min),false,false,19);
        EditText max=input(b,"حداکثر ریال","بدون حد",item.max==0?"":fa(item.max),false,false,19);
        min.setInputType(InputType.TYPE_CLASS_NUMBER);max.setInputType(InputType.TYPE_CLASS_NUMBER);
        min.setTypeface(normal);max.setTypeface(normal);
        label(c,"ساعت کاری",14,INK,true,14);
        LinearLayout hours=block(c,box(true),7);
        TextView start=add(hours,txt("",16,BRAND,true),0,WRAP,0,1);start.setContentDescription("شروع ساعت کاری");
        add(hours,txt("  تا  ",14,DIM,false),WRAP,WRAP,0,0);
        TextView end=add(hours,txt("",16,BRAND,true),0,WRAP,0,1);end.setContentDescription("پایان ساعت کاری");
        timePicker(start,item.start,x->item.start=x);timePicker(end,item.end,x->item.end=x);
        caption(c,"ساعت شروع و پایان یکسان یعنی تمام شبانه‌روز.",9);
        c=card(content,14,15);label(c,"مقصد و قالب ارسال",16,BRAND,true,0);
        boolean[] online={draft==null||!item.encrypted.isEmpty()||!shared.isEmpty()};
        LinearLayout host=box(false);
        block(c,route,0);block(c,routeNote,0);
        caption(routeNote,"فقط روی گوشی • ارسال شبکه برای این فیلتر غیرفعال است.",9);
        segments(route,new String[]{"فقط روی گوشی","وب‌هوک HTTPS"},online[0]?1:0,x->{online[0]=x==1;host.setVisibility(online[0]?View.VISIBLE:View.GONE);});
        block(route,host,0);host.setVisibility(online[0]?View.VISIBLE:View.GONE);
        showMode.run();
        EditText url=input(host,"آدرس خصوصی ربات",item.domain.isEmpty()?"https://…":item.domain,"",true,false,2048);
        url.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        url.setTypeface(normal);
        if(!shared.isEmpty()){url.setText(shared);caption(host,"دامنهٔ لینک اشتراک‌گذاری‌شده\n"+Delivery.host(shared),8);}
        if(!item.domain.isEmpty())caption(host,"برای حفظ آدرس قبلی، کادر را خالی بگذار. مقصد فعلی\n"+item.domain,7);
        segments(host,new String[]{"الفی بات","JSON"},item.format,x->item.format=x);
        caption(host,"الفی بات مبلغ، فرستنده و زمان را می‌گیرد. در قالب JSON فقط مبلغ به ریال، زمان و شناسهٔ رویداد ارسال می‌شود.",11);
        block(host,button("آزمون اتصال",R.drawable.i_link,GREEN,PALE,()->probe(value(url),item,item.format)),10);
        caption(c,"هم‌رسانی دستی مبلغ از تاریخچه با تلگرام، پیامک یا ایمیل هم ممکن است.",10);
        primary(content,"ذخیرهٔ اتصال",R.drawable.i_ok,()->{
            item.name=value(name);
            if(!item.direct){
                item.senders=item.anySender?"":value(ids);
                item.include=value(includes);item.exclude=value(excludes);
            }
            if(!Rule.validWords(item.include)){error(includes,"هر عبارت باید حداقل دو حرف و بدون عدد باشد.");return;}
            if(!Rule.validWords(item.exclude)){error(excludes,"هر عبارت باید حداقل دو حرف و بدون عدد باشد.");return;}
            if(item.name.isEmpty()){error(name,"نام فیلتر را بنویس.");return;}
            if(!item.direct&&!item.anySender)for(String s:item.senders.split("[,،\\n]",-1))if(Deposit.sender(s).isEmpty()){
                error(ids,"نام لاتین یا شمارهٔ دقیق فرستنده را وارد کن.");return;
            }
            if(!item.direct){item.min=amount(min);item.max=amount(max);}
            if(item.min<0){error(min,"حداقل مبلغ معتبر نیست.");return;}
            if(item.max<0||(item.max!=0&&item.max<item.min)){error(max,"حداکثر باید برابر یا بیشتر از حداقل باشد.");return;}
            boolean send=!item.anySender&&online[0];
            String dest=send?value(url):"";
            if(send&&(!dest.isEmpty()||item.encrypted.isEmpty())&&Delivery.host(dest).isEmpty()){
                error(url,"آدرس معتبر با https:// وارد کن.");return;
            }
            if(item.anySender&&!item.encrypted.isEmpty()){
                ask("تغییر به ثبت محلی","برای حفظ آدرس قبلی، فیلتر جدیدی بساز. با ادامه، آدرس و سرشماره‌های این فیلتر حذف می‌شوند.","حذف مقصد و ادامه",()->{
                    item.encrypted="";item.domain="";online[0]=false;
                    change(()->{List<Rule> fresh=store.rules();fresh.set(idx,item);store.save(fresh);},"ثبت محلی ذخیره شد");
                });return;
            }
            if(!item.valid()){toast("نام یا مشخصات فیلتر معتبر نیست.");return;}
            if(idx<0&&rules.size()>=30){toast("حداکثر ۳۰ فیلتر قابل ذخیره است.");return;}
            Runnable apply=()->change(()->{
                if(!send){item.encrypted="";item.domain="";}
                else if(!dest.isEmpty()){item.encrypted=Vault.seal(dest);item.domain=Delivery.host(dest);}
                List<Rule> fresh=store.rules();
                if(idx>=0)fresh.set(idx,item);else fresh.add(item);
                store.save(fresh);
            },"اتصال ذخیره شد");
            if(send&&!dest.isEmpty())ask("تأیید مقصد","این فیلتر بعد از روشن کردن پایش، اطلاعات واریز را به این سرور می‌فرستد\n\n"+Delivery.host(dest)+"\n\nاز آدرس ربات خودت استفاده کن.","ذخیره",apply);
            else apply.run();
        });
        if(idx>=0)block(content,button("حذف فیلتر",R.drawable.i_trash,RED,PINK,()->ask("حذف فیلتر","فیلتر «"+item.name+"» حذف شود؟","حذف",()->change(()->{
            List<Rule> fresh=store.rules();fresh.remove(idx);store.save(fresh);
        },"فیلتر حذف شد"))),10);
    }

    void lab(){
        LinearLayout c=card(content,3,15);
        label(c,"آزمایش تشخیص مبلغ",17,INK,true,0);
        caption(c,"نمونه‌ای انتخاب کن یا متن ساختگی خودت را وارد کن. این صفحه چیزی ذخیره یا ارسال نمی‌کند.",6);
        EditText input=input(c,"متن نمونه","پیام واریز",Deposit.SAMPLES[0],false,true,4096);
        input.setMinLines(4);input.setMaxLines(8);
        LinearLayout samples=block(c,box(true),12);
        String[] names={"بلو","تجارت","برداشت","رمز","واریز شد","واریز وجه"};
        LinearLayout result=block(content,box(false),14);pad(result,17,16);
        Runnable run=()->{
            result.removeAllViews();
            Deposit d=Deposit.parse(value(input));
            boolean valid=d!=null;
            result.setBackground(bg(valid?PALE:SAND,18));
            label(result,valid?"واریز شناسایی شد":"پیام رد شد",16,valid?GREEN:GOLD,true,0);
            if(valid){
                label(result,money(d.rials),23,INK,true,6);
                if(d.rials%10==0)caption(result,fa(String.format(Locale.US,"%,d",d.rials/10))+" تومان",3);
                caption(result,"قالب  "+MODES[d.type],5);
                label(result,Deposit.alfiText(d.type,d.rials),14,INK,false,6).setTextDirection(View.TEXT_DIRECTION_LTR);
            }
            else label(result,"مبلغ واریز معتبر و یکتا پیدا نشد یا پیام حاوی عبارت حساس بود.",14,INK,false,6);
        };
        for(int i=0;i<names.length;i++){
            if(i==3)samples=block(c,box(true),6);
            int n=i;if(i%3!=0)gap(samples,5);
            TextView t=add(samples,txt(names[i],13,BRAND,true),0,WRAP,0,1);
            t.setBackground(bg(WASH,12));t.setGravity(Gravity.CENTER);t.setMinHeight(dp(48));
            tap(t,()->{input.setText(Deposit.SAMPLES[n]);run.run();});
        }
        input.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int a,int b,int c){result.removeAllViews();result.setBackground(null);}
            public void afterTextChanged(Editable s){}
        });
        primary(c,"بررسی روی گوشی",R.drawable.i_flask,run);
        run.run();
        if(!rules.isEmpty()){
            LinearLayout test=card(content,14,15);
            label(test,"آزمون مسیر واریز",16,INK,true,0);
            EditText from=input(test,"فرستندهٔ نمونه (اختیاری)","مثلاً نام بانک","",true,false,40);
            int[] choice={0,0};
            Calendar now=Calendar.getInstance();
            choice[1]=now.get(Calendar.HOUR_OF_DAY)*60+now.get(Calendar.MINUTE);
            segments(test,new String[]{"نامشخص","سیم ۱","سیم ۲"},0,x->choice[0]=x);
            label(test,"زمان دریافت نمونه",14,INK,true,12);
            TextView hour=label(test,"",15,BRAND,true,5);
            timePicker(hour,choice[1],x->choice[1]=x);
            LinearLayout matches=box(false);
            primary(test,"نمایش نتیجهٔ فیلترها",R.drawable.i_filter,()->{
                matches.removeAllViews();
                run.run();
                String raw=value(input);
                Deposit sample=Deposit.parse(raw);
                for(Rule r:rules){
                    boolean yes=r.matches(value(from),choice[0],choice[1],sample)&&r.keywords(raw);
                    String outcome=!r.enabled?"خاموش":yes?"تطبیق دارد":"تطبیق ندارد";
                    label(matches,r.name+"  •  "+outcome,14,yes?GREEN:DIM,true,10);
                }
                scroll.post(()->scroll.fullScroll(View.FOCUS_DOWN));
            });
            block(test,matches,0);
        }
        note("آزمون محلی هیچ اطلاعاتی به سرور نمی‌فرستد و موجودی ربات را تغییر نمی‌دهد.",R.drawable.i_shield);
    }
    String status(String s) {
        switch(s){
            case "review":return "بازبینی محلی";
            case "unreachable":return "عدم اتصال";
            case "ok":return "تحویل به سرور";case "queued":return "در صف";case "sending":return "در حال ارسال";
            case "unknown":return "نتیجه نامعلوم";case "failed":return "خطای سرور";case "local":return "روی گوشی";
            case "expired":return "منقضی";default:return "لغو شده";
        }
    }
    void entry(JSONObject o) {
        String s=Store.state(o);
        LinearLayout c=card(content,11,14);LinearLayout h=block(c,box(true),0);
        add(h,txt(money(o.optLong("amount")),16,INK,true),0,WRAP,0,1);
        boolean ok=s.matches("local|ok"),wait=s.matches("queued|sending");
        add(h,badge(status(s),ok?GREEN:wait?BRAND:GOLD,ok?PALE:wait?WASH:SAND),WRAP,WRAP,0,0);
        android.icu.text.SimpleDateFormat df=new android.icu.text.SimpleDateFormat("d MMMM، HH:mm",new Locale("fa","IR"));
        String when=df.format(new Date(o.optLong("at")));
        int template=o.optInt("template",0);
        String bank=template==Deposit.BLU?"بلو":template==Deposit.STANDARD?"واریز عادی":"";
        caption(c,o.optString("name")+"  •  "+when+(bank.isEmpty()?"":"  •  "+bank),8);
        if(s.equals("ok"))caption(c,"پاسخ موفق سرور دریافت شد. نتیجهٔ فاکتور را در ربات بررسی کن.",5);
        if(!o.optString("domain").isEmpty())caption(c,o.optString("domain")+(o.has("http")?"   HTTP "+o.optInt("http"):""),3);
        block(c,button("اشتراک‌گذاری مبلغ",R.drawable.i_share,BRAND,WASH,()->{
            String summary="اعلان واریز "+money(o.optLong("amount"))+"\n"+when+"\nبرای بررسی، بدون تأیید بانکی";
            try{startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,summary),"انتخاب برنامه"));}
            catch(Exception e){toast("برنامه‌ای برای اشتراک‌گذاری پیدا نشد.");}
        }),10);
    }
    void history(){
        JSONArray data=store.events();
        LinearLayout list=box(false);
        Runnable render=()->{
            list.removeAllViews();
            for(int i=data.length()-1;i>=0;i--){
                JSONObject o=data.optJSONObject(i);String s=Store.state(o);
                if(historyMode==1&&!s.matches("ok|local"))continue;
                if(historyMode==2&&!s.matches("failed|unknown|expired|review|unreachable"))continue;
                LinearLayout target=content;content=list;entry(o);content=target;
            }
            if(list.getChildCount()==0) {
                LinearLayout target=content;content=list;empty(R.drawable.i_history,"موردی پیدا نشد","پس از آغاز پایش، وضعیت واریزهای منطبق با فیلتر در این بخش ثبت می‌شود.");content=target;
            }
        };
        segments(content,new String[]{"همه","ثبت‌شده","نیاز به بررسی"},historyMode,x->{historyMode=x;render.run();});
        note("تحویل به سرور یعنی دریافت پاسخ موفق وب‌هوک. تأیید فاکتور را در خود ربات بررسی کن.",R.drawable.i_shield);
        block(content,list,0);render.run();
        if(data.length()>0)block(content,button("پاک کردن تاریخچه",R.drawable.i_trash,RED,PINK,()->ask("پاک کردن تاریخچه","همهٔ موارد به‌جز ارسال‌های در جریان و در صف پاک شوند؟","پاک کردن",()->work(store::clearHistory,"تاریخچه پاک شد",2))),16);
    }

    void settings(){
        LinearLayout c=card(content,2,0);
        row(c,R.drawable.i_link,"پروکسی‌ها و VPN",ProxySettings.status(this),BRAND,WASH,()->startActivity(new Intent(this,ProxyScreen.class)));
        line(c);
        row(c,R.drawable.i_shield,"هسته و اتصال Xray",XRoutes.summary(this),BRAND,WASH,()->startActivity(new Intent(this,XScreen.class)));
        line(c);
        row(c,R.drawable.i_send,"اس ام اس فوروارد تلگرام",AlertJob.enabled(this)?"تنظیم شده • بدون متن پیامک":"خاموش • انتخاب فرستنده‌ها",BRAND,WASH,()->startActivity(new Intent(this,AlertScreen.class)));
        line(c);
        row(c,R.drawable.i_eye,"اعلان وضعیت پایش",MonitoringNotice.allowed(this)?
            (store.on()?"فعال • بدون نمایش اطلاعات واریز":"با شروع پایش نمایش داده می‌شود"):"برای فعال کردن بزن",BRAND,WASH,this::showNoticeOptions);
        line(c);
        row(c,R.drawable.i_sms,"مجوز دریافت پیامک",store.permission()?"فعال":"صادر نشده",BRAND,WASH,this::permission);
        line(c);row(c,R.drawable.i_shield,"پایش پس‌زمینه",MonitorService.status(this),BRAND,WASH,()->{
            if(!MonitoringNotice.allowed(this)){showNoticeOptions();return;}
            if(store.on())Store.IO.execute(()->MonitorService.ensure(store));
            ask("پایش پس‌زمینه","با روشن بودن پایش و اعلان، بستن صفحه نباید بررسی واریزها را قطع کند. در HyperOS اگر اعلان ناپدید می‌شود، در اطلاعات برنامه، باتری را روی «بدون محدودیت» بگذار و اجرای خودکار پس‌زمینه را بررسی کن. بعد از توقف اجباری، برنامه را دوباره باز کن.","اطلاعات برنامه",this::appInfo);
        });
        line(c);row(c,R.drawable.i_flask,"آزمون محلی","نمونه‌های بلو، تجارت و برداشت",GREEN,PALE,()->go(4));
        line(c);row(c,R.drawable.i_gear,"اطلاعات برنامه","باز کردن تنظیمات اندروید",BRAND,WASH,this::appInfo);
        title("انتقال به گوشی جدید");
        c=card(content,10,0);
        row(c,R.drawable.i_save,"پشتیبان‌گیری از فیلترها","بدون نشانی خصوصی ربات",BRAND,WASH,()->document(true));
        line(c);
        row(c,R.drawable.i_upload,"بازیابی از فایل","افزودن به‌صورت خاموش و محلی",BRAND,WASH,()->document(false));
        note("فایل شامل نام فیلتر، سرشماره و شرط‌هاست. مجوز، آدرس سرور و تاریخچه منتقل نمی‌شوند.",R.drawable.i_lock);
        title("حریم خصوصی");
        c=card(content,11,15);
        label(c,"واریزبان  •  نسخهٔ آزمایشی ۱٫۰  •  ۱۱",15,INK,true,0);
        caption(c,"حداکثر ۲۰۰ رویداد روی گوشی نگهداری می‌شود. فقط واریزهای منطبق با فرستنده و شرط‌های شما ثبت می‌شوند. متن اصلی پیامک نگهداری نمی‌شود.",8);
        caption(c,"اگر شبکه قطع باشد، ارسال تا پنج دقیقه در صف می‌ماند. ارسال نامطمئن تکرار نمی‌شود. تطبیق مبلغ به‌تنهایی برای تأیید پرداخت کافی نیست.",8);
        caption(c,"قلم وزیرمتن، اثر صابر راستی‌کردار و مشارکت‌کنندگان • SIL OFL 1.1",9);
    }
    void document(boolean export){
        if(export&&rules.isEmpty()){toast("هنوز فیلتری برای پشتیبان‌گیری نداری.");return;}
        Intent i=new Intent(export?Intent.ACTION_CREATE_DOCUMENT:Intent.ACTION_OPEN_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE).setType(export?"application/json":"*/*");
        if(export)i.putExtra(Intent.EXTRA_TITLE,"Varizban-filters.json");
        try{startActivityForResult(i,export?41:42);}catch(Exception e){toast("فایل‌گزین سیستم در دسترس نیست.");}
    }
    @Override protected void onActivityResult(int request,int result,Intent i){
        super.onActivityResult(request,result,i);
        if(result!=RESULT_OK||i==null||i.getData()==null)return;
        Uri uri=i.getData();
        if(!"content".equals(uri.getScheme())){toast("فایل نامعتبر است.");return;}
        if(request==41)work(()->{
            try(OutputStream out=getContentResolver().openOutputStream(uri,"wt")){
                out.write(Rule.encode(store.rules(),true).getBytes(StandardCharsets.UTF_8));
            }
        },"فیلترها ذخیره شدند",3);
        if(request==42)Store.IO.execute(()->{
            try(InputStream in=getContentResolver().openInputStream(uri)){
                ByteArrayOutputStream data=new ByteArrayOutputStream();
                byte[] buf=new byte[4096];int n;
                while((n=in.read(buf))!=-1){if(data.size()+n>100000)throw new IOException();data.write(buf,0,n);}
                List<Rule> read=Rule.decode(data.toString("UTF-8"),true);
                if(read.isEmpty()||read.size()+store.rules().size()>30)throw new IOException();
                runOnUiThread(()->{
                    if(!isFinishing()&&!isDestroyed()&&page==3)
                    ask("بازیابی فیلترها",fa(read.size())+" فیلتر خاموش، بدون آدرس سرور، به فیلترهای موجود اضافه شود؟","بازیابی",()->change(()->{
                        List<Rule> fresh=store.rules();fresh.addAll(read);store.save(fresh);
                    },"فیلترها بازیابی شدند"));
                });
            }catch(Exception e){runOnUiThread(()->toast("فایل نامعتبر است یا تعداد فیلترها از ۳۰ بیشتر می‌شود."));}
        });
    }
}
