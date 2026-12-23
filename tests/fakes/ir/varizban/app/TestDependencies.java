package ir.varizban.app;
// Synthetic endpoints are never opened. Only this test process uses these stand-ins.
class Vault {
    static String open(String url){return url;}
    static String seal(String data){return data;}
}
class SendJob {boolean stopped;}
class Ui {static String fa(int n){return String.valueOf(n);}}
class ProxyTransport {static final java.util.concurrent.ThreadFactory worker=java.util.concurrent.Executors.defaultThreadFactory();}
class MonitoringNotice {
    static boolean active;
    static boolean allowed=true;
    static boolean allowed(android.content.Context c){return allowed;}
    static void refresh(Store store){active=store.on();}
}
class ProxySettings {
    static final java.util.List<String> forms=new java.util.ArrayList<>();
    final java.util.function.BooleanSupplier enabled;
    ProxySettings(java.util.function.BooleanSupplier enabled){this.enabled=enabled;}
    static ProxySettings route(android.content.Context c, java.util.function.BooleanSupplier enabled){return new ProxySettings(enabled);}
    int request(java.net.URL url,int mode,byte[] data,Object unused){
        if(!enabled.getAsBoolean()||!"api.telegram.org".equals(url.getHost())||!url.getPath().endsWith("/sendMessage"))
            throw new AssertionError("invalid destination or cancelled job");
        forms.add(java.net.URLDecoder.decode(new String(data,java.nio.charset.StandardCharsets.US_ASCII),java.nio.charset.StandardCharsets.UTF_8));
        return 200;
    }
}
class Delivery {
    static int posts;
    static boolean fail;
    static String expectSender="DemoBank";
    static long expectAmount=123450;
    static String host(String url){return java.net.URI.create(url).getHost();}
    static int post(Object route,String dest,int format,int template,long amount,String sender,long at,String key) throws Exception {
        if(template!=(expectAmount==123450?Deposit.BLU:Deposit.STANDARD))throw new AssertionError("template lost from queue");
        if(!dest.startsWith("https://bot.invalid/")||amount!=expectAmount||!sender.equals(expectSender)||key.length()!=64)
            throw new AssertionError("incorrect payload");
        posts++;
        if(fail)throw new java.io.IOException();
        return 200;
    }
}
