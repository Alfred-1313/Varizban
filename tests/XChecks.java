package ir.varizban.app;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.zip.*;
import org.json.*;

public class XChecks {
    static void ok(boolean v){if(!v)throw new AssertionError();}
    static final String ID="00000000-0000-4000-8000-000000000001";
    static XProfile profile(int port)throws Exception{
        return XProfile.parse("vless://"+ID+"@127.0.0.1:"+port+"?type=tcp&security=none&encryption=none#demo");
    }
    static void run(String origin,AtomicInteger hits,String key,File core)throws Exception{
        for(String bad:new String[]{"","{","{invalid}","[]","vless://noport@localhost","vless://x@host:0",
            "vless://x@host:80?allowInsecure=1","trojan://foo@localhost:80?unsupported=y","https://example.test/",
            "{\"outbounds\":[]}","{\"outbounds\":[{},{}]}","{\"protocol\":\"freedom\"}",
            "{\"protocol\":\"trojan\",\"settings\":{\"address\":\"example.org\",\"port\":443,\"password\":\"sample\"},\"streamSettings\":{\"tlsSettings\":{\"masterKeyLog\":\"bad\"}}}",
            "[".repeat(5000)}){
            try{XProfile.parse(bad);throw new AssertionError("bad profile accepted");}catch(XProfile.Problem expected){}
        }
        XEngine.check(core,profile(12345));
        String vmess="{\"add\":\"example.org\",\"port\":\"443\",\"id\":\""+ID+"\",\"tls\":\"tls\",\"net\":\"ws\",\"path\":\"/demo\",\"sni\":\"example.org\"}";
        XEngine.check(core,XProfile.parse("vmess://"+Base64.getEncoder().encodeToString(vmess.getBytes(StandardCharsets.UTF_8))));
        XEngine.check(core,XProfile.parse("ss://"+Base64.getUrlEncoder().withoutPadding().encodeToString("aes-256-gcm:sample".getBytes(StandardCharsets.UTF_8))+"@example.org:8388#demo 1"));
        XEngine.check(core,XProfile.parse("vless://"+ID+"@example.org:443?security=tls&amp;type=ws&sni=example.org&alpn=&path=%2Fx#نام آزمایشی %"));
        String pk=Base64.getUrlEncoder().withoutPadding().encodeToString("12345678901234567890123456789012".getBytes(StandardCharsets.UTF_8));
        XEngine.check(core,XProfile.parse("vless://"+ID+"@example.org:443?security=reality&type=tcp&sni=example.org&pbk="+pk+"&sid=abcd&flow=xtls-rprx-vision#Demo user"));
        for(String value:new String[]{"ss://bad","vmess://123","vless://x@host:443?insecure=true","vless://x@host:443#one\nvless://two@host:443"}){
            try{XProfile.parse(value);throw new AssertionError("invalid link accepted");}catch(XProfile.Problem expected){}
        }
        System.out.println("PASS real core: VMess and SS links, VLESS WS and Reality links, display names and malformed inputs.");
        XEngine.check(core,XProfile.parse("trojan://sample@example.org:443?security=tls&type=ws&path=%2Fpath&sni=example.org"));
        XEngine.check(core,XProfile.parse(profile(12345).outbound.toString()));
        XEngine.check(core,XProfile.parse("{\"outbounds\":["+profile(12345).outbound+"]}"));
        XEngine.check(core,XProfile.parse("{\"protocol\":\"shadowsocks\",\"settings\":{\"servers\":[{\"address\":\"example.org\",\"port\":8388,\"method\":\"aes-256-gcm\",\"password\":\"sample\"}]}}"));
        XEngine.check(core,XProfile.parse("{\"protocol\":\"vmess\",\"settings\":{\"vnext\":[{\"address\":\"example.org\",\"port\":443,\"users\":[{\"id\":\""+ID+"\"}]}]}}"));
        try{XEngine.check(core,XProfile.parse("vless://"+ID+"@example.org:443?encryption=not-supported"));throw new AssertionError();}
        catch(XEngine.Failure expected){}
        System.out.println("PASS real core: VLESS + Trojan links, JSON client, VMess + Shadowsocks, invalid input and core refusal.");
        int port;
        try(ServerSocket s=new ServerSocket(0,1,InetAddress.getByName("127.0.0.1"))){port=s.getLocalPort();}
        int initial=hits.get();
        String config="{\"log\":{\"loglevel\":\"none\"},\"inbounds\":[{\"listen\":\"127.0.0.1\",\"port\":"+port+",\"protocol\":\"vless\",\"settings\":{\"clients\":[{\"id\":\""+ID+"\"}],\"decryption\":\"none\"}}],\"outbounds\":[{\"protocol\":\"freedom\",\"tag\":\"local\"},{\"protocol\":\"blackhole\",\"tag\":\"deny\"}],\"routing\":{\"rules\":[{\"ip\":[\"127.0.0.1\"],\"port\":\""+new URL(origin).getPort()+"\",\"outboundTag\":\"local\"},{\"network\":\"tcp,udp\",\"outboundTag\":\"deny\"}]}}";
        // A loopback-only fixture terminates the test tunnel at the ephemeral HTTPS origin.
        RouteChecks.Fixture local=new RouteChecks.Fixture("socks",new URL(origin).getPort());
        config=config.replace("\"protocol\":\"freedom\"","\"protocol\":\"socks\",\"settings\":{\"servers\":[{\"address\":\"127.0.0.1\",\"port\":"+local.node.port+"}]}");
        Process server=XEngine.spawn(core,"run","-config","stdin:","-format","json");
        try{
            try(OutputStream out=server.getOutputStream()){out.write(config.getBytes(StandardCharsets.UTF_8));}
            Thread.sleep(500);
            ok(server.isAlive());
            XEngine engine=new XEngine(core,profile(port),()->true);
            ProxyTransport p=ProxyTransport.direct();p.tunnel=engine;
            p.request(new URL(origin),0,null,null);
            ok(p.usedXray&&p.tunnelMillis>0&&p.tunnelMillis<13000&&!engine.alive()&&hits.get()==initial);
            p=ProxyTransport.direct();p.tunnel=new XEngine(core,profile(port),()->true);
            ok(Delivery.post(p,origin+"/xray",1,Deposit.STANDARD,1200,"Demo",0,key)==200);
            ok(p.usedXray&&hits.get()==initial+1&&!p.tunnel.alive());
            try(XEngine killed=new XEngine(core,profile(port),()->true)){
                killed.start();
                var f=XEngine.class.getDeclaredField("child");f.setAccessible(true);
                Process child=(Process)f.get(killed);child.destroyForcibly().waitFor(4,TimeUnit.SECONDS);
                ok(!killed.alive());
            }
            ok(local.count.get()==2);
            RouteStateChecks.run(origin,port,core);
            ok(local.count.get()==4&&hits.get()==initial+1);
        }finally{server.destroyForcibly().waitFor(3,TimeUnit.SECONDS);local.close();}
        ProxyTransport p=ProxyTransport.direct();p.tunnel=new XEngine(core,profile(port),()->true);
        try{Delivery.probe(p,origin,0);throw new AssertionError("unauthorized fallback");}
        catch(IOException expected){ok(hits.get()==initial+1&&!p.tunnel.alive());}
        System.out.println("PASS real VLESS client/server + authenticated SOCKS5 + TLS + POST, abrupt exit, failed tunnel without direct fallback.");
        ok(XRelease.compare("v26.11.9","v26.9.30")>0);
        File bad=File.createTempFile("xray",".zip");
        try{
            Files.writeString(bad.toPath(),"tampered");
            String data="{\"tag_name\":\"v26.11.9\",\"prerelease\":false,\"draft\":false,\"assets\":[{\"name\":\"a.zip\",\"digest\":\"sha256:"+"0".repeat(64)+"\",\"size\":8,\"browser_download_url\":\"https://github.com/XTLS/Xray-core/releases/download/v26.11.9/a.zip\"}]}";
            XRelease release=new XRelease(new JSONObject(data),XRelease.REPO,"a.zip");
            try{release.verify(bad);throw new AssertionError();}catch(XEngine.Failure expected){}
            for(String alt:new String[]{data.replace("false","true"),data.replace("github.com","example.org"),data.replace("sha256:","invalid:")}){
                try{new XRelease(new JSONObject(alt),XRelease.REPO,"a.zip");throw new AssertionError();}catch(IOException expected){}
            }
        }finally{bad.delete();}
        File fixture=File.createTempFile("xray-apk-test",".zip");
        try{
            String digest=XRelease.hash(new ByteArrayInputStream(new byte[]{1}),1);
            String prior=XRelease.hash(new ByteArrayInputStream(new byte[]{2}),1);
            try(ZipOutputStream z=new ZipOutputStream(new FileOutputStream(fixture))){
                z.putNextEntry(new ZipEntry("assets/xray.json"));
                z.write(("{\"current\":{\"tag\":\"v26.11.9\",\"arm64-v8a\":\""+digest+"\"},\"previous\":{\"arm64-v8a\":\""+prior+"\"}}").getBytes(StandardCharsets.UTF_8));
                z.closeEntry();
                z.putNextEntry(new ZipEntry("lib/arm64-v8a/libxray.so"));z.write(1);z.closeEntry();
                z.putNextEntry(new ZipEntry("lib/arm64-v8a/libxray_previous.so"));z.write(2);z.closeEntry();
            }
            try(ZipFile z=new ZipFile(fixture)){
                XRelease.match(z,"arm64-v8a","v26.11.9",digest,prior);
                try{XRelease.match(z,"arm64-v8a","v26.11.9",prior,prior);throw new AssertionError();}catch(IOException expected){}
                try{XRelease.match(z,"arm64-v8a","v26.11.9",digest,digest);throw new AssertionError();}catch(IOException expected){}
                try{XRelease.match(z,"arm64-v8a","v26.11.10",digest,prior);throw new AssertionError();}catch(IOException expected){}
            }
        }finally{fixture.delete();}
        System.out.println("PASS update validation for matching and mismatched native binaries, version, rollback.");
        System.out.println("PASS update metadata, tampered file, prerelease rejection, invalid source and digest.");
    }
}
