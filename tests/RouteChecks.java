package ir.varizban.app;

import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.atomic.*;
import static java.nio.charset.StandardCharsets.US_ASCII;

/** Fixtures are restricted to the one ephemeral HTTPS test server on loopback. */
final class RouteChecks {
    private static void check(boolean value,String what){
        if(!value)throw new AssertionError(what);
    }
    private static void async(Runnable task){
        Thread t=new Thread(task);
        t.setDaemon(true);
        t.start();
    }
    private static void pump(Socket a,Socket b){
        try{
            a.getInputStream().transferTo(b.getOutputStream());
            b.shutdownOutput();
        }catch(IOException ignored){}
    }
    static final class Fixture implements AutoCloseable {
        final ServerSocket listener;
        final AtomicInteger count=new AtomicInteger();
        final ProxyNode node;
        final String kind;
        final int port;
        Fixture(String kind,int port)throws IOException{
            this.kind=kind;
            this.port=port;
            listener=new ServerSocket(0,8,InetAddress.getByName("127.0.0.1"));
            node=ProxyNode.parse("127.0.0.1:"+listener.getLocalPort(),kind.equals("socks")?"socks5":"http");
            async(()->{
                while(!listener.isClosed()){
                    try{
                        Socket client=listener.accept();
                        count.incrementAndGet();
                        async(()->serve(client));
                    }catch(IOException done){return;}
                }
            });
        }
        void serve(Socket client){
            try(Socket local=client){
                local.setSoTimeout(3500);
                if(kind.equals("slow")){Thread.sleep(3000);return;}
                if(kind.equals("fail"))return;
                DataInputStream in=new DataInputStream(local.getInputStream());
                OutputStream out=local.getOutputStream();
                if(kind.equals("socks")){
                    check(Arrays.equals(in.readNBytes(3),new byte[]{5,1,0}),"SOCKS5 greeting");
                    out.write(new byte[]{5,0});
                    check(Arrays.equals(in.readNBytes(8),new byte[]{5,1,0,1,127,0,0,1})
                         &&in.readUnsignedShort()==port,"SOCKS5 target");
                    out.write(new byte[]{5,0,0,1,127,0,0,1,0,0});
                }else{
                    String target="127.0.0.1:"+port;
                    check(ProxyTransport.line(in).equals("CONNECT "+target+" HTTP/1.1"),"CONNECT target");
                    check(ProxyTransport.line(in).equals("Host: "+target)&&ProxyTransport.line(in).isEmpty(),"CONNECT headers");
                    out.write("HTTP/1.1 200 OK\r\n\r\n".getBytes(US_ASCII));
                }
                try(Socket origin=new Socket("127.0.0.1",port)){
                    origin.setSoTimeout(5000);
                    async(()->pump(local,origin));
                    pump(origin,local);
                }
            }catch(IOException ignored){}
             catch(InterruptedException e){Thread.currentThread().interrupt();}
        }
        public void close()throws IOException{listener.close();}
    }
    private static final class Control implements ProxyTransport.Policy {
        boolean vpn,enabled=true;
        String last="";
        public boolean vpn(){return vpn;}
        public boolean current(){return enabled;}
        public void selected(String id,boolean ok){last=id;}
    }
    static void run(String origin,String key,AtomicInteger hits,List<String> results)throws Exception{
        List<ProxyNode> batch=ProxyNode.batch(Collections.emptyList(),
           "t.me/socks?server=example.org&port=1080\nhttp://localhost:3128\n[::1]:8000","socks5");
        check(batch.size()==3&&batch.get(0).socks&&!batch.get(1).socks&&batch.get(2).endpoint().equals("[::1]:8000"),"batch");
        check(ProxyNode.parse("tg://socks?server=example.org&port=1080&user=demo&pass=a%2Bb","http").pass.equals("a+b"),"link");
        for(String invalid:new String[]{"t.me/proxy?port=443","tg://proxy?port=8080","example.org:1080",
            "host:0","host:65536","1.2.3.400:80","host:11/path","http://host:44?x=1","host:80\nhost:80",""}){
            try{
                ProxyNode.batch(batch,invalid,"socks5");
                throw new AssertionError("accepted invalid or duplicate");
            }catch(IllegalArgumentException expected){}
        }
        System.out.println("PASS: bulk import, SOCKS links, IPv6, duplicates, invalid ports and MTProxy rejection.");
        URL dest=new URL(origin+"/unused?private=example");
        int port=dest.getPort(),initial=hits.get();
        try(Fixture slow=new Fixture("slow",port);Fixture fail=new Fixture("fail",port);
            Fixture good=new Fixture("socks",port);Fixture http=new Fixture("http",port)){
            Control control=new Control();
            List<ProxyNode> group=List.of(slow.node,fail.node,good.node);
            ProxyTransport plan=new ProxyTransport(2,group,0,1200,control);
            check(plan.request(dest,0,null,null)==0&&hits.get()==initial,"TLS-only probe");
            check(plan.attempts==3&&plan.used.equals(good.node.id)&&control.last.equals(plan.used)
                 &&slow.count.get()==1&&fail.count.get()==1&&good.count.get()==1,"timeout and failover");
            plan=new ProxyTransport(2,group,2,2000,control);
            check(Delivery.post(plan,origin+"/alfi",0,Deposit.STANDARD,1000,"DemoBank",0,key)==200
                &&plan.attempts==1&&hits.get()==++initial,"stick to last good");
            check(results.get(initial-1).contains("ALFI|واریز: 1000 ریال"),"tunneled form");
            plan=new ProxyTransport(1,group,1,1000,control);
            try{plan.request(dest,0,null,null);throw new AssertionError("single fallback");}
            catch(NoRouteToHostException expected){check(plan.attempts==1,"one only");}
            plan=new ProxyTransport(2,List.of(fail.node),0,1000,control);
            try{Delivery.probe(plan,origin,0);throw new AssertionError("unapproved direct fallback");}
            catch(NoRouteToHostException expected){check(hits.get()==initial,"fail closed");}
            control.vpn=true;
            plan=new ProxyTransport(2,group,0,1000,control);
            check(Delivery.probe(plan,origin,0)==200&&plan.usedVpn&&plan.attempts==0&&hits.get()==++initial,"VPN priority");
            control.vpn=false;
            control.enabled=false;
            try{plan.request(dest,0,null,null);throw new AssertionError("disabled");}catch(IOException expected){}
            control.enabled=true;
            List<ProxyNode> pair=List.of(http.node,good.node);
            plan=new ProxyTransport(2,pair,0,2000,control);
            check(Delivery.probe(plan,origin+"/reject",0)==403&&plan.attempts==1&&hits.get()==++initial,"403 not retried");
            plan=new ProxyTransport(2,pair,0,2000,control);
            int before=good.count.get();
            try{
                Delivery.post(plan,origin+"/lost",1,Deposit.STANDARD,1000,"DemoBank",0,key);
                throw new AssertionError("lost response");
            }catch(IOException expected){
                check(hits.get()==initial+1&&plan.attempts==1&&good.count.get()==before
                    &&control.last.equals(good.node.id),"POST never replayed");
            }
            System.out.println("PASS: timeout -> dropped connection -> SOCKS5, HTTP CONNECT, TLS only, one/group, VPN policy, no replay after lost response.");
        }
    }
}
