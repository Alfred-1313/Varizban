package ir.varizban.app;
import java.util.*;
import org.json.*;
import android.content.Context;

public final class StoreChecks {
    static int checks;
    static void ok(boolean v){
        checks++;
        if(!v)throw new AssertionError("store case "+checks);
    }
    static Rule rule(String path){
        Rule r=new Rule();
        r.name="نمونه";r.senders="DemoBank,TejaratBank";r.mode=2;r.sim=1;
        r.domain="bot.invalid";r.encrypted="https://bot.invalid/"+path;
        return r;
    }
    public static void main(String[] args) throws Exception {
        try {
            Context c=new Context();Store store=new Store(c);
            Rule first=rule("a"); Rule same=rule("a");Rule second=rule("b");
            first.include="تجارت، بلو";first.exclude="خرید";
            ok(first.keywords(Deposit.SAMPLES[0]));
            ok(!first.keywords("تجارت خرید"));
            first.allWords=true;
            ok(!first.keywords("بلو"));
            ok(first.keywords("تجارت و بلو"));
            first.allWords=false;
            List<Rule> set=Arrays.asList(first,same,second);
            String backup=Rule.encode(set,true);
            ok(!backup.contains("invalid")&&!backup.contains("url")&&!backup.contains(first.id));
            List<Rule> restored=Rule.decode(backup,true);
            ok(restored.size()==3 && !restored.get(0).enabled && restored.get(0).encrypted.isEmpty());
            ok(restored.get(0).senders.equals(first.senders)&&restored.get(0).sim==1);
            ok(restored.get(0).include.equals(first.include)&&restored.get(0).exclude.equals(first.exclude));
            ok(!Rule.decode(Rule.encode(set,false),true).get(0).enabled);
            for(String invalid:new String[]{"","{}","[]","{\"varizban\":4,\"rules\":[]}",backup.replace("DemoBank","*")}) {
                try{Rule.decode(invalid,true);ok(false);}catch(JSONException expected){ok(true);}
            }
            store.save(set);
            ok(!store.on());
            ok(!MonitoringNotice.active);
            try{store.setOn(true);ok(false);}catch(IllegalStateException expected){ok(true);}
            c.permission=true;
            Deposit deposit=Deposit.parse(Deposit.SAMPLES[0]);
            long at=System.currentTimeMillis();
            store.receive(deposit,"DemoBank",1,at,at,Deposit.SAMPLES[0]);
            ok(store.events().length()==0);
            store.setOn(true);
            ok(MonitoringNotice.active);
            store.setOn(false);
            ok(!MonitoringNotice.active);
            store.setOn(true);
            store.receive(deposit,"Untrusted",1,at,at,Deposit.SAMPLES[0]);
            store.receive(deposit,"DemoBank",2,at,at,Deposit.SAMPLES[0]);
            store.receive(deposit,"DemoBank",1,at-Store.TTL-1,at,Deposit.SAMPLES[0]);
            store.receive(Deposit.parse(Deposit.SAMPLES[1]),"DemoBank",1,at,at,Deposit.SAMPLES[0]);
            ok(store.events().length()==0);
            store.receive(deposit,"DemoBank",1,at,at,Deposit.SAMPLES[0]);
            store.receive(deposit,"DemoBank",1,at,at+1,Deposit.SAMPLES[0]);
            ok(store.events().length()==2&&c.scheduler.next!=null);
            ok(!store.events().toString().contains("آزمایشی")&&!store.events().toString().contains("حساب"));
            store.clearHistory();
            ok(store.events().length()==2);
            store.drain(new SendJob());store.drain(new SendJob());
            ok(Delivery.posts==2 && Store.state(store.events().getJSONObject(0)).equals("ok"));
            store.receive(deposit,"DemoBank",1,at,at+20,Deposit.SAMPLES[0]);
            store.drain(new SendJob());
            ok(Delivery.posts==2);
            Delivery.fail=true;
            store.receive(deposit,"DemoBank",1,at+1000,at,Deposit.SAMPLES[0]);
            store.drain(new SendJob());store.drain(new SendJob());
            ok(Delivery.posts==4&&Store.state(store.events().getJSONObject(2)).equals("unknown"));
            store.receive(deposit,"DemoBank",1,at+2000,at,Deposit.SAMPLES[0]);
            store.setOn(false);
            store.drain(new SendJob());
            ok(Delivery.posts==4&&Store.state(store.events().getJSONObject(4)).equals("cancelled"));
            store.setOn(true);
            store.receive(deposit,"DemoBank",1,at-Store.TTL-1000,at-Store.TTL-1000,Deposit.SAMPLES[0]);
            store.drain(new SendJob());
            ok(Delivery.posts==4&&Store.state(store.events().getJSONObject(6)).equals("expired"));
            store.clearHistory();
            ok(store.events().length()==0);
            store.receive(deposit,"DemoBank",1,at,at+30,Deposit.SAMPLES[0]);
            ok(store.events().length()==0);
            Rule local=rule("unused");local.encrypted="";local.domain="";
            store.save(Arrays.asList(local));ok(!store.on());
            store.setOn(true);
            store.receive(deposit,"DemoBank",1,at+4000,at,Deposit.SAMPLES[0]);
            store.drain(new SendJob());
            ok(Delivery.posts==4&&Store.state(store.events().getJSONObject(0)).equals("local"));
            c.permission=false;
            store.receive(deposit,"DemoBank",1,at+5000,at,Deposit.SAMPLES[0]);
            ok(store.events().length()==1&&!store.on());
            c.permission=true;
            Rule any=new Rule();any.name="بازبینی";any.anySender=true;
            ok(any.valid()&&any.matches("NewSender",0,10,deposit));
            ok(!any.matches("NewSender",0,10,null));
            Rule unsafe=rule("bad");unsafe.anySender=true;unsafe.senders="";
            ok(!unsafe.valid()&&!unsafe.matches("NewSender",0,10,deposit));
            try{store.save(Arrays.asList(unsafe));ok(false);}catch(IllegalArgumentException expected){ok(true);}
            Rule cloned=Rule.decode(Rule.encode(Arrays.asList(any),true),true).get(0);
            ok(cloned.anySender&&!cloned.enabled&&cloned.encrypted.isEmpty());
            store.clearHistory();store.save(Arrays.asList(any,first));store.setOn(true);
            store.receive(deposit,"UnknownBank",1,at+8000,at,Deposit.SAMPLES[0]);
            store.drain(new SendJob());
            ok(Delivery.posts==4&&store.events().length()==1);
            ok(Store.state(store.events().getJSONObject(0)).equals("review"));
            ok(!store.events().toString().contains("UnknownBank"));
            store.receive(deposit,"DemoBank",1,at+9000,at,Deposit.SAMPLES[0]);
            store.receive(deposit,"DemoBank",1,at+9000,at,Deposit.SAMPLES[0]);
            ok(store.events().length()==2);
            ok(Store.state(store.events().getJSONObject(1)).equals("queued"));
            Delivery.fail=false;store.drain(new SendJob());
            ok(Delivery.posts==5&&store.events().length()==2);
            store.receive(deposit,"",0,at+12000,at,Deposit.SAMPLES[0]);
            store.drain(new SendJob());ok(Delivery.posts==5&&store.events().length()==3);
            any.include="تجارت";store.save(Arrays.asList(any));store.setOn(true);
            store.receive(deposit,"OtherBank",1,at+13000,at,Deposit.SAMPLES[0]);
            ok(store.events().length()==3);
            // Direct delivery is opt-in. Existing RC4 sender-specific rules must remain specific.
            Rule direct=rule("a");
            direct.include="فقط";direct.exclude="بلو";direct.min=900000L;direct.end=1;
            JSONObject legacy=direct.json(false);
            legacy.remove("direct");
            ok(!Rule.read(legacy,false).direct);
            direct.direct=true;
            ok(direct.valid()&&direct.matches("Unlisted",2,123,deposit)&&direct.keywords(Deposit.SAMPLES[0]));
            ok(!direct.matches("Unlisted",2,123,null));
            ok(direct.matches("",0,0,Deposit.parse(Deposit.SAMPLES[1])));
            Rule duplicate=Rule.read(direct.json(false),false);
            duplicate.id=UUID.randomUUID().toString();
            duplicate.senders="";
            ok(duplicate.valid());
            Rule copy=Rule.decode(Rule.encode(Arrays.asList(duplicate),true),true).get(0);
            ok(copy.direct&&!copy.enabled&&copy.encrypted.isEmpty());
            store.clearHistory();any.include="";
            store.save(Arrays.asList(any,direct,duplicate));store.setOn(true);
            String[] origins={"TejaratBank","NewBank","09120000000","+989999999999",""};
            for(int i=0;i<origins.length;i++){
                long timestamp=at+20000+i;
                String raw=Deposit.SAMPLES[i%2];
                Deposit sample=Deposit.parse(raw);
                Delivery.expectAmount=sample.rials; Delivery.expectSender=origins[i];
                store.receive(sample,origins[i],i%3,timestamp,at,raw);
                store.receive(sample,origins[i],i%3,timestamp,at,raw);
                ok(store.events().length()==i+1);
                store.drain(new SendJob());
                ok(Delivery.posts==6+i);
                ok(Store.state(store.events().getJSONObject(i)).equals("ok"));
                ok(!store.events().getJSONObject(i).has("sender"));
            }
            for(int i=2;i<4;i++){
                store.receive(Deposit.parse(Deposit.SAMPLES[i]),"NewBank",2,at+31000+i,at,Deposit.SAMPLES[i]);
                store.drain(new SendJob());ok(Delivery.posts==10);
            }
            for(int i=4;i<=5;i++){
                String raw=Deposit.SAMPLES[i];
                Deposit sample=Deposit.parse(raw);
                Delivery.expectSender="ChangedBank";
                Delivery.expectAmount=sample.rials;
                store.receive(sample,"ChangedBank",1,at+32000+i,at,raw);
                store.drain(new SendJob());
                ok(Delivery.posts==11+i-4);
                ok(Store.state(store.events().getJSONObject(i+1)).equals("ok"));
            }
            direct.direct=false;
            ok(!direct.matches("NewBank",2,123,deposit));
            ok(!direct.keywords(Deposit.SAMPLES[0]));
            direct.direct=true;direct.enabled=false;
            ok(!direct.matches("NewBank",2,123,deposit));
            System.out.println("PASS "+checks+" storage, routing, deduplication, backup and permission tests (test double for Android framework).");
        }finally{Store.IO.shutdownNow();}
    }
}
