package ir.varizban.app;

import com.sun.net.httpserver.HttpsServer;
import com.sun.net.httpserver.HttpsConfigurator;
import java.net.*;
import java.util.*;
import java.util.concurrent.atomic.*;
import java.security.KeyStore;
import javax.net.ssl.*;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.charset.StandardCharsets;

public final class WebhookChecks {
    public static void main(String[] args) throws Exception {
        KeyStore local=KeyStore.getInstance("PKCS12");
        char[] pass="test-loopback-only".toCharArray();
        try(var in=Files.newInputStream(Path.of(args[0]))) {local.load(in,pass);}
        KeyManagerFactory keys=KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
        keys.init(local,pass);
        TrustManagerFactory trust=TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
        trust.init(local);
        SSLContext ssl=SSLContext.getInstance("TLS");
        ssl.init(keys.getKeyManagers(),trust.getTrustManagers(),null);
        HttpsServer server=HttpsServer.create(new InetSocketAddress(InetAddress.getByName("127.0.0.1"),0),0);
        server.setHttpsConfigurator(new HttpsConfigurator(ssl));
        AtomicInteger hits=new AtomicInteger();
        List<String> results=Collections.synchronizedList(new ArrayList<>());
        server.createContext("/", x->{
            try {
                String route=x.getRequestURI().getPath();
                hits.incrementAndGet();
                String payload=new String(x.getRequestBody().readAllBytes(),StandardCharsets.UTF_8);
                results.add(x.getRequestMethod()+" "+x.getRequestHeaders().getFirst("Content-Type")+" "+
                    x.getRequestHeaders().getFirst("Idempotency-Key")+" "+URLDecoder.decode(payload,"UTF-8"));
                if(route.equals("/lost"))return;
                if(route.equals("/redirect"))x.getResponseHeaders().add("Location","/do-not-follow");
                int code=route.equals("/redirect")?307:route.equals("/reject")?403:200;
                x.sendResponseHeaders(code,-1);
            }finally{x.close();}
        });
        String origin="https://127.0.0.1:"+server.getAddress().getPort();
        String key="c".repeat(64);
        server.start();
        try{
            try{
                Delivery.post(origin+"/untrusted",0,Deposit.STANDARD,284610,"DemoBank",0,key);
                throw new AssertionError("should reject untrusted cert");
            }catch(SSLHandshakeException expected){}
            // Only this test process trusts its own one-time localhost certificate.
            HttpsURLConnection.setDefaultSSLSocketFactory(ssl.getSocketFactory());
            if(Delivery.post(origin+"/alfi",0,Deposit.STANDARD,284610,"DemoBank",0,key)!=200)throw new AssertionError("ALFI");
            if(Delivery.post(origin+"/simple",1,Deposit.STANDARD,284610,"DemoBank",0,key)!=200)throw new AssertionError("JSON");
            if(Delivery.post(origin+"/redirect",0,Deposit.STANDARD,284610,"DemoBank",0,key)!=307)throw new AssertionError("redirect");
            if(Delivery.post(origin+"/reject",0,Deposit.STANDARD,284610,"DemoBank",0,key)!=403)throw new AssertionError("rejection");
            if(hits.get()!=4)throw new AssertionError("retry/redirect");
            if(!results.get(0).equals("POST application/x-www-form-urlencoded; charset=UTF-8 "+key+" text=ALFI|واریز: 284610 ریال&sender=DemoBank&time=1970-01-01T00:00:00Z"))throw new AssertionError("form mismatch");
            if(!results.get(1).equals("POST application/json; charset=UTF-8 "+key+" {\"amount_rial\":284610,\"received_at\":\"1970-01-01T00:00:00Z\",\"id\":\""+key+"\"}"))throw new AssertionError("JSON mismatch");
            if(Delivery.probe(origin+"/alfi",0)!=200||Delivery.probe(origin+"/simple",1)!=200)throw new AssertionError("probe failed");
            if(!results.get(4).endsWith("null event=connection_test&text=")||!results.get(5).endsWith("null {\"event\":\"connection_test\"}"))throw new AssertionError("unexpected probe content");
            System.out.println("PASS: probe forms contain no transaction or personal data.");
            String sample=Deposit.SAMPLES[0].replace("۱۲۳٬۴۵۰","۲۸۴٬۶۱۰");
            Deposit d=Deposit.parse(sample);
            if(d==null||Delivery.post(origin+"/alfi",0,d.type,d.rials,"+989120000000",0,key)!=200)throw new AssertionError("unlisted bank");
            if(!results.get(6).endsWith("text=ALFI|واریز پول: 284610 ریال&sender=+989120000000&time=1970-01-01T00:00:00Z"))throw new AssertionError("amount extraction");
            System.out.println("PASS: synthetic Blu from new sender, exact rial amount, no original text or balance.");
            System.out.println("PASS: loopback HTTPS only. ALFI and JSON exact bodies, idempotency, invalid TLS, redirect refusal, 403, no retries.");
            RouteChecks.run(origin,key,hits,results);
            if(args.length>1)XChecks.run(origin,hits,key,new java.io.File(args[1]));
        }finally{server.stop(0);}
    }
}
