package ir.varizban.app;

import android.content.*;
import android.net.*;
import java.net.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicLong;
import org.json.*;

final class XRoutes {
    static final AtomicLong REV=new AtomicLong();
    static final Set<XEngine> running=ConcurrentHashMap.newKeySet();
    static final ExecutorService CONTROL=Executors.newSingleThreadExecutor(ProxyTransport.worker);
    static volatile long lastCheck;
    static volatile boolean passed;
    static long generation(){return REV.get();}
    static SharedPreferences prefs(Context app){return app.getSharedPreferences("xray_v1",Context.MODE_PRIVATE);}
    static boolean enabled(Context app){return prefs(app).getBoolean("enabled",false);}
    static boolean online(Context app){
        ConnectivityManager cm=app.getSystemService(ConnectivityManager.class);
        NetworkCapabilities nc=cm.getNetworkCapabilities(cm.getActiveNetwork());
        return nc!=null&&nc.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
    }
    static String summary(Context app){
        if(!enabled(app))return "قطع • "+XCore.version(app);
        if(ProxySettings.vpn(app))return "VPN گوشی در اولویت است";
        if(!online(app))return "شبکه در دسترس نیست";
        if(!running.isEmpty())return "در حال برقراری ارتباط";
        if(lastCheck==0)return "انتخاب شده • نیاز به آزمون";
        return passed?"فعال • آخرین اتصال موفق":"فعال • آخرین اتصال ناموفق";
    }
    static final class Item {
        String id,name,raw;
        Item(String id,String name,String raw){this.id=id;this.name=name;this.raw=raw;}
    }
    static class Profiles {
        String active;
        List<Item> list=new ArrayList<>();
        Profiles(Context app)throws Exception{
            SharedPreferences p=prefs(app);
            active=p.getString("active","");
            String sealed=p.getString("profiles","");
            if(sealed.isEmpty())return;
            JSONArray a=new JSONArray(Vault.open(sealed));
            for(int i=0;i<a.length();i++){
                JSONObject t=a.getJSONObject(i);
                list.add(new Item(t.getString("id"),t.getString("name"),t.getString("raw")));
            }
        }
        Item find(String id){for(Item item:list)if(item.id.equals(id))return item;return null;}
        void save(Context c)throws Exception{
            if(list.size()>12)throw new XEngine.Failure("حداکثر ۱۲ پیکربندی می‌توانی ذخیره کنی.");
            if(find(active)==null)active=list.isEmpty()?"":list.get(0).id;
            JSONArray a=new JSONArray();
            for(Item i:list)a.put(new JSONObject().put("id",i.id).put("name",i.name).put("raw",i.raw));
            String sealed=list.isEmpty()?"":Vault.seal(a.toString());
            synchronized(XRoutes.class){
                if(enabled(c))throw new XEngine.Failure("پیش از تغییر فهرست، Xray را قطع کن.");
                if(!prefs(c).edit().putString("profiles",sealed).putString("active",active).commit())throw new IOException();
                reset();
            }
        }
    }
    static void reset(){
        REV.incrementAndGet();lastCheck=0;passed=false;
        for(XEngine e:running)e.close();
    }
    static synchronized void disconnect(Context app)throws Exception{
        if(!prefs(app).edit().putBoolean("enabled",false).commit())throw new IOException();
        reset();
    }
    static ProxyTransport.Tunnel session(Context app,long revision){
        return session(app,revision,null);
    }
    static ProxyTransport.Tunnel session(Context app,long revision,String preview){
        return new ProxyTransport.Tunnel(){
            XEngine engine;
            public ProxyNode start()throws IOException{
                try{
                    Profiles profiles=new Profiles(app);
                    Item item=profiles.find(profiles.active);
                    if(item==null&&preview==null)throw new XEngine.Failure("پیکربندی انتخاب نشده است.");
                    engine=new XEngine(XCore.file(app),XProfile.parse(preview!=null?preview:item.raw),()->revision==generation()&&!ProxySettings.vpn(app));
                    running.add(engine);
                    return engine.start();
                }catch(XEngine.Failure e){throw e;}
                 catch(XProfile.Problem e){throw new XEngine.Failure(e.getMessage());}
                 catch(Exception e){throw new XEngine.Failure("خواندن پروفایل یا شروع هسته ممکن نشد.");}
            }
            public boolean alive(){return engine!=null&&engine.alive();}
            public void close(){if(engine!=null){engine.close();running.remove(engine);}}
            public void outcome(boolean ok){
                if(preview==null&&revision==generation()){passed=ok;lastCheck=System.currentTimeMillis();}
            }
        };
    }
    static String target(Context c){
        for(Rule r:new Store(c).rules())if(r.enabled&&!r.domain.isEmpty())return r.domain;
        if(AlertJob.enabled(c))return "api.telegram.org";
        return "github.com";
    }
    static long connect(Context app,String host,boolean persist,long rev,String preview)throws Exception{
        if(!online(app))throw new XEngine.Failure("اتصال اینترنت در دسترس نیست.");
        if(ProxySettings.vpn(app))throw new XEngine.Failure("مسیر برنامه از VPN می‌گذرد. پس از قطع VPN دوباره امتحان کن.");
        ProxyTransport test=new ProxyTransport(0,Collections.emptyList(),0,12000,new ProxyTransport.Policy(){
            public boolean current(){return generation()==rev&&!ProxySettings.vpn(app);}
            public boolean vpn(){return false;}
            public void selected(String id,boolean ok){}
        });
        test.tunnel=session(app,rev,preview);
        test.request(new URL("https://"+host+"/"),0,null,null);
        synchronized(XRoutes.class){
            if(Thread.currentThread().isInterrupted()||!test.usedXray||generation()!=rev||ProxySettings.vpn(app))throw new XEngine.Failure("مسیر شبکه تغییر کرد. دوباره امتحان کن.");
            if(preview!=null)return test.tunnelMillis;
            if(persist&&!enabled(app)){
                if(!prefs(app).edit().putBoolean("enabled",true).commit())throw new IOException();
                REV.incrementAndGet();
            }
            passed=true;lastCheck=System.currentTimeMillis();
            return test.tunnelMillis;
        }
    }
}
