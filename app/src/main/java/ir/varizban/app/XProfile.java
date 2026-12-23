package ir.varizban.app;

import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.json.*;

/** Accept one client outbound. Never run a supplied server, file reference, or routing rule. */
final class XProfile {
    static final int MAX=49152;
    static final class Problem extends Exception { Problem(String safe){super(safe);} }
    static Problem invalid(){return new Problem("نشانی، درگاه یا ساختار پیکربندی معتبر نیست.");}
    static Problem unsupported(){return new Problem("این گزینه یا قالب پشتیبانی نمی‌شود. فقط یک خروجی سازگار با راهنما وارد کن.");}
    static final String PROTOCOLS="vless|vmess|trojan|shadowsocks";
    final JSONObject outbound;
    final String protocol;
    private XProfile(JSONObject object)throws Exception{
        protocol=object.getString("protocol");
        if(!protocol.matches(PROTOCOLS))throw unsupported();
        only(object,"protocol|settings|streamSettings|tag|mux");
        if(object.has("mux")&&object.getJSONObject("mux").optBoolean("enabled"))throw unsupported();
        JSONObject settings=object.getJSONObject("settings");
        JSONObject server=settings;
        String list=protocol.matches("vless|vmess")?"vnext":"servers";
        if(settings.has(list)){
            only(settings,list);
            JSONArray nodes=settings.getJSONArray(list);
            if(nodes.length()!=1)throw unsupported();
            server=nodes.getJSONObject(0);
        }
        String host=server.getString("address");
        if(host.isEmpty()||!host.equals(host.trim()))throw invalid();
        ProxyNode.cleanHost(host);
        long port=server.getLong("port");
        if(port<1||port>65535||!server.get("port").toString().matches("[0-9]{1,5}"))throw invalid();
        if(protocol.matches("vless|vmess")){
            JSONObject user=server;
            if(server.has("users")){
                JSONArray users=server.getJSONArray("users");
                if(users.length()!=1)throw unsupported();
                user=users.getJSONObject(0);
            }
            if(user.getString("id").trim().isEmpty())throw invalid();
        }else if(server.getString("password").isEmpty())throw invalid();
        if(object.has("streamSettings")){
            JSONObject stream=object.getJSONObject("streamSettings");
            only(stream,"network|security|tlsSettings|realitySettings|tcpSettings|rawSettings|wsSettings|grpcSettings|httpupgradeSettings|xhttpSettings|splithttpSettings");
            if(!stream.optString("network","tcp").matches("raw|tcp|ws|grpc|httpupgrade|xhttp|splithttp")
                ||!stream.optString("security","none").matches("none|tls|reality"))throw unsupported();
        }
        safe(object,0);
        outbound=object;
    }
    private static void only(JSONObject obj,String allowed)throws Exception{
        for(Iterator<String> i=obj.keys();i.hasNext();)if(!i.next().matches(allowed))throw unsupported();
    }
    private static void safe(Object v,int level)throws Exception{
        if(level>18)throw invalid();
        if(v instanceof JSONArray){
            JSONArray a=(JSONArray)v;
            for(int i=0;i<a.length();i++)safe(a.get(i),level+1);
        }else if(v instanceof JSONObject){
            JSONObject o=(JSONObject)v;
            for(Iterator<String> it=o.keys();it.hasNext();){
                String k=it.next();
                if(k.matches("(?i).*(file|certificate|masterkeylog|socket|dialerproxy|sockopt|proxysettings|downloadsettings|finalmask|echconfiglist|echforcequery).*")
                    ||(k.equalsIgnoreCase("allowInsecure")&&!o.get(k).equals(Boolean.FALSE)))throw unsupported();
                safe(o.get(k),level+1);
            }
        }else if(v instanceof String&&((String)v).matches("(?s).*\\p{Cntrl}.*"))throw invalid();
    }
    private static JSONObject json(String raw)throws Exception{
        boolean quoted=false,escape=false;
        int depth=0;
        for(int i=0;i<raw.length();i++){
            char c=raw.charAt(i);
            if(escape){escape=false;continue;}
            if(quoted&&c=='\\'){escape=true;continue;}
            if(c=='"')quoted=!quoted;
            if(!quoted){
                if(c=='{'||c=='['){if(++depth>20)throw invalid();}
                if(c=='}'||c==']'){if(--depth<0)throw invalid();}
                if(c=='\''||c=='/'||c=='#')throw invalid();
            }
        }
        if(quoted||depth!=0)throw invalid();
        JSONTokener tok=new JSONTokener(raw);
        JSONObject o=new JSONObject(tok);
        if(tok.nextClean()!=0)throw invalid();
        return o;
    }
    static XProfile parse(String raw)throws Problem{
        try{
            if(raw==null||raw.length()>MAX)throw invalid();
            raw=raw.trim().replaceFirst("^\\uFEFF","").trim();
            if(raw.startsWith("{")){
                JSONObject obj=json(raw);
                if(obj.has("outbounds")){
                    only(obj,"outbounds|log|inbounds|remarks");
                    if(obj.has("inbounds")&&obj.getJSONArray("inbounds").length()!=0)throw unsupported();
                    JSONArray list=obj.getJSONArray("outbounds");
                    if(list.length()!=1)throw unsupported();
                    obj=list.getJSONObject(0);
                }
                return new XProfile(obj);
            }
            if(raw.indexOf('\n')>=0||raw.indexOf('\r')>=0)throw new Problem("هر بار فقط یک لینک را وارد کن.");
            int label=raw.indexOf('#');
            if(label>=0)raw=raw.substring(0,label).trim();
            raw=raw.replace("\\&","&").replace("&amp;","&");
            if(raw.regionMatches(true,0,"vmess://",0,8))return new XProfile(vmess(raw.substring(8)));
            if(raw.regionMatches(true,0,"ss://",0,5))return new XProfile(shadowsocks(raw.substring(5)));
            return new XProfile(link(raw));
        }catch(Problem p){throw p;}
         catch(Exception|StackOverflowError ignored){throw invalid();}
    }
    private static String decode(String v)throws Exception{return ProxyNode.decode(v);}
    private static String base64(String value){
        return new String(Base64.getDecoder().decode(value.replace('-','+').replace('_','/')),StandardCharsets.UTF_8);
    }
    private static JSONObject shadowsocks(String value)throws Exception{
        if(value.contains("?"))throw new Problem("پیوند Shadowsocks با افزونه پشتیبانی نمی‌شود.");
        if(!value.contains("@"))value=base64(value);
        int at=value.lastIndexOf('@');
        if(at<1)throw invalid();
        String credentials=decode(value.substring(0,at));
        if(!credentials.contains(":"))credentials=base64(credentials);
        String[] parts=credentials.split(":",2);
        URI server=new URI("ss://"+value.substring(at+1));
        if(parts.length!=2||server.getHost()==null||!server.getPath().matches("/?")||server.getUserInfo()!=null)throw invalid();
        JSONObject node=new JSONObject().put("address",ProxyNode.cleanHost(server.getHost())).put("port",server.getPort())
            .put("method",parts[0]).put("password",parts[1]);
        return new JSONObject().put("protocol","shadowsocks").put("settings",new JSONObject().put("servers",new JSONArray().put(node)));
    }
    private static JSONObject vmess(String value)throws Exception{
        JSONObject v=json(base64(value));
        only(v,"v|ps|add|port|id|aid|scy|net|type|host|path|tls|sni|alpn|fp|allowInsecure|mode|serviceName|authority");
        if(!v.optString("aid","0").matches("0|")||!v.optString("type","none").matches("none|")||
            !v.optString("allowInsecure","0").matches("false|0|"))throw unsupported();
        String network=v.optString("net","tcp"),security=v.optString("tls","");
        if(!security.matches("tls|none|"))throw unsupported();
        JSONObject user=new JSONObject().put("id",v.getString("id")).put("security",v.optString("scy","auto"));
        JSONObject node=new JSONObject().put("address",v.getString("add")).put("port",v.getInt("port"))
            .put("users",new JSONArray().put(user));
        Map<String,String> q=new HashMap<>();
        for(String k:new String[]{"host","path","sni","alpn","fp","serviceName","mode","authority"})
            if(!v.optString(k,"").isEmpty())q.put(k,v.getString(k));
        if(network.equals("grpc"))q.putIfAbsent("serviceName",q.getOrDefault("path",""));
        return new JSONObject().put("protocol","vmess").put("settings",new JSONObject().put("vnext",new JSONArray().put(node)))
            .put("streamSettings",stream(network,security.isEmpty()?"none":security,q));
    }
    private static JSONObject link(String raw)throws Exception{
        URI uri=new URI(raw.replace(" ","%20"));
        String type=uri.getScheme().toLowerCase(Locale.ROOT);
        if(!type.matches("vless|trojan"))throw unsupported();
        if(uri.getRawUserInfo()==null||!uri.getPath().matches("/?")||uri.getHost()==null)throw invalid();
        String auth=decode(uri.getRawUserInfo());
        Map<String,String> q=new HashMap<>();
        if(uri.getRawQuery()!=null)for(String pair:uri.getRawQuery().split("&")){
            String[] kv=pair.split("=",2);
            if(kv.length!=2||!kv[0].matches("type|security|encryption|flow|sni|fp|pbk|sid|spx|alpn|path|host|serviceName|authority|mode|headerType|allowInsecure|insecure|remarks|remark|name")
                ||q.put(kv[0],decode(kv[1]))!=null)throw unsupported();
        }
        for(String k:new String[]{"sni","fp","alpn","flow","host","headerType","encryption","type","pbk"})
            if("".equals(q.get(k)))q.remove(k);
        if(!q.getOrDefault("allowInsecure","0").matches("(?i)false|0")||!q.getOrDefault("insecure","0").matches("(?i)false|0"))
            throw new Problem("پیکربندی، بررسی گواهی را غیرفعال می‌کند. لینک امن بگیر.");
        if(!q.getOrDefault("headerType","none").equals("none"))throw unsupported();
        String network=q.getOrDefault("type","tcp").toLowerCase(Locale.ROOT);
        String security=q.getOrDefault("security",type.equals("trojan")?"tls":"none").toLowerCase(Locale.ROOT);
        JSONObject user=new JSONObject();
        if(type.equals("vless")){
            user.put("id",auth).put("encryption",q.getOrDefault("encryption","none"));
            if(q.containsKey("flow"))user.put("flow",q.get("flow"));
        }else user.put("password",auth);
        JSONObject node=new JSONObject().put("address",ProxyNode.cleanHost(uri.getHost())).put("port",uri.getPort());
        if(type.equals("vless"))node.put("users",new JSONArray().put(user));
        else node.put("password",auth);
        JSONObject settings=new JSONObject().put(type.equals("vless")?"vnext":"servers",new JSONArray().put(node));
        return new JSONObject().put("protocol",type).put("settings",settings).put("streamSettings",stream(network,security,q));
    }
    private static JSONObject stream(String network,String security,Map<String,String> q)throws Exception{
        JSONObject stream=new JSONObject().put("network",network).put("security",security);
        if(security.matches("tls|reality")){
            JSONObject tls=new JSONObject();
            if(q.containsKey("sni"))tls.put("serverName",q.get("sni"));
            if(q.containsKey("fp"))tls.put("fingerprint",q.get("fp"));
            if(security.equals("reality")){
                if(!q.containsKey("pbk")||!q.containsKey("sni"))throw new Problem("در لینک Reality مقادیر pbk و sni لازم‌اند.");
                if(!q.containsKey("fp"))tls.put("fingerprint","chrome");
                tls.put("publicKey",q.get("pbk")).put("shortId",q.getOrDefault("sid",""))
                    .put("spiderX",q.getOrDefault("spx","/"));
            }else if(q.containsKey("alpn"))tls.put("alpn",new JSONArray(Arrays.asList(q.get("alpn").split(","))));
            stream.put(security+"Settings",tls);
        }else if(q.containsKey("pbk")||q.containsKey("sni"))throw unsupported();
        if(network.matches("ws|httpupgrade|xhttp|splithttp")){
            JSONObject transport=new JSONObject().put("path",q.getOrDefault("path","/"));
            if(q.containsKey("host"))transport.put("host",q.get("host"));
            if(network.endsWith("http")&&q.containsKey("mode"))transport.put("mode",q.get("mode"));
            stream.put(network+"Settings",transport);
        }else if(network.equals("grpc")){
            JSONObject grpc=new JSONObject().put("serviceName",q.getOrDefault("serviceName","")).put("multiMode","multi".equals(q.get("mode")));
            if(q.containsKey("authority"))grpc.put("authority",q.get("authority"));
            stream.put("grpcSettings",grpc);
        }
        return stream;
    }
    String config(ProxyNode listener)throws JSONException{
        JSONObject account=new JSONObject().put("user",listener.user).put("pass",listener.pass);
        JSONObject socks=new JSONObject().put("auth","password").put("udp",false).put("accounts",new JSONArray().put(account));
        JSONObject inbound=new JSONObject().put("listen","127.0.0.1").put("port",listener.port).put("protocol","socks").put("settings",socks);
        return new JSONObject().put("log",new JSONObject().put("loglevel","none").put("access","none").put("error","none"))
            .put("inbounds",new JSONArray().put(inbound)).put("outbounds",new JSONArray().put(outbound)).toString();
    }
}
