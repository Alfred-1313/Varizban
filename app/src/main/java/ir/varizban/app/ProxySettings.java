package ir.varizban.app;

import android.content.*;
import android.net.*;
import org.json.*;
import java.util.*;
import java.util.function.BooleanSupplier;

final class ProxySettings {
    static final String[] NAMES={"مستقیم","تکی","گروهی"};
    static final int[] TIMES={3000,6000,10000};
    final List<ProxyNode> nodes=new ArrayList<>();
    int mode=0,timeout=6000;
    String active="",revision="";
    private static SharedPreferences prefs(Context app){return app.getSharedPreferences("variz_network",Context.MODE_PRIVATE);}
    static boolean vpn(Context app){
        ConnectivityManager manager=app.getSystemService(ConnectivityManager.class);
        Network active=manager.getActiveNetwork();
        if(active==null)return false;
        NetworkCapabilities caps=manager.getNetworkCapabilities(active);
        return caps!=null&&(caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
                ||!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN));
    }
    static String status(Context context){
        int mode=prefs(context).getInt("mode",0);
        if(vpn(context))return "VPN فعال است • بدون پروکسی";
        if(XRoutes.enabled(context))return "اولویت با Xray است";
        return mode==0?"اتصال مستقیم":mode==1?"پروکسی تکی":"گروهی • تعویض خودکار";
    }
    static synchronized ProxySettings load(Context context)throws Exception{
        SharedPreferences p=prefs(context);
        ProxySettings s=new ProxySettings();
        s.mode=p.getInt("mode",0);s.timeout=p.getInt("timeout",6000);
        s.active=p.getString("active","");s.revision=p.getString("revision","");
        String data=p.getString("saved","");
        if(!data.isEmpty()){
            JSONArray list=new JSONArray(Vault.open(data));
            for(int i=0;i<list.length();i++){
                JSONObject obj=list.getJSONObject(i);
                s.nodes.add(new ProxyNode(obj.getString("id"),obj.getBoolean("socks"),
                    obj.getString("host"),obj.getInt("port"),obj.getString("user"),obj.getString("pass")));
            }
        }
        if(s.nodes.size()>ProxyNode.LIMIT||s.mode<0||s.mode>2||s.timeout<2000||s.timeout>10000||
           (s.nodes.isEmpty()&&s.mode!=0))throw new IllegalStateException();
        if(!s.nodes.isEmpty()&&s.index()<0)s.active=s.nodes.get(0).id;
        return s;
    }
    int index(){for(int i=0;i<nodes.size();i++)if(nodes.get(i).id.equals(active))return i;return -1;}
    void save(Context context)throws Exception{
        synchronized(ProxySettings.class){
            if(nodes.size()>ProxyNode.LIMIT)throw new IllegalArgumentException();
            if(nodes.isEmpty()){mode=0;active="";}
            else if(index()<0)active=nodes.get(0).id;
            JSONArray list=new JSONArray();
            for(ProxyNode n:nodes)list.put(new JSONObject().put("id",n.id).put("socks",n.socks)
              .put("host",n.host).put("port",n.port).put("user",n.user).put("pass",n.pass));
            revision=UUID.randomUUID().toString();
            if(!prefs(context).edit().putString("saved",nodes.isEmpty()?"":Vault.seal(list.toString()))
                    .putString("revision",revision).putString("active",active)
                    .putInt("mode",mode).putInt("timeout",timeout).commit())throw new IllegalStateException();
        }
    }
    static void reset(Context c){prefs(c).edit().clear().apply();}
    static ProxyTransport route(Context c,BooleanSupplier enabled)throws Exception{
        return route(c,enabled,null);
    }
    static ProxyTransport route(Context c,BooleanSupplier enabled,List<ProxyNode> preview)throws Exception{
        Context app=c.getApplicationContext();
        SharedPreferences p=prefs(app);
        // The default network for this app already traverses the user's VPN when applicable.
        ProxySettings s=load(app);
        long generation=XRoutes.generation();
        ProxyTransport plan=new ProxyTransport(preview==null?s.mode:ProxyTransport.GROUP,
                preview==null?s.nodes:preview,preview==null?s.index():0,s.timeout,new ProxyTransport.Policy(){
            public boolean current(){
                return enabled.getAsBoolean()&&p.getString("revision","").equals(s.revision)
                    &&(preview!=null||generation==XRoutes.generation());
            }
            public boolean vpn(){return ProxySettings.vpn(app);}
            public void selected(String id,boolean ok){
                synchronized(ProxySettings.class){
                    if(preview!=null||!current()||s.mode!=ProxyTransport.GROUP)return;
                    p.edit().putString("active",id).apply();
                }
            }
        });
        if(preview==null&&XRoutes.enabled(app))plan.tunnel=XRoutes.session(app,generation);
        return plan;
    }
}
