package ir.varizban.app;

import android.app.job.*;
import android.content.*;
import java.net.URL;
import java.util.*;
import java.util.concurrent.*;
import org.json.JSONObject;

public final class AlertJob extends JobService {
    static final int ID=409;
    static final String ANY_SENDERS="allDepositSenders";
    static final ExecutorService IO=Executors.newSingleThreadExecutor(ProxyTransport.worker);
    volatile boolean stopped;
    static SharedPreferences prefs(Context c){return c.getSharedPreferences("variz_alerts",MODE_PRIVATE);}
    static boolean enabled(Context c){return prefs(c).getBoolean("enabled",false);}
    static void status(Context c,String message){
        prefs(c).edit().putString("status",message).apply();
    }
    static String result(int code){
        if(code==200)return "ارسال شد";
        if(code==401||code==404)return "توکن ربات را بررسی کن";
        if(code==400||code==403)return "شناسهٔ چت، Start و مسدود نبودن ربات را بررسی کن";
        if(code==429)return "تلگرام ارسال را موقتاً محدود کرده است";
        return "پاسخ تلگرام "+Ui.fa(code);
    }
    static String failure(Exception e){
        if(e instanceof java.net.NoRouteToHostException)return "اتصال مسیر انتخابی برقرار نشد. پروکسی یا Xray را بررسی کن";
        if(e instanceof java.net.SocketTimeoutException)return "مهلت ارتباط با تلگرام تمام شد";
        if(e instanceof java.net.UnknownHostException)return "نشانی تلگرام پیدا نشد. اینترنت و DNS را بررسی کن";
        if(e instanceof javax.net.ssl.SSLException)return "اتصال امن به تلگرام تأیید نشد";
        return "پاسخ قطعی دریافت نشد. دسترسی این برنامه به تلگرام را بررسی کن";
    }
    static String revision(Context c){return prefs(c).getString("revision","");}
    static JSONObject read(Context c)throws Exception{
        String box=prefs(c).getString("settings","");
        return box.isEmpty()?new JSONObject():new JSONObject(Vault.open(box));
    }
    static void save(Context c,JSONObject settings,boolean enabled)throws Exception{
        String encrypted=settings==null?"":Vault.seal(settings.toString());
        c.getSystemService(JobScheduler.class).cancel(ID);
        if(!prefs(c).edit().clear().putString("revision",UUID.randomUUID().toString())
            .putString("settings",encrypted).putBoolean("enabled",enabled).commit())throw new java.io.IOException();
        MonitoringNotice.refresh(new Store(c));
    }
    static void onEvent(Store store,String sender,Deposit d,long time){
        Context c=store.app;
        if(!enabled(c)||!store.on()||!MonitoringNotice.allowed(c))return;
        try{
            String revision=revision(c);
            JSONObject settings=read(c);
            AlertTemplate alert=AlertTemplate.forEvent(settings.getString("list"),settings.optBoolean(ANY_SENDERS,false),sender,d);
            if(alert==null){status(c,"فرستنده در فهرست مجاز نبود");return;}
            JSONObject data=new JSONObject().put("index",alert.index).put("amount",alert.amount);
            if(!alert.origin.isEmpty())data.put("origin",alert.origin);
            String summary=Vault.seal(data.toString());
            Intent work=new Intent().putExtra("at",time).putExtra("revision",revision).putExtra("sealed",summary);
            JobInfo job=new JobInfo.Builder(ID,new ComponentName(c,AlertJob.class))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setMinimumLatency(0).build();
            status(c,"در صف • در انتظار شبکه و اجرای اندروید");
            if(c.getSystemService(JobScheduler.class).enqueue(job,new JobWorkItem(work))==JobScheduler.RESULT_FAILURE)
                status(c,"ثبت در صف انجام نشد");
        }catch(Exception e){prefs(c).edit().putString("status","تنظیمات اعلان را بررسی کن").apply();}
    }
    static int send(Context app,JSONObject cfg,AlertTemplate alert,java.util.function.BooleanSupplier guard)throws Exception{
        String token=cfg.getString("token"),chat=cfg.getString("chat");
        if(!AlertTemplate.valid(token,chat))throw new IllegalArgumentException();
        byte[] form=alert.form(chat,cfg.getString("list"),cfg.optBoolean(ANY_SENDERS,false));
        return ProxySettings.route(app,guard).request(new URL("https://api.telegram.org/bot"+token+"/sendMessage"),0,form,null);
    }
    public boolean onStartJob(JobParameters p){
        stopped=false;
        IO.execute(()->{
            try{
                Store store=new Store(this);
                while(!stopped){
                    JobWorkItem item=p.dequeueWork();
                    if(item==null)return; // Android completes the job on an empty dequeue.
                    Intent event=item.getIntent();
                    String rev=event.getStringExtra("revision");
                    long age=System.currentTimeMillis()-event.getLongExtra("at",0);
                    if(item.getDeliveryCount()==1&&age>=0&&age<=Store.TTL&&store.on()&&enabled(this)&&revision(this).equals(rev)&&MonitoringNotice.allowed(this)){
                        String status;
                        try{
                            JSONObject summary=new JSONObject(Vault.open(event.getStringExtra("sealed")));
                            AlertTemplate alert=new AlertTemplate(summary.getInt("index"),summary.getLong("amount"),summary.optString("origin",""));
                            int result=send(this,read(this),alert,
                                ()->!stopped&&store.on()&&enabled(this)&&revision(this).equals(rev)&&MonitoringNotice.allowed(this));
                            status=result(result);
                        }catch(Exception e){status=failure(e);}
                        if(revision(this).equals(rev))status(this,status);
                    }else if(revision(this).equals(rev)&&enabled(this))
                        status(this,age>Store.TTL?"مهلت پنج‌دقیقه‌ای تمام شد":"ارسال متوقف شد");
                    if(!stopped)p.completeWork(item);
                }
            }catch(RuntimeException ignored){if(!stopped)jobFinished(p,false);}
        });
        return true;
    }
    public boolean onStopJob(JobParameters p){stopped=true;return false;}
}
