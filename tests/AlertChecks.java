package ir.varizban.app;

import android.app.job.*;
import java.util.concurrent.TimeUnit;
import org.json.JSONObject;

// Execute the real queue code with in-memory Android services and a capture-only transport.
final class AlertChecks {
    static int checks;
    static void ok(boolean value){
        if(!value)throw new AssertionError("alert case "+(checks+1));
        checks++;
    }
    static JSONObject payload(JobWorkItem item)throws Exception{
        return new JSONObject(Vault.open(item.getIntent().getStringExtra("sealed")));
    }
    static void run(AlertJob job,JobWorkItem item)throws Exception{
        JobParameters params=new JobParameters(item);
        job.onStartJob(params);
        AlertJob.IO.submit(()->{}).get(5,TimeUnit.SECONDS);
        ok(params.complete&&!params.failed);
    }
    public static void main(String[] args)throws Exception {
        try{
            AlertJob job=new AlertJob();
            job.permission=true;
            Store store=new Store(job);
            store.setOn(true);
            long now=System.currentTimeMillis();
            Deposit deposit=Deposit.parse(Deposit.SAMPLES[0]);
            AlertJob.onEvent(store,"DemoBank",deposit,now);
            ok(job.scheduler.alerts.isEmpty());

            JSONObject settings=new JSONObject().put("token","99999:"+"x".repeat(32)).put("chat","123456").put("list","");
            AlertJob.save(job,settings,true);
            AlertJob.onEvent(store,"DemoBank",deposit,now);
            JobWorkItem old=job.scheduler.alerts.remove();
            ok(payload(old).getLong("amount")==0&&!payload(old).has("origin"));
            run(job,old);
            ok(ProxySettings.forms.remove(0).endsWith("text=پیامک جدید"));

            AlertJob.save(job,settings.put("list","DemoBank").put(AlertJob.ANY_SENDERS,false),true);
            AlertJob.onEvent(store,"OtherBank",deposit,now);
            ok(job.scheduler.alerts.isEmpty());
            AlertJob.onEvent(store,"demobank",deposit,now);
            JobWorkItem matched=job.scheduler.alerts.remove();
            ok(!payload(matched).has("origin")&&payload(matched).getInt("index")==1);
            run(job,matched);
            ok(ProxySettings.forms.remove(0).contains("<blockquote>DemoBank</blockquote>\nواریز شناسایی شد\n123,450 ریال"));

            AlertJob.save(job,settings.put("list","").put(AlertJob.ANY_SENDERS,true),true);
            AlertJob.onEvent(store,"OtherBank",deposit,now);
            JobWorkItem any=job.scheduler.alerts.remove();
            ok(payload(any).getString("origin").equals("OtherBank")&&payload(any).getLong("amount")==123450);
            run(job,any);
            ok(ProxySettings.forms.remove(0).contains("<blockquote>OtherBank</blockquote>\nواریز شناسایی شد\n123,450 ریال"));
            AlertJob.onEvent(store,"OtherBank",Deposit.parse(Deposit.SAMPLES[3]),now);
            JobWorkItem generic=job.scheduler.alerts.remove();
            ok(!payload(generic).has("origin")&&payload(generic).getLong("amount")==0);
            run(job,generic);
            ok(ProxySettings.forms.remove(0).endsWith("text=پیامک جدید"));

            AlertJob.onEvent(store,"OtherBank",deposit,now);
            JobWorkItem stale=job.scheduler.alerts.remove();
            AlertJob.onEvent(store,"OtherBank",deposit,now);
            AlertJob.save(job,settings.put("chat","123457"),true);
            ok(job.scheduler.alerts.isEmpty());
            run(job,stale);
            ok(ProxySettings.forms.isEmpty());
            AlertJob.onEvent(store,"OtherBank",deposit,now-Store.TTL-1000);
            run(job,job.scheduler.alerts.remove());
            ok(ProxySettings.forms.isEmpty());
            AlertJob.onEvent(store,"OtherBank",deposit,now);
            MonitoringNotice.allowed=false;
            run(job,job.scheduler.alerts.remove());
            AlertJob.onEvent(store,"OtherBank",deposit,now);
            ok(ProxySettings.forms.isEmpty()&&job.scheduler.alerts.isEmpty());
            MonitoringNotice.allowed=true;
            for(int i=4;i<=5;i++){
                Deposit sample=Deposit.parse(Deposit.SAMPLES[i]);
                AlertJob.onEvent(store,"NewBank",sample,now);
                run(job,job.scheduler.alerts.remove());
                String form=ProxySettings.forms.remove(0);
                ok(form.contains("<blockquote>NewBank</blockquote>")&&form.contains(i==4?"350,000":"450,000"));
                ok(!form.contains("مانده"));
            }
            ok(AlertJob.result(401).contains("توکن")&&AlertJob.result(403).contains("Start"));
            ok(AlertJob.failure(new java.net.SocketTimeoutException()).contains("مهلت"));
            AlertJob.onEvent(store,"OtherBank",deposit,now);
            store.setOn(false);
            ok(job.scheduler.alerts.isEmpty());
            AlertJob.save(job,null,false);
            ok(!AlertJob.enabled(job)&&!AlertJob.read(job).has("token"));
            System.out.println("PASS "+checks+" alert queue checks (synthetic events, no network).");
        }finally{
            AlertJob.IO.shutdownNow();
            Store.IO.shutdownNow();
        }
    }
}
