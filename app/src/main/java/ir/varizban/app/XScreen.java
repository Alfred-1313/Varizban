package ir.varizban.app;

import android.content.*;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;

public final class XScreen extends Ui {
    private XRoutes.Profiles profiles;
    private boolean busy,editing,loaded,visible,coreReady;
    private TextView banner,sub,progress;
    private EditText config;
    private Future<?> work;
    private XTransfer transfer;
    private ProgressBar bar;
    private LinearLayout downloadPanel,pauseButton;
    private TextView pauseLabel;
    private String downloadStep;
    private int downloadPercent;
    private int probeTarget;
    private String probeHost(){
        return probeTarget==1?"api.telegram.org":probeTarget==2?"github.com":XRoutes.target(this);
    }
    private final Handler timer=new Handler(Looper.getMainLooper());
    private String message="";
    private boolean failed;
    private final Map<String,String> pings=new HashMap<>();
    private String pendingPing;
    private final Runnable tick=new Runnable(){
        public void run(){
            if(!visible||isFinishing()||isDestroyed())return;
            if(!editing&&banner!=null)refreshStatus();
            timer.postDelayed(this,2000);
        }
    };
    public void onCreate(Bundle b){
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        setup();screen(7,"هسته و اتصال Xray");progress=caption(content,"",15);
        load();
    }
    protected void onResume(){super.onResume();visible=true;timer.removeCallbacks(tick);timer.post(tick);}
    protected void onPause(){visible=false;timer.removeCallbacks(tick);super.onPause();}
    protected void onDestroy(){if(transfer!=null)transfer.cancel();if(work!=null)work.cancel(true);super.onDestroy();}
    public void onBackPressed(){navigateBack();}
    void navigateBack(){
        if(transfer!=null){
            ask("دانلود در جریان است","با خروج، دانلود لغو و فایل ناقص پاک می‌شود.","لغو و خروج",()->{
                if(transfer!=null)transfer.cancel();finish();
            });
            return;
        }
        if(editing&&!busy){draw();return;}finish();
    }
    void go(int ignored){navigateBack();}
    private void refreshStatus(){
        banner.setText(XRoutes.summary(this));
        long t=XRoutes.lastCheck;
        sub.setText(XRoutes.enabled(this)&&t!=0?
           "آخرین بررسی  •  "+fa(new java.text.SimpleDateFormat("HH:mm:ss",Locale.US).format(new Date(t)))+"  •  اجرا هنگام درخواست":
           "برای وب‌هوک و تلگرام واریزبان. هسته هنگام نیاز اجرا می‌شود و بعد از درخواست بسته می‌شود.");
    }
    interface Task { String run()throws Exception; }
    private boolean locked(){
        if(busy){toast("کمی صبر کن تا عملیات تمام شود.");return true;}
        return false;
    }
    private void report(String text){
        runOnUiThread(()->{
            if(!busy||isDestroyed()||isFinishing())return;
            progress.setVisibility(View.VISIBLE);progress.setTextColor(BRAND);progress.setText(text);
        });
    }
    private void run(String text,Task task,Runnable done){
        if(locked())return;
        busy=true;report(text);
        if(!editing)scroll.scrollTo(0,0);
        else scroll.post(()->scroll.fullScroll(View.FOCUS_DOWN));
        work=XRoutes.CONTROL.submit(()->{
            String outcome;boolean error=true;
            try{outcome=task.run();error=false;}
            catch(XProfile.Problem|XEngine.Failure e){outcome=e.getMessage();}
            catch(NoRouteToHostException e){outcome="ارتباط امن از این مسیر برقرار نشد. سرور، درگاه و دسترسی مقصد را بررسی کن.";}
            catch(SocketTimeoutException e){outcome="مهلت اتصال تمام شد. وضعیت شبکه را بررسی کن.";}
            catch(UnknownHostException e){outcome="نام میزبان پیدا نشد. اینترنت و DNS را بررسی کن.";}
            catch(Exception e){outcome="عملیات کامل نشد. شبکه، دسترسی به فایل و فضای گوشی را بررسی کن.";}
            String status=outcome;boolean bad=error;
            runOnUiThread(()->{
                if(isDestroyed()||isFinishing())return;
                boolean cancelled=transfer!=null&&transfer.cancelled();
                transfer=null;
                busy=false;failed=bad;message=status;
                if(cancelled){message="دانلود لغو شد. هستهٔ نصب‌شده تغییر نکرد.";failed=false;draw();return;}
                if(pendingPing!=null){
                    String stamp=fa(new java.text.SimpleDateFormat("HH:mm:ss",Locale.US).format(new Date()));
                    pings.put(pendingPing,(bad?"ناموفق":status)+"  •  "+stamp);
                    pendingPing=null;
                }
                progress.setText(status);progress.setVisibility(View.VISIBLE);progress.setTextColor(bad?RED:GREEN);
                if(!bad)done.run();
                else if(!loaded){
                    primary(content,"تلاش دوباره",R.drawable.i_history,this::load);
                    if(XRoutes.enabled(this))block(content,button("قطع اتصال",R.drawable.i_pause,RED,PINK,this::disconnect),10);
                }else if(!editing)draw();
                else scroll.post(()->scroll.fullScroll(View.FOCUS_DOWN));
            });
        });
    }
    private void load(){
        run("بررسی فایل‌های هسته و خواندن فهرست …",()->{
            profiles=new XRoutes.Profiles(this);
            XCore.file(this);loaded=true;
            return XCore.rollback(this)?"هستهٔ جدید سالم نبود. نسخهٔ قبلی فعال شد.":"";
        },this::draw);
    }
    private void hideKeys(){
        if(getCurrentFocus()!=null)getSystemService(android.view.inputmethod.InputMethodManager.class)
              .hideSoftInputFromWindow(getCurrentFocus().getWindowToken(),0);
    }
    private void draw(){
        hideKeys();editing=false;config=null;
        screen(7,"هسته و اتصال Xray");
        LinearLayout panel=block(content,box(false),2);panel.setBackground(bg(BRAND,22));pad(panel,17,15);
        LinearLayout head=block(panel,box(true),0);
        add(head,badge("XRAY",BRAND,WHITE),WRAP,WRAP,0,0);gap(head,10);
        banner=add(head,txt("",16,WHITE,true),0,WRAP,0,1);
        sub=label(panel,"",13,0xffeeedff,false,9);refreshStatus();
        XRoutes.Item item=profiles.find(profiles.active);
        if(item!=null)label(panel,"منتخب  •  "+item.name,14,MINT,true,10);
        boolean on=XRoutes.enabled(this);
        if(item!=null||on){
            LinearLayout actions=block(panel,box(true),12);
            add(actions,button(on?"قطع اتصال":"اتصال",on?R.drawable.i_pause:R.drawable.i_play,INK,on?WHITE:MINT,()->{
                if(on)disconnect();else probe(true);
            }),0,WRAP,0,1);
            gap(actions,9);
            add(actions,button("آزمون مسیر",R.drawable.i_flask,BRAND,WASH,()->probe(false)),0,WRAP,0,1);
        }
        progress=label(content,message,14,failed?RED:GREEN,true,9);
        if(message.isEmpty())progress.setVisibility(View.GONE);
        downloadPanel=card(content,10,12);
        bar=add(downloadPanel,new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal),FILL,12,0,0);
        bar.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);bar.setMax(100);
        bar.setProgressTintList(android.content.res.ColorStateList.valueOf(BRAND));
        LinearLayout buttons=block(downloadPanel,box(true),8);
        pauseButton=add(buttons,button("مکث",0,BRAND,WASH,()->{
            if(transfer==null||transfer.cancelled())return;
            transfer.pause(!transfer.paused());
            renderProgress();
        }),0,WRAP,0,1);
        pauseLabel=(TextView)pauseButton.getChildAt(0);
        gap(buttons,8);
        add(buttons,button("لغو دانلود",0,RED,PINK,()->{
            if(transfer!=null){transfer.cancel();progress.setText("در حال لغو دانلود …");}
        }),0,WRAP,0,1);
        downloadPanel.setVisibility(View.GONE);
        caption(content,"مقصد آزمون اتصال و پینگ",12);
        segments(content,new String[]{"خودکار","تلگرام","GitHub"},probeTarget,x->probeTarget=x);
        primary(content,"افزودن پیکربندی",R.drawable.i_plus,()->{if(canEdit())editor(null);});
        if(profiles.list.isEmpty())note("یک لینک VLESS، Trojan، VMess یا Shadowsocks یا یک خروجی JSON از فایل یا متن وارد کن.",R.drawable.i_file);
        else{
            title("پیکربندی‌ها  ·  "+fa(profiles.list.size()));
            for(XRoutes.Item profile:profiles.list)entry(profile);
        }
        title("نسخهٔ هسته");
        LinearLayout c=card(content,10,14);
        String arch;
        try{arch=XCore.abi();}catch(Exception e){arch="—";}
        version(c,"نصب‌شده",XCore.version(this)+"  ·  "+arch);
        version(c,"آخرین پایدار",XRoutes.prefs(this).getString("latest","—"));
        caption(c,"منبع رسمی  •  GitHub / XTLS / Xray-core",8);
        LinearLayout updates=block(c,box(true),12);
        add(updates,button("بررسی نسخه",0,BRAND,WASH,()->{
            if(locked())return;
            run("بررسی آخرین نسخه در GitHub …",()->{
                XRelease r=XUpdate.latest(this);
                return XRelease.compare(r.tag,XCore.version(this))>0?"نسخهٔ جدید موجود است.":"هسته به‌روز است.";
            },this::draw);
        }),0,WRAP,0,1);
        gap(updates,8);
        add(updates,button("دریافت و بررسی",0,WHITE,BRAND,this::update),0,WRAP,0,1);
        if(XUpdate.file(this).exists()&&!XRoutes.prefs(this).getString("pendingSha","").isEmpty())primary(c,"نصب با تأیید اندروید",R.drawable.i_upload,this::install);
        caption(c,"فایل رسمی با SHA-256 بررسی می‌شود. برای فعال شدن نسخهٔ جدید، بستهٔ یکپارچه و هم‌امضای واریزبان باید منتشر شده باشد.",10);
        note("اگر این برنامه از VPN گوشی عبور کند، آن مسیر اولویت دارد. با قطع Xray، روش انتخابی بخش «پروکسی‌ها و VPN» برمی‌گردد.",R.drawable.i_shield);
        note("اتصال فقط پس از آزمون امن میزبان فعال می‌شود. تنظیمات برنامه‌های دیگر تغییر نمی‌کند.",R.drawable.i_lock);
    }
    private void version(LinearLayout parent,String name,String value){
        LinearLayout line=block(parent,box(true),6);
        add(line,txt(name,14,DIM,false),0,WRAP,0,1);
        TextView text=add(line,txt(value,14,INK,true),WRAP,WRAP,0,0);text.setTextDirection(View.TEXT_DIRECTION_LTR);
    }
    private boolean canEdit(){
        if(locked())return false;
        if(XRoutes.enabled(this)){toast("برای تغییر پیکربندی‌ها ابتدا اتصال Xray را قطع کن.");return false;}
        return true;
    }
    private void entry(XRoutes.Item item){
        boolean selected=profiles.active.equals(item.id);
        LinearLayout c=card(content,10,13);
        label(c,item.name,16,INK,true,0);
        String ping=pings.get(item.id);
        if(ping!=null)label(c,ping,13,ping.startsWith("ناموفق")?RED:GREEN,true,6);
        LinearLayout actions=block(c,box(true),10);
        add(actions,button(selected?"منتخب":"انتخاب",0,selected?GREEN:BRAND,selected?PALE:WASH,()->{
            if(selected||!canEdit())return;
            change(item,item,false);
        }),0,WRAP,0,1);
        gap(actions,7);
        add(actions,button("پینگ",0,BRAND,WASH,()->ping(item)),0,WRAP,0,1);
        gap(actions,7);
        add(actions,button("ویرایش",0,INK,PAPER,()->{if(canEdit())editor(item);}),0,WRAP,0,1);
        gap(actions,7);
        ImageView del=add(actions,square(R.drawable.i_trash,RED,PINK,49),49,49,0,0);
        del.setContentDescription("حذف پیکربندی");
        tap(del,()->{if(canEdit())ask("حذف پیکربندی","این مورد از فهرست گوشی پاک شود؟","حذف",()->change(item,null,true));});
    }
    private void change(XRoutes.Item old,XRoutes.Item next,boolean delete){
        run("اعتبارسنجی و ذخیره …",()->{
            XRoutes.Profiles updated=new XRoutes.Profiles(this);
            if(next!=null){
                XEngine.check(XCore.file(this),XProfile.parse(next.raw));
                for(XRoutes.Item i:updated.list)if(!i.id.equals(next.id)&&i.name.equals(next.name))
                    throw new XEngine.Failure("نام تکراری است. نام دیگری انتخاب کن.");
                updated.active=next.id;
            }
            if(old==null)updated.list.add(next);
            else{
                XRoutes.Item found=updated.find(old.id);
                if(found==null)throw new IOException();
                if(delete)updated.list.remove(found);else updated.list.set(updated.list.indexOf(found),next);
            }
            updated.save(this);profiles=updated;
            return delete?"پیکربندی حذف شد.":"پیکربندی معتبر است و انتخاب شد.";
        },()->{if(old!=null)pings.remove(old.id);draw();});
    }
    private void editor(XRoutes.Item old){
        editing=true;message="";screen(7,old==null?"افزودن پیکربندی":"ویرایش پیکربندی");
        LinearLayout c=card(content,3,15);
        EditText name=input(c,"نام نمایشی","مثلاً مسیر اول",old==null?"":old.name,false,false,40);
        config=input(c,"لینک یا JSON","vless://  trojan://  vmess://  ss://  {…}",old==null?"":old.raw,true,true,XProfile.MAX+1);
        config.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        config.setTypeface(normal);config.setTextDirection(View.TEXT_DIRECTION_LTR);
        config.setGravity(Gravity.LEFT|Gravity.TOP);config.setMinLines(4);config.setMaxLines(9);
        block(c,button("ورود از فایل",R.drawable.i_file,BRAND,WASH,()->{
            if(locked())return;
            try{startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*").addCategory(Intent.CATEGORY_OPENABLE),94);}
            catch(Exception e){toast("فایل‌گزین در دسترس نیست.");}
        }),9);
        caption(c,"یک لینک یا یک خروجی JSON از نوع VLESS، Trojan، VMess یا Shadowsocks. ورودی، مسیریابی سفارشی و فایل جانبی پذیرفته نمی‌شوند.",9);
        progress=label(c,"",14,RED,true,10);progress.setVisibility(View.GONE);
        primary(c,"بررسی و ذخیره",R.drawable.i_save,()->{
            if(locked())return;
            String title=name.getText().toString().trim(),raw=config.getText().toString().trim();
            if(title.isEmpty()||title.matches("(?s).*[\\p{Cc}\\u202a-\\u202e\\u2066-\\u2069].*")){toast("یک نام معتبر بنویس.");return;}
            hideKeys();
            change(old,new XRoutes.Item(old==null?UUID.randomUUID().toString():old.id,title,raw),false);
        });
        block(c,button("آزمون بدون ذخیره",R.drawable.i_flask,BRAND,WASH,()->{hideKeys();probe(false);}),9);
        note("پیکربندی روی این گوشی رمزگذاری می‌شود. فقط از منابع مورد اعتماد وارد کن و اطلاعات محرمانه را در نام ننویس.",R.drawable.i_lock);
    }
    protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request!=94||result!=RESULT_OK||data==null||data.getData()==null||!editing)return;
        Uri uri=data.getData();
        if(!"content".equals(uri.getScheme()))return;
        String[] value={""};
        run("خواندن فایل …",()->{
            try{value[0]=XRelease.read(getContentResolver().openInputStream(uri),XProfile.MAX*3).replaceFirst("^\\uFEFF","").trim();}
            catch(Exception e){throw new XEngine.Failure("فایل باز نشد یا بیش از اندازه بزرگ است.");}
            if(value[0].length()>XProfile.MAX)throw XProfile.invalid();
            return "فایل وارد شد. پیش از ذخیره آن را بررسی کن.";
        },()->config.setText(value[0]));
    }
    private void disconnect(){
        if(locked())return;
        run("قطع اتصال …",()->{XRoutes.disconnect(this);return "Xray قطع شد. روش قبلی اتصال فعال است.";},()->{if(loaded)draw();else finish();});
    }
    private void ping(XRoutes.Item item){
        if(locked())return;
        String host=probeHost();
        ask("پینگ پیکربندی","زمان برقراری ارتباط امن از این مسیر تا میزبان زیر سنجیده می‌شود. زمان راه‌اندازی هسته در پینگ حساب نمی‌شود. مسیر فعال تغییر نمی‌کند و مبلغی ارسال نمی‌شود.\n\n"+host,
            "گرفتن پینگ",()->{
                if(locked())return;
                pendingPing=item.id;
                long revision=XRoutes.generation();
                scroll.scrollTo(0,0);
                run("در حال سنجش پینگ …",()->{
                    long ms=XRoutes.connect(this,host,false,revision,item.raw);
                    return "پینگ TLS  •  "+fa(ms)+" میلی‌ثانیه";
                },this::draw);
            });
    }
    private void probe(boolean activate){
        if(locked())return;
        String host=probeHost();
        String raw=editing?config.getText().toString().trim():null;
        String detail=activate?"پس از موفقیت، ارسال‌های بعدی واریزبان از این مسیر عبور می‌کنند. اگر سرور قطع شود، مسیر مستقیم جایگزین نمی‌شود.":"تنظیمات اتصال تغییر نمی‌کند.";
        ask(activate?"فعال‌سازی Xray":"آزمون ارتباط امن","فقط اتصال TLS به میزبان زیر بررسی می‌شود. مبلغ، متن پیام و نشانی خصوصی ارسال نمی‌شوند.\n"+host+"\n\n"+detail,"شروع آزمون",()->{
            long rev=XRoutes.generation();
            run("بررسی هسته و ارتباط امن …",()->{
                long ms=XRoutes.connect(this,host,activate,rev,raw);
                return "اتصال امن از Xray موفق بود  •  پینگ "+fa(ms)+" میلی‌ثانیه";
            },()->{if(!editing)draw();else scroll.post(()->scroll.fullScroll(View.FOCUS_DOWN));});
        });
    }
    private void renderProgress(){
        if(transfer==null||transfer.cancelled()||isDestroyed()||isFinishing())return;
        boolean paused=transfer.paused();
        downloadPanel.setVisibility(View.VISIBLE);
        pauseButton.setVisibility(downloadPercent>=0&&downloadPercent<100?View.VISIBLE:View.GONE);
        pauseLabel.setText(paused?"ادامه":"مکث");
        bar.setIndeterminate(downloadPercent<0);
        if(downloadPercent>=0)bar.setProgress(downloadPercent);
        String label=(paused?"دانلود متوقف است":downloadStep)+(downloadPercent<0?"":"  "+fa(downloadPercent)+"٪");
        bar.setContentDescription(label);
        progress.setVisibility(View.VISIBLE);progress.setTextColor(BRAND);progress.setText(label);
    }
    private void update(){
        if(locked())return;
        ask("دریافت فایل رسمی","فایل هسته برای معماری این گوشی دریافت و بررسی می‌شود. اگر نسخه جدید باشد، بستهٔ به‌روزرسانی واریزبان نیز بررسی می‌شود. نصب نهایی با تأیید توست.","دریافت",()->{
            scroll.scrollTo(0,0);
            if(locked())return;
            XTransfer current=new XTransfer((step,pct)->runOnUiThread(()->{
                downloadStep=step;downloadPercent=pct;renderProgress();
            }));
            transfer=current;downloadStep="ارتباط با GitHub …";downloadPercent=-1;renderProgress();
            run("ارتباط با GitHub …",()->{
                coreReady=XUpdate.prepare(this,current);
                return coreReady?"بستهٔ تأییدشده آمادهٔ نصب است.":"هسته به‌روز است. فایل اجرایی با نسخهٔ رسمی GitHub یکسان است.";
            },this::draw);
        });
    }
    private void install(){
        if(locked())return;
        if(!getPackageManager().canRequestPackageInstalls()){
            ask("اجازهٔ نصب به‌روزرسانی","برای نصب بستهٔ تأییدشده، در تنظیمات اجازهٔ نصب از واریزبان را بررسی کن و دوباره «نصب» را بزن.","تنظیمات",()->{
                try{startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,Uri.parse("package:"+getPackageName())));}
                catch(Exception e){toast("تنظیمات نصب در دسترس نیست.");}
            });return;
        }
        run("بررسی نهایی …",()->{XUpdate.verifyInstall(this);return "نتیجهٔ نصب را در اندروید بررسی کن.";},()->{
            try{startActivity(new Intent(Intent.ACTION_VIEW).setDataAndType(XUpdate.uri(),"application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));}
            catch(Exception e){toast("نصب‌کنندهٔ اندروید در دسترس نیست.");}
        });
    }
}
