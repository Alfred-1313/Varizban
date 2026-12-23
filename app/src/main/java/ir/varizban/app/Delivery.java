package ir.varizban.app;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import javax.net.ssl.HttpsURLConnection;
import java.time.Instant;

final class Delivery {
    static String host(String url) {
        if(url==null||url.length()>2048||!url.matches("[\\x21-\\x7e]+")) return "";
        try {
            URI u=new URI(url);
            if (!"https".equalsIgnoreCase(u.getScheme())||u.getUserInfo()!=null||
                u.getFragment()!=null || u.getHost()==null || u.getPort()>65535 || u.getPort()==0) return "";
            return u.getHost().toLowerCase(Locale.ROOT)+(u.getPort()==-1?"":":"+u.getPort());
        } catch (Exception e){return "";}
    }

    static String body(int format,int template,long amount,String origin,long received,String key) throws IOException {
        if(amount<=0||amount>Deposit.LIMIT||origin==null
            ||(!origin.isEmpty()&&(!origin.matches("[a-zA-Z0-9+._-]{2,24}")||Deposit.sender(origin).isEmpty()))
            ||!key.matches("[a-f0-9]{64}")) throw new IOException();
        String time=Instant.ofEpochMilli(received).toString();
        if(format==1) return "{\"amount_rial\":"+amount+",\"received_at\":\""+time+"\",\"id\":\""+key+"\"}";
        return "text="+URLEncoder.encode(Deposit.alfiText(template,amount),"UTF-8")+
               "&sender="+URLEncoder.encode(origin,"UTF-8")+"&time="+URLEncoder.encode(time,"UTF-8");
    }

    static int post(String dest,int format,int template,long amount,String origin,long at,String key) throws IOException {
        return post(ProxyTransport.direct(),dest,format,template,amount,origin,at,key);
    }
    static int post(ProxyTransport route,String dest,int format,int template,long amount,String origin,long at,String key) throws IOException {
        byte[] payload=body(format,template,amount,origin,at,key).getBytes(StandardCharsets.UTF_8);
        return route.request(new URL(dest),format,payload,key);
    }

    // User-initiated probe never includes a transaction, sample amount, sender, timestamp, or SMS.
    static int probe(String dest,int format) throws IOException {
        return probe(ProxyTransport.direct(),dest,format);
    }
    static int probe(ProxyTransport route,String dest,int format) throws IOException {
        String check=format==1?"{\"event\":\"connection_test\"}":"event=connection_test&text=";
        return route.request(new URL(dest),format,check.getBytes(StandardCharsets.UTF_8),null);
    }

    static String sharedLink(String text){
        if(text==null||text.length()>4096)return "";
        String selected="";
        for(String word:text.trim().split("\\s+")){
            if(!word.startsWith("https://"))continue;
            if(!selected.isEmpty()||host(word).isEmpty())return "";
            try{
                if(!new URI(word).getPath().endsWith("/sms_webhook.php"))return "";
            } catch(Exception e){return "";}
            selected=word;
        }
        return selected;
    }
    static int directRequest(URL url,int format,byte[] payload,String key) throws IOException {
        HttpsURLConnection c=(HttpsURLConnection)url.openConnection(Proxy.NO_PROXY);
        try {
            c.setInstanceFollowRedirects(false);
            c.setUseCaches(false);
            c.setConnectTimeout(6000); c.setReadTimeout(6000);
            c.setRequestMethod("POST"); c.setDoOutput(true);
            c.setRequestProperty("Content-Type",(format==1?"application/json":"application/x-www-form-urlencoded")+"; charset=UTF-8");
            if(key!=null)c.setRequestProperty("Idempotency-Key",key);
            c.setFixedLengthStreamingMode(payload.length);
            try(OutputStream out=c.getOutputStream()){out.write(payload);}
            return c.getResponseCode();
        } finally { c.disconnect(); }
    }
}
