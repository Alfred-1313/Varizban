package ir.varizban.app;

import javax.net.ssl.*;
import java.util.concurrent.*;
import java.util.*;
import java.io.*;
import java.net.*;
import static java.nio.charset.StandardCharsets.*;

/** A route is selected before writing any HTTPS request. Never replay a payment POST. */
final class ProxyTransport {
    static final int OFF=0, ONE=1, GROUP=2;
    interface Tunnel extends AutoCloseable {
        ProxyNode start() throws IOException;
        boolean alive();
        void outcome(boolean ok);
        void close();
    }
    Tunnel tunnel;
    boolean usedXray;
    long tunnelMillis;
    interface Policy {
        boolean vpn();
        boolean current();
        void selected(String id,boolean ok);
    }
    static final Policy DIRECT=new Policy(){
        public boolean vpn(){return false;}
        public boolean current(){return true;}
        public void selected(String id,boolean ok){}
    };
    static final ThreadFactory worker=task->{Thread t=new Thread(task,"VarizNetwork");t.setDaemon(true);return t;};
    private static final ScheduledExecutorService CLOCK=Executors.newSingleThreadScheduledExecutor(worker);
    private static final ExecutorService DNS=Executors.newFixedThreadPool(2,worker);
    final List<ProxyNode> nodes;
    final int mode,start,timeout;
    final Policy policy;
    int attempts;
    String used="";
    boolean usedVpn;
    ProxyTransport(int mode,List<ProxyNode> nodes,int start,int timeout,Policy policy){
        this.nodes=new ArrayList<>(nodes);
        this.mode=mode;this.start=start;this.timeout=timeout;this.policy=policy;
    }
    static ProxyTransport direct(){return new ProxyTransport(OFF,Collections.emptyList(),0,6000,DIRECT);}

    private static void writeText(OutputStream out,String s)throws IOException {out.write(s.getBytes(US_ASCII));}
    static String line(InputStream in)throws IOException{
        StringBuilder text=new StringBuilder();
        while(text.length()<4096){
            int b=in.read();
            if(b<0)throw new EOFException();
            if(b=='\n')return text.toString().trim();
            text.append((char)b);
        }
        throw new IOException("header");
    }
    static int status(String line)throws IOException{
        if(!line.matches("HTTP/1\\.[01] [1-5][0-9]{2}(?: .*|$)"))throw new IOException("status");
        return Integer.parseInt(line.substring(9,12));
    }
    private static void connectHttp(ProxyNode node,Socket sock,String target)throws IOException{
        OutputStream out=sock.getOutputStream();
        writeText(out,"CONNECT "+target+" HTTP/1.1\r\nHost: "+target+"\r\n");
        if(!node.user.isEmpty()){
            String auth=Base64.getEncoder().encodeToString((node.user+":"+node.pass).getBytes(UTF_8));
            writeText(out,"Proxy-Authorization: Basic "+auth+"\r\n");
        }
        writeText(out,"\r\n");out.flush();
        InputStream input=sock.getInputStream();
        int code=status(line(input));
        if(code<200||code>=300)throw new IOException("proxy response "+code);
        for(int i=0;i<64;i++)if(line(input).isEmpty())return;
        throw new IOException("proxy headers");
    }
    private static void socks5(ProxyNode node,Socket sock,String host,int port)throws IOException{
        DataInputStream in=new DataInputStream(sock.getInputStream());
        DataOutputStream out=new DataOutputStream(sock.getOutputStream());
        int method=node.user.isEmpty()?0:2;
        out.writeByte(5);out.writeByte(1);out.writeByte(method);out.flush();
        if(in.readUnsignedByte()!=5||in.readUnsignedByte()!=method)throw new IOException("SOCKS method");
        if(method==2){
            byte[] name=node.user.getBytes(UTF_8),password=node.pass.getBytes(UTF_8);
            out.writeByte(1);out.writeByte(name.length);out.write(name);out.writeByte(password.length);out.write(password);out.flush();
            if(in.readUnsignedByte()!=1||in.readUnsignedByte()!=0)throw new IOException("SOCKS auth");
        }
        out.writeByte(5);out.writeByte(1);out.writeByte(0);
        if(host.contains(":")||host.matches("[0-9.]+")){
            byte[] ip=InetAddress.getByName(host).getAddress();
            out.writeByte(ip.length==4?1:4);out.write(ip);
        }else{
            byte[] name=host.getBytes(US_ASCII);
            if(name.length>255)throw new IOException("name");
            out.writeByte(3);out.writeByte(name.length);out.write(name);
        }
        out.writeShort(port);out.flush();
        if(in.readUnsignedByte()!=5||in.readUnsignedByte()!=0||in.readUnsignedByte()!=0)throw new IOException("SOCKS connect");
        int kind=in.readUnsignedByte();
        int length=kind==1?4:kind==4?16:kind==3?in.readUnsignedByte():0;
        if(length==0)throw new IOException("SOCKS reply");
        in.readFully(new byte[length+2]);
    }
    private static InetAddress resolve(String name,int ms)throws IOException{
        Future<InetAddress> task=DNS.submit(()->InetAddress.getByName(name));
        try{return task.get(ms,TimeUnit.MILLISECONDS);}
        catch(Exception e){
            task.cancel(true);
            if(e instanceof InterruptedException)Thread.currentThread().interrupt();
            throw new IOException("DNS",e);
        }
    }
    private static void close(Socket sock){try{sock.close();}catch(IOException ignored){}}
    private SSLSocket open(URL url,ProxyNode proxy,int wait)throws IOException{
        String host=ProxyNode.cleanHost(url.getHost());
        int port=url.getPort()>0?url.getPort():443;
        String target=(host.contains(":")?"["+host+"]":host)+":"+port;
        Socket socket=new Socket(Proxy.NO_PROXY);
        ScheduledFuture<?> timer=CLOCK.schedule(()->close(socket),wait,TimeUnit.MILLISECONDS);
        try{
            InetAddress address=resolve(proxy==null?host:proxy.host,wait);
            if(!policy.current()||(proxy!=null&&policy.vpn()))throw new IOException("route changed");
            socket.connect(new InetSocketAddress(address,proxy==null?port:proxy.port),wait);
            socket.setSoTimeout(wait);
            if(proxy!=null){
                if(policy.vpn()||!policy.current())throw new IOException("route changed");
                if(proxy.socks)socks5(proxy,socket,host,port);
                else connectHttp(proxy,socket,target);
            }
            SSLSocketFactory factory=HttpsURLConnection.getDefaultSSLSocketFactory();
            SSLSocket tls=(SSLSocket)factory.createSocket(socket,host,port,true);
            SSLParameters params=tls.getSSLParameters();
            params.setEndpointIdentificationAlgorithm("HTTPS");
            tls.setSSLParameters(params);tls.setSoTimeout(wait);
            tls.startHandshake();
            if(!timer.cancel(false))throw new SocketTimeoutException("connect");
            return tls;
        }catch(IOException|RuntimeException e){close(socket);throw new IOException("connection failed",e);}
        finally{timer.cancel(false);}
    }
    private int exchange(SSLSocket socket,URL url,int format,byte[] payload,String key)throws IOException{
        if(payload==null)return 0; // route test stops after authenticated TLS
        socket.setSoTimeout(7500);
        ScheduledFuture<?> deadline=CLOCK.schedule(()->close(socket),9000,TimeUnit.MILLISECONDS);
        try{
            String path=url.getFile();
            if(path.isEmpty()||path.startsWith("?"))path="/"+path;
            String mime=format==1?"application/json":"application/x-www-form-urlencoded";
            OutputStream out=socket.getOutputStream();
            writeText(out,"POST "+path+" HTTP/1.1\r\nHost: "+url.getAuthority()+"\r\nConnection: close\r\n"+
                "Content-Type: "+mime+"; charset=UTF-8\r\nContent-Length: "+payload.length+"\r\n"+
                (key==null?"":"Idempotency-Key: "+key+"\r\n")+"\r\n");
            out.write(payload);out.flush();
            return status(line(socket.getInputStream()));
        }finally{deadline.cancel(false);}
    }
    int request(URL url,int format,byte[] payload,String key)throws IOException{
        if(!url.getProtocol().equals("https")||Delivery.host(url.toString()).isEmpty())throw new IOException("destination");
        if(!policy.current())throw new IOException("settings changed");
        usedVpn=policy.vpn();
        if(!usedVpn&&tunnel!=null){
            try(Tunnel session=tunnel){
                ProxyNode endpoint=session.start();
                Policy guard=new Policy(){
                    public boolean vpn(){return policy.vpn();}
                    public boolean current(){return policy.current()&&session.alive();}
                    public void selected(String id,boolean ok){}
                };
                ProxyTransport child=new ProxyTransport(ONE,Collections.singletonList(endpoint),0,12000,guard);
                long began=System.nanoTime();
                int response=child.request(url,format,payload,key);
                tunnelMillis=Math.max(1,TimeUnit.NANOSECONDS.toMillis(System.nanoTime()-began));
                usedVpn=child.usedVpn;usedXray=!usedVpn;attempts=child.attempts;
                if(usedXray)session.outcome(true);
                return response;
            }catch(IOException e){tunnel.outcome(false);throw e;}
        }
        if(mode==OFF||usedVpn)return directRequest(url,format,payload,key);
        if(nodes.isEmpty()||start<0||start>=nodes.size())throw new IOException("empty group");
        for(int i=0;i<(mode==ONE?1:nodes.size());i++){
            if(!policy.current())throw new IOException("settings changed");
            if(policy.vpn()){usedVpn=true;return directRequest(url,format,payload,key);}
            ProxyNode p=nodes.get((start+i)%nodes.size());
            attempts++;
            SSLSocket tls;
            try{tls=open(url,p,timeout);}
            catch(IOException failed){
                if(policy.vpn()){usedVpn=true;return directRequest(url,format,payload,key);}
                if(mode==GROUP)policy.selected(nodes.get((start+i+1)%nodes.size()).id,false);
                continue;
            }
            try{
                if(!policy.current())throw new IOException("settings changed");
                if(policy.vpn()){close(tls);usedVpn=true;return directRequest(url,format,payload,key);}
                used=p.id;
                int response;
                try{response=exchange(tls,url,format,payload,key);}
                catch(IOException uncertain){
                    // The server might already have accepted the amount. Only rotate the next event.
                    if(mode==GROUP)policy.selected(nodes.get((start+i+1)%nodes.size()).id,false);
                    throw uncertain;
                }
                policy.selected(p.id,true);
                return response;
            }finally{close(tls);}
        }
        throw new NoRouteToHostException("all selected proxies failed before POST");
    }
    private int directRequest(URL url,int format,byte[] payload,String key)throws IOException {
        if(!policy.current()||usedVpn&&!policy.vpn())throw new IOException("network changed");
        if(payload==null){
            try(SSLSocket s=open(url,null,timeout)){return 0;}
        }
        return Delivery.directRequest(url,format,payload,key);
    }
}
