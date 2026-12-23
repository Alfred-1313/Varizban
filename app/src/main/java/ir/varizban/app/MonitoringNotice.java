package ir.varizban.app;

import android.app.*;
import android.content.*;

/** Shows the state of SMS monitoring. No SMS details or destination names are exposed. */
public final class MonitoringNotice extends BroadcastReceiver {
    static final String CHANNEL="monitoring";
    static final String STOP="ir.varizban.app.ASK_STOP";
    static final int ID=408;

    static boolean allowed(Context app){
        NotificationManager manager=app.getSystemService(NotificationManager.class);
        NotificationChannel channel=manager.getNotificationChannel(CHANNEL);
        return manager.areNotificationsEnabled()&&
             (channel==null||channel.getImportance()!=NotificationManager.IMPORTANCE_NONE);
    }
    static void refresh(Store store){
        Context app=store.app;
        try{
            NotificationManager manager=app.getSystemService(NotificationManager.class);
            if(!store.on()||!allowed(app)){
                app.stopService(new Intent(app,MonitorService.class));
                manager.cancel(ID);
                return;
            }
            manager.notify(ID,create(store,MonitorService.running));
        }catch(RuntimeException ignored){
            // Denied notifications must not interfere with the user's monitoring settings.
        }
    }
    static Notification create(Store store,boolean live){
            Context app=store.app;
            NotificationManager manager=app.getSystemService(NotificationManager.class);
            NotificationChannel channel=new NotificationChannel(CHANNEL,"وضعیت پایش",NotificationManager.IMPORTANCE_LOW);
            channel.setDescription("نمایش وضعیت بررسی پیامک‌های جدید در واریزبان");
            channel.setShowBadge(false);
            manager.createNotificationChannel(channel);
            int destinations=0;
            for(Rule rule:store.rules())if(rule.enabled&&!rule.encrypted.isEmpty())destinations++;
            String info=destinations==0?"فقط روی گوشی":Ui.fa(destinations)+" مقصد فعال";
            if(AlertJob.enabled(app))info=destinations==0?"اس ام اس فوروارد تلگرام":info+" و اس ام اس فوروارد تلگرام";
            int flags=PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE;
            PendingIntent open=PendingIntent.getActivity(app,0,new Intent(app,MainActivity.class)
                .setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),flags);
            PendingIntent stop=PendingIntent.getActivity(app,1,new Intent(app,MainActivity.class)
                .setAction(STOP).setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),flags);
            return new Notification.Builder(app,CHANNEL)
                .setSmallIcon(R.drawable.i_shield).setColor(0xff5144c9)
                .setContentTitle(live?"پایش واریزها فعال است":"برای بررسی اجرای پس‌زمینه، واریزبان را باز کن")
                .setContentText("بررسی پیامک‌های جدید  •  "+info)
                .setVisibility(Notification.VISIBILITY_PRIVATE)
                .setOngoing(true).setShowWhen(false).setOnlyAlertOnce(true)
                .setCategory(Notification.CATEGORY_STATUS).setContentIntent(open)
                .addAction(new Notification.Action.Builder(null,"توقف پایش",stop).build())
                .build();
    }
    @Override public void onReceive(Context c,Intent intent){
        if(!Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())&&
           !Intent.ACTION_MY_PACKAGE_REPLACED.equals(intent.getAction()))return;
        PendingResult pending=goAsync();
        Store.IO.execute(()->{
            try{MonitorService.ensure(new Store(c));}
            finally{pending.finish();}
        });
    }
}
