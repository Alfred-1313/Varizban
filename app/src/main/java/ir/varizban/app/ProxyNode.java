package ir.varizban.app;

import java.net.*;
import java.util.*;
import java.nio.charset.StandardCharsets;

final class ProxyNode {
    final String host, user, pass, id;
    final int port;
    final boolean socks;
    static final int LIMIT=12;
    static final String MT_ERROR="لینک MTProxy فقط برای تلگرام است. برای وب‌هوک، لینک t.me/socks یا یک پروکسی HTTP CONNECT لازم است.";

    ProxyNode(String id,boolean socks,String address,int port,String user,String pass) {
        this.id=id;this.socks=socks;this.port=port;this.user=user;this.pass=pass;
        host=cleanHost(address);
        if(port<1||port>65535)throw new IllegalArgumentException("پورت باید بین ۱ و ۶۵۵۳۵ باشد.");
        if(user.isEmpty()!=pass.isEmpty()||!user.matches("[^\\p{Cntrl}:]*")||!pass.matches("[^\\p{Cntrl}]*")
            ||user.getBytes(StandardCharsets.UTF_8).length>255||pass.getBytes(StandardCharsets.UTF_8).length>255)
            throw new IllegalArgumentException("نام کاربری و رمز پروکسی را با هم وارد کن یا هر دو را خالی بگذار.");
    }

    static String cleanHost(String s){
        String value=s.trim().toLowerCase(Locale.ROOT);
        if(value.startsWith("[")&&value.endsWith("]"))value=value.substring(1,value.length()-1);
        try{
            if(value.contains(":")){
                if(!value.matches("[0-9a-f:.]+")||!(InetAddress.getByName(value) instanceof Inet6Address))throw new Exception();
            }else{
                value=IDN.toASCII(value,IDN.USE_STD3_ASCII_RULES);
                if(value.length()>253||value.isEmpty()||value.endsWith(".")||!value.matches("[a-z0-9.-]+"))throw new Exception();
                if(value.matches("[0-9.]+")){
                    String[] parts=value.split("\\.");
                    if(parts.length!=4)throw new Exception();
                    for(String p:parts)if(!p.matches("0|[1-9][0-9]{0,2}")||Integer.parseInt(p)>255)throw new Exception();
                }
            }
        }catch(Exception e){throw new IllegalArgumentException("نشانی میزبان پروکسی معتبر نیست.");}
        return value;
    }
    static String decode(String part)throws Exception{return URLDecoder.decode(part.replace("+","%2B"),"UTF-8");}
    String endpoint(){return (host.contains(":")?"["+host+"]":host)+":"+port;}
    String kind(){return socks?"SOCKS5":"HTTP CONNECT";}
    String unique(){return kind()+"/"+endpoint()+"/"+user;}
    static ProxyNode parse(String input,String defaultScheme){
        String raw=input.trim().replace("\\&","&").replace("&amp;","&");
        if(raw.length()>2048)throw new IllegalArgumentException("خط خیلی بلند است.");
        if(raw.matches("(?i)^(?:https?://)?(?:www\\.)?(?:t\\.me|telegram\\.me)/proxy(?:\\?.*)?$")||
                raw.matches("(?i)^tg://proxy.*"))throw new IllegalArgumentException(MT_ERROR);
        try {
            if(raw.startsWith("t.me/")||raw.startsWith("telegram.me/"))raw="https://"+raw;
            if(!raw.contains("://"))raw=defaultScheme+"://"+raw;
            URI uri=new URI(raw);
            String scheme=uri.getScheme().toLowerCase(Locale.ROOT);
            String name=uri.getHost();
            if(name==null||uri.getRawFragment()!=null)throw new Exception();
            boolean telegram=("https".equals(scheme)&&(name.equalsIgnoreCase("t.me")||name.equalsIgnoreCase("telegram.me"))
                         &&"/socks".equals(uri.getPath()))||("tg".equals(scheme)&&name.equalsIgnoreCase("socks"));
            String u="",pw="";
            int port;
            boolean socks;
            if(telegram){
                if(uri.getRawUserInfo()!=null||uri.getPort()!=-1)throw new Exception();
                Map<String,String> opts=new HashMap<>();
                for(String pair:uri.getRawQuery().split("&")){
                    String[] kv=pair.split("=",2);
                    if(kv.length!=2||!kv[0].matches("server|port|user|pass")||opts.put(kv[0],decode(kv[1]))!=null)throw new Exception();
                }
                name=Objects.requireNonNull(opts.get("server"));
                port=Integer.parseInt(opts.get("port"));
                u=opts.getOrDefault("user","");pw=opts.getOrDefault("pass","");socks=true;
            }else{
                if(!scheme.matches("socks5|socks5h|http")||uri.getRawQuery()!=null||!uri.getPath().matches("/?"))throw new Exception();
                socks=!scheme.equals("http");port=uri.getPort();
                if(uri.getRawUserInfo()!=null){
                    String[] auth=uri.getRawUserInfo().split(":",2);
                    u=decode(auth[0]);pw=decode(auth[1]);
                }
            }
            return new ProxyNode(UUID.randomUUID().toString(),socks,name,port,u,pw);
        } catch(Exception e){throw new IllegalArgumentException("آدرس پروکسی معتبر نیست. میزبان و پورت یا لینک SOCKS5 را وارد کن.");}
    }
    static List<ProxyNode> batch(List<ProxyNode> current,String text,String scheme){
        ArrayList<ProxyNode> all=new ArrayList<>(current);
        HashSet<String> seen=new HashSet<>();
        for(ProxyNode n:all)seen.add(n.unique());
        int line=0;
        for(String row:text.split("[\\r\\n]+")){
            line++;
            if(row.trim().isEmpty())continue;
            ProxyNode p;
            try{p=parse(row,scheme);}catch(IllegalArgumentException ex){
                throw new IllegalArgumentException("خط "+line+"، "+ex.getMessage());
            }
            if(!seen.add(p.unique()))throw new IllegalArgumentException("پروکسی خط "+line+" تکراری است.");
            all.add(p);
            if(all.size()>LIMIT)throw new IllegalArgumentException("حداکثر ۱۲ پروکسی می‌توانی ذخیره کنی.");
        }
        if(all.size()==current.size())throw new IllegalArgumentException("حداقل یک پروکسی وارد کن.");
        return all;
    }
}
