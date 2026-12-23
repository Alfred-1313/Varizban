package ir.varizban.app;

import android.Manifest;
import android.content.*;
import android.content.pm.PackageManager;
import android.app.job.*;
import java.util.*;
import java.util.concurrent.*;
import java.security.MessageDigest;
import java.nio.charset.StandardCharsets;
import org.json.*;

final class Store {
    static final ExecutorService IO=Executors.newSingleThreadExecutor();
    static final int JOB=407;
    static final long TTL=300_000;
    final Context app;
    final SharedPreferences p;
    Store(Context c){
        app=c.getApplicationContext();
        p=app.getSharedPreferences("variz",Context.MODE_PRIVATE);
    }
    boolean permission(){return app.checkSelfPermission(Manifest.permission.RECEIVE_SMS)==PackageManager.PERMISSION_GRANTED;}
    boolean on(){return p.getBoolean("on",false)&&permission();}
    List<Rule> rules(){
        try{return Rule.decode(p.getString("filters","{\"varizban\":1,\"rules\":[]}"),false);}
        catch(Exception e){return new ArrayList<>();}
    }
    JSONArray events(){
        try{return new JSONArray(p.getString("events","[]"));}
        catch(Exception e){return new JSONArray();}
    }
    static String hash(String data) throws Exception {
        byte[] bytes=MessageDigest.getInstance("SHA-256").digest(data.getBytes(StandardCharsets.UTF_8));
        StringBuilder s=new StringBuilder();
        for(byte b:bytes)s.append(Integer.toHexString((b&255)|256).substring(1));
        return s.toString();
    }
    static String state(JSONObject item) {
        String s=item.optString("s");
        long age=System.currentTimeMillis()-item.optLong("at");
        if(s.equals("queued")&&(age>TTL||age<0))return "expired";
        if(s.equals("sending")&&age>60000)return "unknown";
        return s;
    }
    void setOn(boolean on) throws Exception {
        if(on && !permission())throw new IllegalStateException();
        SharedPreferences.Editor edit=p.edit().putBoolean("on",on);
        if(!on) {
            app.getSystemService(JobScheduler.class).cancel(JOB);
            app.getSystemService(JobScheduler.class).cancel(AlertJob.ID);
            JSONArray a=events();
            for(int i=0;i<a.length();i++){
                JSONObject o=a.getJSONObject(i);
                if(o.optString("s").equals("queued"))o.put("s","cancelled");
            }
            edit.putString("events",a.toString());
        }
        if(!edit.commit())throw new IllegalStateException();
        MonitoringNotice.refresh(this);
    }
    // Any routing change closes the previous queue before the user reconfirms the targets.
    void save(List<Rule> rules) throws Exception {
        if(rules.size()>30)throw new IllegalArgumentException();
        for(Rule r:rules)if(!r.valid())throw new IllegalArgumentException();
        String value=Rule.encode(rules,false);
        setOn(false);
        if(!p.edit().putString("filters",value).commit())throw new IllegalStateException();
    }
    void schedule(){
        if(!on())return;
        JSONArray a=events();
        for(int i=0;i<a.length();i++){
            if(!state(a.optJSONObject(i)).equals("queued"))continue;
            JobScheduler scheduler=app.getSystemService(JobScheduler.class);
            if(scheduler.getPendingJob(JOB)==null)
                scheduler.schedule(new JobInfo.Builder(JOB,new ComponentName(app,SendJob.class))
                    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setMinimumLatency(0).build());
            return;
        }
    }
    void receive(Deposit d,String sender,int slot,long smsAt,long at,String localText) throws Exception {
        if(!on()||d==null||smsAt<=0||Math.abs(at-smsAt)>TTL)return;
        MonitoringNotice.refresh(this);
        Calendar date=Calendar.getInstance(); date.setTimeInMillis(at);
        int minute=date.get(Calendar.HOUR_OF_DAY)*60+date.get(Calendar.MINUTE);
        String id=hash(Deposit.sender(sender)+"|"+smsAt+"|"+d.rials);
        JSONArray a=events();
        JSONObject recent=new JSONObject(p.getString("recent","{}"));
        for(Iterator<String> it=recent.keys();it.hasNext();)if(recent.optLong(it.next())<at-2*TTL)it.remove();
        for(int i=0;i<a.length();i++){
            JSONObject o=a.getJSONObject(i);
            if(o.optLong("at")>=at-2*TTL)recent.put(o.getString("key"),o.optLong("at"));
        }
        int added=0;
        boolean routed=false;
        List<Rule> selected=rules();
        selected.sort(Comparator.comparingInt(r->r.anySender?1:0));
        for(Rule r:selected) {
            if(!r.matches(sender,slot,minute,d)||!r.keywords(localText))continue;
            if(r.anySender&&(routed||added!=0||!r.encrypted.isEmpty()))continue;
            if(!r.anySender)routed=true;
            String target="local";
            if(!r.encrypted.isEmpty())target=Vault.open(r.encrypted);
            String key=hash(id+"|"+target);
            if(recent.has(key))continue;
            recent.put(key,at);added++;
            a.put(new JSONObject().put("key",key).put("at",at).put("smsAt",smsAt).put("amount",d.rials).put("slot",slot)
              .put("rule",r.id).put("name",r.name).put("sender",r.encrypted.isEmpty()?"":sender).put("domain",r.domain)
              .put("template",d.type).put("direct",r.direct).put("s",r.anySender?"review":r.encrypted.isEmpty()?"local":"queued"));
        }
        if(added==0)return;
        int remaining=200;
        for(int i=a.length()-1;i>=0;i--){
            if(!state(a.getJSONObject(i)).matches("queued|sending") && --remaining<0)a.remove(i);
        }
        if(!p.edit().putString("events",a.toString()).putString("recent",recent.toString()).commit())throw new IllegalStateException();
        schedule();
    }
    private void storeLog(JSONArray a) {
        if(!p.edit().putString("events",a.toString()).commit())throw new IllegalStateException();
    }
    void clearHistory() throws Exception {
        JSONArray keep=new JSONArray(), a=events();
        for(int i=0;i<a.length();i++) {
            JSONObject o=a.getJSONObject(i);
            if(state(o).matches("queued|sending"))keep.put(o);
        }
        storeLog(keep);
        p.edit().remove("receiveError").apply();
    }
    // Scans, reservations and completions share the same writer as incoming SMS.
    private JSONObject claim(SendJob job) throws Exception {
        JSONArray a=events();
        for(int i=0;i<a.length();i++){
            if(!on()||job.stopped)return null;
            JSONObject o=a.getJSONObject(i);
            if(!o.optString("s").equals("queued"))continue;
            if(!state(o).equals("queued")){
                o.put("s","expired"); storeLog(a); continue;
            }
            // Reserve durably before POST. Never replay a request with an ambiguous outcome.
            o.put("s","sending"); storeLog(a);
            return o;
        }
        return null;
    }
    private boolean complete(JSONObject item) throws Exception {
        item.remove("sender");
        JSONArray a=events();
        for(int i=0;i<a.length();i++){
            if(a.getJSONObject(i).getString("key").equals(item.getString("key"))){
                a.put(i,item);storeLog(a);return true;
            }
        }
        return false;
    }
    void drain(SendJob job) throws Exception {
        while(on()&&!job.stopped){
            final JSONObject o=IO.submit(()->claim(job)).get();
            if(o==null)return;
            try{
                Rule r=null;
                for(Rule candidate:rules())if(candidate.id.equals(o.getString("rule")))r=candidate;
                if(r==null||r.anySender||!r.enabled||o.optBoolean("direct",false)!=r.direct)throw new IllegalStateException();
                String url=Vault.open(r.encrypted);
                if(!hash(hash(Deposit.sender(o.getString("sender"))+"|"+o.getLong("smsAt")+"|"+o.getLong("amount"))+"|"+url).equals(o.getString("key"))||
                    !r.domain.equals(Delivery.host(url))||!on()||job.stopped) {
                    o.put("s","cancelled");
                }else {
                    int http=Delivery.post(ProxySettings.route(app,()->on()&&!job.stopped&&state(o).equals("sending")&&System.currentTimeMillis()-o.optLong("at")<=TTL),url,r.format,o.optInt("template",Deposit.STANDARD),o.getLong("amount"),o.getString("sender"),o.getLong("at"),o.getString("key"));
                    o.put("s",http>=200&&http<300?"ok":"failed").put("http",http);
                }
            }catch(java.net.NoRouteToHostException e){o.put("s","unreachable");}
            catch(Exception e){o.put("s","unknown");}
            IO.submit(()->complete(o)).get();
        }
    }
}
