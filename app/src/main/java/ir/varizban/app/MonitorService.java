package ir.varizban.app;

import android.app.*;
import android.content.*;
import android.os.*;

/** User-visible monitoring only. SMS delivery still belongs to the system receiver. */
public final class MonitorService extends Service {
    static volatile boolean running;
    static void ensure(Store store){
        Context app=store.app;
        if(!store.on()||!MonitoringNotice.allowed(app)){
            MonitoringNotice.refresh(store);
            return;
        }
        if(running){MonitoringNotice.refresh(store);return;}
        try{app.startForegroundService(new Intent(app,MonitorService.class));}
        catch(RuntimeException denied){MonitoringNotice.refresh(store);}
    }
    @Override public IBinder onBind(Intent intent){return null;}
    @Override public int onStartCommand(Intent intent,int flags,int id){
        Store store=new Store(this);
        try{
            if(store.on()&&MonitoringNotice.allowed(this)){
                startForeground(MonitoringNotice.ID,MonitoringNotice.create(store,true));
                running=true;
                Store.IO.execute(store::schedule);
                return START_STICKY;
            }
        }catch(RuntimeException denied){/* The settings screen reports a stopped service. */}
        stopSelf(id);
        return START_NOT_STICKY;
    }
    @Override public void onDestroy(){
        running=false;
        stopForeground(STOP_FOREGROUND_REMOVE);
        super.onDestroy();
    }
    static String status(Context c){
        if(!new Store(c).on())return "پایش خاموش است";
        if(!MonitoringNotice.allowed(c))return "نمایش اعلان وضعیت را مجاز کن";
        if(Build.VERSION.SDK_INT>=28&&c.getSystemService(ActivityManager.class).isBackgroundRestricted())
            return "اندروید اجرای پس‌زمینه را محدود کرده است";
        return running?"پایش پس‌زمینه فعال است":"سرویس اجرا نشده • برای بررسی بزن";
    }
}
