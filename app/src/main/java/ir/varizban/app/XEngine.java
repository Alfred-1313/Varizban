package ir.varizban.app;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.concurrent.*;
import java.util.function.BooleanSupplier;

/** One short-lived process per operation, owned by the request, with an upper lifetime bound. */
final class XEngine implements ProxyTransport.Tunnel {
    static final ScheduledExecutorService TIMER=Executors.newSingleThreadScheduledExecutor(ProxyTransport.worker);
    static class Failure extends IOException {Failure(String reason){super(reason);}}
    private final File core;
    private final XProfile profile;
    private final BooleanSupplier valid;
    private volatile Process child;
    private volatile ScheduledFuture<?> watchdog;
    private volatile boolean cancelled;
    XEngine(File core,XProfile profile,BooleanSupplier valid){
        this.core=core;this.profile=profile;this.valid=valid;
    }
    static Process spawn(File core,String... args)throws IOException{
        if(!core.isFile()||!core.canExecute())throw new Failure("فایل اجرایی هسته موجود نیست یا اندروید اجازهٔ اجرا نداد.");
        String[] cmd=new String[args.length+1];
        cmd[0]=core.getAbsolutePath();System.arraycopy(args,0,cmd,1,args.length);
        ProcessBuilder pb=new ProcessBuilder(cmd).redirectErrorStream(true);
        Process p=pb.start();
        Thread drain=ProxyTransport.worker.newThread(()->{
            try(InputStream in=p.getInputStream()){
                byte[] b=new byte[4096];
                while(in.read(b)!=-1){} // Never copy diagnostics containing user input to a log.
            }catch(IOException ignored){}
        });
        drain.start();
        return p;
    }
    private static void stop(Process process){
        if(process==null)return;
        try{
            if(process.isAlive())process.destroyForcibly();
            process.waitFor(1500,TimeUnit.MILLISECONDS);
        }catch(InterruptedException e){Thread.currentThread().interrupt();}
    }
    static void check(File binary,XProfile profile)throws IOException{
        try(XEngine e=new XEngine(binary,profile,()->true)){
            e.launch(true);
        }
    }
    private ProxyNode launch(boolean test)throws IOException{
        if(cancelled||!valid.getAsBoolean())throw new Failure("عملیات متوقف شد.");
        int port;
        try(ServerSocket reserve=new ServerSocket(0,1,InetAddress.getByName("127.0.0.1"))){
            port=reserve.getLocalPort();
        }
        ProxyNode listener=new ProxyNode("xray",true,"127.0.0.1",port,UUID.randomUUID().toString(),UUID.randomUUID().toString());
        try{
            byte[] config=profile.config(listener).getBytes(StandardCharsets.UTF_8);
            Process p=spawn(core,test?new String[]{"run","-test","-config","stdin:","-format","json"}:
                new String[]{"run","-config","stdin:","-format","json"});
            child=p;
            watchdog=TIMER.schedule(()->stop(p),test?8:32,TimeUnit.SECONDS);
            if(cancelled||!valid.getAsBoolean())throw new Failure("عملیات متوقف شد.");
            try(OutputStream out=p.getOutputStream()){out.write(config);}
            if(test){
                if(!p.waitFor(7,TimeUnit.SECONDS))throw new Failure("مهلت بررسی پیکربندی تمام شد.");
                if(p.exitValue()!=0)throw new Failure("هسته این پیکربندی را نپذیرفت. پروتکل، شناسه و پارامترهای انتقال را بررسی کن.");
                return listener;
            }
            long end=System.nanoTime()+TimeUnit.SECONDS.toNanos(6);
            while(System.nanoTime()<end&&p.isAlive()&&!cancelled&&valid.getAsBoolean()){
                try(Socket socket=new Socket(Proxy.NO_PROXY)){
                    socket.connect(new InetSocketAddress("127.0.0.1",port),180);
                    if(p.isAlive())return listener;
                }catch(IOException wait){Thread.sleep(45);}
            }
            throw new Failure("هسته قبل از آماده شدن متوقف شد یا درگاه باز نشد.");
        }catch(Failure e){throw e;}
         catch(InterruptedException e){Thread.currentThread().interrupt();throw new Failure("عملیات قطع شد.");}
         catch(Exception e){throw new Failure("اجرای هسته کامل نشد. سلامت نسخه را بررسی کن.");}
    }
    @Override public ProxyNode start()throws IOException{
        check(core,profile);
        return launch(false);
    }
    @Override public boolean alive(){Process p=child;return !cancelled&&p!=null&&p.isAlive()&&valid.getAsBoolean();}
    @Override public void outcome(boolean success){}
    @Override public void close(){
        cancelled=true;
        ScheduledFuture<?> clock=watchdog;
        if(clock!=null)clock.cancel(false);
        stop(child);
    }
}
