package ir.varizban.app;

import java.io.*;
import java.net.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;

class TransferChecks {
    static final byte[] sample=new byte[196608];
    static HttpURLConnection response(int start,boolean invalid)throws Exception{
        return new HttpURLConnection(new URL("https://test.invalid/")){
            public void connect(){}
            public boolean usingProxy(){return false;}
            public void disconnect(){}
            public int getResponseCode(){return start>0?206:200;}
            public String getHeaderField(String key){return invalid?"bytes 0-1/2":"bytes "+start+"-"+(sample.length-1)+"/"+sample.length;}
            public InputStream getInputStream(){return new ByteArrayInputStream(sample,start,sample.length-start);}
        };
    }
    public static void main(String[] args)throws Exception{
        new Random(1).nextBytes(sample);
        File part=File.createTempFile("transfer-test",".part");
        ExecutorService executor=Executors.newSingleThreadExecutor();
        try{
            for(int n=0;n<4;n++){
                int scenario=n;
                CountDownLatch latch=new CountDownLatch(1);
                List<Integer> offsets=new ArrayList<>();
                XTransfer[] ctrl=new XTransfer[1];
                ctrl[0]=new XTransfer((step,pct)->{
                    if(latch.getCount()>0&&pct>0){
                        ctrl[0].pause(true);latch.countDown();
                    }
                });
                Future<Void> result=executor.submit(()->{
                    ctrl[0].copy(offset->{
                        offsets.add(offset);
                        return response(scenario==1?0:offset,scenario==2);
                    },part,sample.length,"test");
                    return null;
                });
                if(!latch.await(3,TimeUnit.SECONDS)||result.isDone()||part.length()!=65536)throw new AssertionError();
                if(n==3)ctrl[0].cancel();else ctrl[0].pause(false);
                try{
                    result.get(4,TimeUnit.SECONDS);
                    if(n>1||!offsets.equals(Arrays.asList(0,65536))||!Arrays.equals(sample,Files.readAllBytes(part.toPath())))throw new AssertionError();
                }catch(ExecutionException e){
                    if(!(n==2&&e.getCause() instanceof IOException||n==3&&e.getCause() instanceof InterruptedException))throw e;
                }
            }
            try{
                new XTransfer((s,p)->{}).copy(offset->response(0,false),part,sample.length+1,"test");
                throw new AssertionError();
            }catch(EOFException expected){}
            System.out.println("PASS downloads: pause, 206 resume, 200 restart, invalid range, cancellation and truncation.");
        }finally{executor.shutdownNow();part.delete();}
    }
}
