package ir.varizban.app;

import android.os.*;
import android.text.InputType;
import android.view.*;
import android.widget.*;
import org.json.JSONObject;

public final class AlertScreen extends Ui {
    private boolean busy;
    private EditText token,chat,senders;
    private TextView testResult,lastStatus;
    private final android.content.SharedPreferences.OnSharedPreferenceChangeListener onStatus=(p,key)->{
        if("status".equals(key)&&lastStatus!=null)lastStatus.setText("آخرین رویداد  •  "+p.getString("status","—"));
    };
    private boolean filter;
    private JSONObject settings;
    public void onCreate(Bundle b){
        super.onCreate(b);getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);setup();
        screen(8,"اس ام اس فوروارد تلگرام");
        caption(content,"خواندن تنظیمات …",12);
        AlertJob.IO.execute(()->{
            try{settings=AlertJob.read(this);runOnUiThread(()->{if(!isDestroyed()&&!isFinishing())draw();});}
            catch(Exception e){runOnUiThread(()->{
                caption(content,"تنظیمات رمزگذاری‌شده باز نشد.",10);
                primary(content,"حذف تنظیمات تلگرام",R.drawable.i_trash,this::remove);
            });}
        });
    }
    void go(int ignored){finish();}
    void navigateBack(){finish();}
    protected void onResume(){
        super.onResume();
        AlertJob.prefs(this).registerOnSharedPreferenceChangeListener(onStatus);
        if(settings!=null&&!busy&&lastStatus!=null)onStatus.onSharedPreferenceChanged(AlertJob.prefs(this),"status");
    }
    protected void onPause(){AlertJob.prefs(this).unregisterOnSharedPreferenceChangeListener(onStatus);super.onPause();}
    private void draw(){
        screen(8,"اس ام اس فوروارد تلگرام");
        boolean active=AlertJob.enabled(this);
        LinearLayout header=block(content,box(false),2);header.setBackground(bg(BRAND,22));pad(header,16,15);
        String status=!active?"خاموش":!new Store(this).on()?"منتظر شروع پایش":!MonitoringNotice.allowed(this)?"اعلان اندروید خاموش است":"فعال";
        label(header,"وضعیت ارسال  •  "+status,17,WHITE,true,0);
        label(header,"متن پیامک، رمز و کد ورود به تلگرام ارسال نمی‌شوند. فعال‌سازی این بخش مستقل از وب‌هوک پرداخت است.",13,0xffedeaff,false,7);
        lastStatus=null;
        if(active){
            String last=AlertJob.prefs(this).getString("status","هنوز نتیجه‌ای ثبت نشده");
            lastStatus=label(header,"آخرین رویداد  •  "+last,13,MINT,true,7);
            block(header,button("خاموش کردن اس ام اس فوروارد تلگرام",R.drawable.i_pause,BRAND,WHITE,()->save(settings,false)),10);
        }
        if(active&&(!new Store(this).on()||!MonitoringNotice.allowed(this)))
            primary(content,"بررسی مجوزها و شروع پایش در خانه",R.drawable.i_play,()->{
                startActivity(new android.content.Intent(this,MainActivity.class).setFlags(android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP));finish();
            });
        LinearLayout c=card(content,14,14);
        label(c,"اتصال به چت خصوصی خودت",16,INK,true,0);
        caption(c,"ابتدا در چت ربات خودت Start را بزن. فقط شناسهٔ عددی چت خصوصی پذیرفته می‌شود.",6);
        token=input(c,"توکن ربات",settings.has("token")?"برای حفظ توکن ذخیره‌شده خالی بگذار":"Bot token","",true,false,120);
        token.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        token.setTypeface(normal);
        chat=input(c,"شناسهٔ چت","Chat ID",settings.optString("chat",""),true,false,16);
        chat.setInputType(InputType.TYPE_CLASS_NUMBER);chat.setTypeface(normal);
        String list=settings.optString("list","");
        filter=!AlertTemplate.anySender(list,settings.optBoolean(AlertJob.ANY_SENDERS,false));
        label(c,"از کدام فرستنده‌ها اعلان بگیری؟",15,INK,true,12);
        if(settings.has("token")&&list.isEmpty()&&!settings.has(AlertJob.ANY_SENDERS))
            caption(c,"تنظیم قبلی فقط «پیامک جدید» می‌فرستد. برای دریافت خلاصهٔ واریز، یکی از دو حالت را انتخاب و ذخیره کن.",6);
        LinearLayout optional=box(false);
        TextView help=txt("",13,DIM,false);
        Runnable refresh=()->{
            optional.setVisibility(filter?View.VISIBLE:View.GONE);
            help.setText((filter?"فقط از فرستنده‌های فهرست زیر اعلان می‌گیری.":"از همهٔ فرستنده‌ها اعلان می‌گیری، حتی اگر شمارهٔ بانک عوض شود.")
                +"\nبرای واریز شناسایی‌شده، نام یا شمارهٔ معتبر در نقل‌قول می‌آید و مبلغ زیر آن. در سایر موارد فقط «پیامک جدید» می‌بینی.");
        };
        segments(c,new String[]{"با فیلتر شماره","بدون فیلتر شماره"},filter?0:1,x->{filter=x==0;refresh.run();});
        block(c,help,10);block(c,optional,0);
        senders=input(optional,"فرستنده‌های مجاز","TejaratBank",filter?list:settings.optString("savedList",""),true,true,480);
        caption(optional,"حداقل یک نام لاتین یا شماره وارد کن. تا ۳۰ فرستنده را با ویرگول جدا کن.",6);
        refresh.run();
        caption(c,"آزمون فقط یک پیام ثابت می‌فرستد. برای شروع ارسال خودکار باید تنظیمات را جداگانه ذخیره کنی.",9);
        block(c,button("آزمون تلگرام",R.drawable.i_flask,BRAND,WASH,()->confirm(true)),12);
        testResult=label(c,"",14,BRAND,true,8);testResult.setVisibility(View.GONE);
        primary(c,"ذخیره و فعال‌سازی",R.drawable.i_ok,()->confirm(false));
        if(settings.has("token"))block(content,button("حذف تنظیمات تلگرام",R.drawable.i_trash,RED,PINK,this::remove),12);
        note("برای ارسال، پایش خانه و اعلان وضعیت اندروید باید روشن باشند. قطع پایش، ارسال اس ام اس فوروارد تلگرام را هم متوقف می‌کند.",R.drawable.i_shield);
    }
    private void remove(){ask("پاک کردن اتصال","تنظیمات و صف اس ام اس فوروارد تلگرام حذف شود؟ وب‌هوک و فیلترها تغییر نمی‌کنند.","حذف",()->save(null,false));}
    private void save(JSONObject obj,boolean enabled){
        if(busy)return;busy=true;
        Store.IO.execute(()->{
            boolean success=true;
            try{AlertJob.save(this,obj,enabled);}catch(Exception ignored){success=false;}
            boolean ok=success;
            runOnUiThread(()->{
                busy=false;if(isDestroyed()||isFinishing())return;
                if(!ok){toast("ذخیره انجام نشد.");return;}
                settings=obj==null?new JSONObject():obj;
                draw();toast(enabled?"ذخیره شد. وضعیت پایش را در خانه بررسی کن.":"اس ام اس فوروارد تلگرام خاموش شد.");
            });
        });
    }
    private void confirm(boolean test){
        if(busy)return;
        String key=token.getText().toString().trim();
        if(key.isEmpty())key=settings.optString("token","");
        String recipient=Deposit.latin(chat.getText().toString().trim());
        String list=filter?Deposit.latin(senders.getText().toString().trim()):"";
        if(!AlertTemplate.valid(key,recipient)){toast("توکن و شناسهٔ عددی چت خصوصی را بررسی کن.");return;}
        try{
            if(!test&&filter&&AlertTemplate.senders(list).isEmpty())throw new IllegalArgumentException();
            JSONObject obj=new JSONObject().put("token",key).put("chat",recipient).put("list",list)
                .put(AlertJob.ANY_SENDERS,!filter);
            if(!filter){
                String saved=settings.optString("savedList",settings.optString("list",""));
                if(!saved.isEmpty())obj.put("savedList",saved);
            }
            String desc=test?"فقط «آزمون اعلان واریزبان» به چت زیر ارسال شود؟":
                (filter?"فقط از فرستنده‌های مجاز اعلان بگیری؟":"از همهٔ فرستنده‌ها، حتی شماره‌های جدید، اعلان بگیری؟")
                +"\nبرای واریزهای شناسایی‌شده، نام یا شمارهٔ معتبر و مبلغ به این چت می‌رود. برای سایر پیامک‌ها فقط «پیامک جدید» ارسال می‌شود.";
            ask("تأیید چت خصوصی",desc+"\n\n"+recipient+"\n\nفقط چت خودت را تأیید کن.",test?"ارسال آزمون":"فعال‌سازی",()->{
                if(!test){save(obj,true);return;}
                busy=true;testResult.setVisibility(View.VISIBLE);testResult.setTextColor(BRAND);
                testResult.setText("در حال آزمون • "+ProxySettings.status(this));
                scroll.post(()->scroll.fullScroll(View.FOCUS_DOWN));
                AlertJob.IO.execute(()->{
                    int code=0;String info;
                    try{
                        code=AlertJob.send(this,obj,AlertTemplate.TEST,()->!isFinishing()&&!isDestroyed());
                        info=code==200?"پیام آزمایشی ارسال شد. آزمون تنظیمات را ذخیره نمی‌کند.":AlertJob.result(code);
                    }catch(Exception e){info=AlertJob.failure(e);}
                    String result=info;boolean ok=code==200;
                    runOnUiThread(()->{
                        busy=false;
                        if(isDestroyed()||isFinishing())return;
                        testResult.setTextColor(ok?GREEN:RED);testResult.setText(result);
                        scroll.post(()->scroll.fullScroll(View.FOCUS_DOWN));
                    });
                });
            });
        }catch(Exception ignored){toast("یک یا چند سرشمارهٔ معتبر وارد کن.");}
    }
}
