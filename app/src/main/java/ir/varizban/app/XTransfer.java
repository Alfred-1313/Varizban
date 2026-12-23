package ir.varizban.app;

import java.io.*;
import java.net.*;
import java.util.concurrent.*;

/** Single owner for a download. Every pause invalidates the currently open response. */
final class XTransfer {
    interface Progress {void update(String step,int percent);}
    interface Source {HttpURLConnection open(int offset)throws Exception;}
    final Progress progress;
    private boolean paused,cancelled,finished;
    private int generation;
    private HttpURLConnection connection;
    XTransfer(Progress progress){this.progress=progress;}
    synchronized boolean paused(){return paused;}
    synchronized boolean cancelled(){return cancelled;}
    synchronized void attach(HttpURLConnection c)throws InterruptedException{
        check();
        connection=c;
    }
    private void interruptRead(){
        generation++;
        HttpURLConnection old=connection;
        connection=null;
        if(old!=null)ProxyTransport.worker.newThread(old::disconnect).start();
    }
    synchronized void pause(boolean value){
        if(cancelled||finished||paused==value)return;
        paused=value;
        if(value)interruptRead();
        notifyAll();
    }
    synchronized void cancel(){
        if(finished||cancelled)return;
        cancelled=true;paused=false;
        interruptRead();
        notifyAll();
    }
    synchronized void check()throws InterruptedException{
        if(cancelled||Thread.currentThread().isInterrupted())throw new InterruptedException();
    }
    synchronized void finish()throws InterruptedException{
        check();
        finished=true;
    }
    private synchronized int ready()throws InterruptedException{
        while(paused)wait();
        check();
        return generation;
    }
    private synchronized boolean stale(int epoch)throws InterruptedException{
        check();return epoch!=generation;
    }
    void copy(Source source,File file,int expected,String step)throws Exception{
        int total=0,last=-1;
        long remaining=TimeUnit.MINUTES.toNanos(5);
        byte[] buffer=new byte[65536];
        progress.update(step,0);
        try(RandomAccessFile out=new RandomAccessFile(file,"rw")){
            out.setLength(0);
            while(total<expected){
                int epoch=ready();
                long start=System.nanoTime();
                HttpURLConnection response=null;
                try{
                    response=source.open(total);
                    if(stale(epoch))continue;
                    int code=response.getResponseCode();
                    if(code==200){
                        total=0;out.setLength(0);out.seek(0);
                    }else if(code!=206||! ("bytes "+total+"-"+(expected-1)+"/"+expected).equals(response.getHeaderField("Content-Range"))){
                        throw new IOException("range");
                    }
                    try(InputStream in=response.getInputStream()){
                        while(!stale(epoch)){
                            if(System.nanoTime()-start>remaining)throw new SocketTimeoutException();
                            int n=in.read(buffer);
                            if(stale(epoch))break;
                            if(n<0)throw new EOFException();
                            if(n>expected-total)throw new IOException("size");
                            out.write(buffer,0,n);total+=n;
                            int percent=(int)(total*100L/expected);
                            if(percent!=last){last=percent;progress.update(step,percent);}
                            if(total==expected)break;
                        }
                    }
                }catch(IOException e){if(!stale(epoch))throw e;}
                finally{
                    synchronized(this){connection=null;}
                    if(response!=null)response.disconnect();
                    remaining-=System.nanoTime()-start;
                }
            }
            ready();out.getFD().sync();
        }
    }
}
