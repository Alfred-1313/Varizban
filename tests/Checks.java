package ir.varizban.app;

import java.net.*;
import java.util.*;

final class Checks {
    static int checks;
    static void ok(boolean v) {
        checks++;
        if(!v)throw new AssertionError("case "+checks);
    }
    static void amount(String text,long amount) {
        Deposit d=Deposit.parse(text);
        ok(amount==0?d==null:d!=null&&d.rials==amount);
    }
    public static void main(String[] args)throws Exception {
        ok(AlertTemplate.selected("","Unknown")==0);
        ok(AlertTemplate.selected("DemoBank","OtherBank")==-1);
        ok(AlertTemplate.selected("Example,DemoBank","demobank")==2);
        ok(!AlertTemplate.anySender("",false));
        ok(!AlertTemplate.anySender("DemoBank",true));
        ok(AlertTemplate.anySender("",true));
        Deposit sample=Deposit.parse(Deposit.SAMPLES[0]);
        AlertTemplate legacy=AlertTemplate.forEvent("",false,"OtherBank",sample);
        ok(legacy.origin.isEmpty()&&legacy.amount==0&&legacy.body("",false).equals("پیامک جدید"));
        ok(AlertTemplate.forEvent("DemoBank",false,"OtherBank",sample)==null);
        ok(AlertTemplate.forEvent("DemoBank",false,"OtherBank",null)==null);
        ok(AlertTemplate.forEvent("DemoBank",true,"OtherBank",sample)==null);
        AlertTemplate matched=AlertTemplate.forEvent("DemoBank",false,"demobank",sample);
        ok(matched.index==1&&matched.origin.isEmpty());
        ok(matched.body("DemoBank",false).startsWith("<blockquote>DemoBank</blockquote>\nواریز شناسایی شد\n123,450 ریال"));
        ok(AlertTemplate.forEvent("DemoBank",false,"demobank",null).body("DemoBank",false).equals("پیامک جدید"));
        ok(AlertTemplate.forEvent("09120000000",false,"+989120000000",sample).body("09120000000",false).contains("<blockquote>09120000000</blockquote>"));
        AlertTemplate any=AlertTemplate.forEvent("",true,"+989120000000",sample);
        ok(any.body("",true).equals("<blockquote>+989120000000</blockquote>\nواریز شناسایی شد\n123,450 ریال\nبرای بررسی • تأیید بانکی نشده"));
        ok(any.body("",false).equals("پیامک جدید"));
        ok(AlertTemplate.forEvent("",true,"OtherBank",Deposit.parse(Deposit.SAMPLES[1])).body("",true).startsWith("<blockquote>OtherBank</blockquote>\nواریز شناسایی شد\n250,000 ریال"));
        for(String invalid:new String[]{null,"","Demo\nBank","<b>Bank</b>","Bank&Co","123:abc","A".repeat(25)}){
            AlertTemplate rejected=AlertTemplate.forEvent("",true,invalid,sample);
            ok(rejected.origin.isEmpty()&&rejected.amount==0&&rejected.body("",true).equals("پیامک جدید"));
        }
        for(String other:new String[]{Deposit.SAMPLES[2],Deposit.SAMPLES[3],"پیام معمولی","واریز: ۱۵۰۰ ریال\nکد ورود آزمایشی"}){
            AlertTemplate generic=AlertTemplate.forEvent("",true,"DemoBank",Deposit.parse(other));
            ok(generic.origin.isEmpty()&&generic.amount==0&&generic.body("",true).equals("پیامک جدید"));
        }
        ok(new AlertTemplate(0,5000,"").body("",true).equals("پیامک جدید"));
        ok(new AlertTemplate(0,5000,"<bad>").body("",true).equals("پیامک جدید"));
        ok(new AlertTemplate(0,Deposit.LIMIT+1,"DemoBank").body("",true).equals("پیامک جدید"));
        ok(AlertTemplate.TEST.body("",true).equals("آزمون اعلان واریزبان"));
        ok(AlertTemplate.TEST.body("DemoBank",false).equals("آزمون اعلان واریزبان"));
        ok(!AlertTemplate.valid("invalid","-10000"));
        try{AlertTemplate.senders("<b>bank</b>");throw new AssertionError();}catch(IllegalArgumentException expected){}
        String alert=URLDecoder.decode(new String(any.form("123456","",true),java.nio.charset.StandardCharsets.US_ASCII),"UTF-8");
        ok(alert.equals("chat_id=123456&parse_mode=HTML&protect_content=true&text="+any.body("",true)));
        ok(!alert.contains("موجودی")&&!alert.contains("نمونه")&&!alert.contains("980,000"));
        ok(URLDecoder.decode(new String(legacy.form("123456","",false),java.nio.charset.StandardCharsets.US_ASCII),"UTF-8").endsWith("text=پیامک جدید"));
        amount(Deposit.SAMPLES[0],123450);
        amount(Deposit.SAMPLES[1],250000);
        amount(Deposit.SAMPLES[2],0);
        amount(Deposit.SAMPLES[3],0);
        amount(Deposit.SAMPLES[4],350000);
        amount(Deposit.SAMPLES[5],450000);
        amount("واریزی مبلغ: ۱۰,۰۰۰ ریال",10000);
        amount("واریز نقدی: +۲۳۵٬۶۰۰ ریال",235600);
        amount("بستانکاری: 55,000 ریال",55000);
        amount("۱۲۰۰۰ تومان به کارت شما واریز گردید",120000);
        amount("واریز کارت به کارت به مبلغ ۶٬۰۰۰ ریال",6000);
        amount("واریز وجه\nمانده: ۶۰۰۰۰ ریال",0);
        amount("واریز وجه\nمبلغ: ۱۹ ریال\nواریز: ۳۵ ریال",0);
        amount("واریز وجه\nمبلغ: ۱۹ ریال\nرمز",0);
        amount("مبلغ ۱۰۰ ریال به حساب شما واریز نشد",0);
        amount("مبلغ ۱۰۰ ریال به حساب شما واریز شد\nکد ورود آزمایش",0);
        amount("واریز: ۲۸۴٬۶۱۰ ریال\nمانده: ۸۱۴۰۰۰ ریال",284610);
        amount("واريز: ٢٨٬٤٦١ تومان",284610);
        amount("واریزی: ۱۲,۵۰۰ ﷼",12500);
        amount("افزایش موجودی +۵۰۰ تومان",5000);
        amount("بستانكار: 123ریال",123);
        amount("مبلغ واریز: ۱۲۳۴۵۶ ریال",123456);
        amount("واریز:\u200f ۲۸۴٬۶۱۰ ریال\r\nمانده: ۲۳۴",284610);
        amount("بلو\r\nواریز پول\r\nمشتری عزیز، 284,610ریال به حساب شما نشست.",284610);
        for(String bad:new String[]{"",null,"واریز: 1,23 ریال","واریز: ۰۰ ریال","واریز: -۸۰۰ ریال",
          "واریز: ۳۰۰.۵ ریال","واریز: 999999999999999 تومان","واریز: ۵۰۰",
          "حساب: ۲۸۴۶۱۰\nمانده: ۲۸۴۶۱۰ ریال","واریز: ۵۰ ریال\nواریز: ۵۰ ریال",
          "واریز: ۱ ریال\n برداشت: ۲۳", "واریز: ۲۸۴۶۱۰ ریال\nرمز ورود",
          "موجودی: ۴۰۰ ریال\nواریز پول","برداشت: ۱۰ ریال","لغو\nواریز: ۲۵۰ ریال",
          "واریز: ۲۵۰ ریال\nبرگشت", "واریز: ۱ ریال\nOTP","واریز: ۲۵۰ ریال\nhttps://test.invalid",
          "واریز ناموفق: ۱۰۰ ریال","واریز: ۴۰۰ ریال انجام نشد","واریز: ۴۰۰ ریال\nدرخواست"})amount(bad,0);
        ok(Deposit.sender("*").isEmpty());
        ok(Deposit.sender("۰۹۱۲۱۲۳۴۵۶۷").equals("+989121234567"));
        ok(Deposit.sender("TejaratBank").equals("tejaratbank"));
        Deposit d=Deposit.parse(Deposit.SAMPLES[0]);
        ok(Deposit.accepts("TejaratBank،blu","Blu",2,0,0,0,0,719,0,0,d));
        ok(!Deposit.accepts("blu","notblu",2,0,0,0,0,719,0,0,d));
        ok(!Deposit.accepts("*","blu",2,0,0,0,0,719,0,0,d));
        ok(!Deposit.accepts("blu","blu",2,1,0,0,0,719,0,0,d));
        ok(!Deposit.accepts("blu","blu",1,0,0,0,0,719,0,0,d));
        ok(!Deposit.accepts("blu","blu",0,0,0,0,0,719,123451,0,d));
        ok(!Deposit.accepts("blu","blu",0,0,0,0,0,719,0,123449,d));
        ok(Deposit.accepts("blu","blu",2,2,2,1260,300,0,123450,123450,d));
        ok(!Deposit.accepts("blu","blu",2,2,2,1260,300,300,0,0,d));
        ok(Deposit.accepts("blu","blu",2,2,2,500,700,500,0,0,d));
        ok(!Deposit.accepts("blu","blu",2,2,2,500,700,710,0,0,d));
        for(String bad:new String[]{"http://host","file:///tmp","https://abc@b.test/","https://a.test/#x","https://","https://a.test:0","https://a.test\nx","https://☃.test"})ok(Delivery.host(bad).isEmpty());
        ok(Delivery.host("https://bot.example:8443/path?t=hidden").equals("bot.example:8443"));
        String shared="https://bot.example/telegram/sms_webhook.php?key=demo";
        ok(Delivery.sharedLink("نشانی وب‌هوک\n"+shared).equals(shared));
        ok(Delivery.sharedLink("https://example.invalid/another").isEmpty());
        ok(Delivery.sharedLink("http://bot.example/sms_webhook.php").isEmpty());
        ok(Delivery.sharedLink(shared+"\n"+shared).isEmpty());
        ok(Delivery.sharedLink(null).isEmpty());
        String key=String.join("", Collections.nCopies(64,"a"));
        String post=URLDecoder.decode(Delivery.body(0,d.type,d.rials,"+989121234567",0,key),"UTF-8");
        ok(post.equals("text=ALFI|واریز پول: 123450 ریال&sender=+989121234567&time=1970-01-01T00:00:00Z"));
        ok(Delivery.body(0,d.type,d.rials,"",0,key).contains("&sender=&time="));
        ok(!Deposit.alfiText(Deposit.STANDARD,d.rials).contains("پول"));
        ok(Deposit.alfiText(Deposit.BLU,284610).equals("ALFI|واریز پول: 284610 ریال"));
        ok(Deposit.parse("واریز پول: 284610 ریال")==null);
        String json=Delivery.body(1,d.type,d.rials,"TejaratBank",0,key);
        ok(json.contains("\"amount_rial\":123450")&&!json.contains("TejaratBank"));
        try{Delivery.body(1,d.type,5,"bad&sender",0,key);ok(false);}catch(java.io.IOException e){ok(true);}
        Random random=new Random(122);
        for(int i=0;i<1000;i++){
            long n=1+random.nextInt(1_000_000_000);
            amount(String.format(Locale.US,"واریز: %,d ریال\nمانده: ۵۰ ریال",n),n);
            amount(String.format(Locale.US,"واریز: %,d تومان\nکد ورود",n),0);
        }
        System.out.println("PASS "+checks+" domain checks");
    }
}
