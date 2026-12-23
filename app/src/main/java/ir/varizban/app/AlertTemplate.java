package ir.varizban.app;

import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** A closed set of notifications. Never takes an SMS body or a free-form text template. */
final class AlertTemplate {
    static final AlertTemplate TEST=new AlertTemplate(-1,0,"");
    final int index;
    final long amount;
    final String origin;
    AlertTemplate(int index,long amount,String origin){
        this.index=index;this.amount=amount;this.origin=origin;
    }
    // An empty list in earlier releases only authorized a generic notification.
    static boolean anySender(String list,boolean optedIn){
        return optedIn&&list.isEmpty();
    }
    private static boolean validSender(String id){
        return id!=null&&id.matches("[a-zA-Z0-9+_.-]{2,24}")&&!Deposit.sender(id).isEmpty();
    }
    static boolean valid(String token,String chat){
        return token!=null&&chat!=null&&token.matches("[1-9][0-9]{4,17}:[A-Za-z0-9_-]{30,90}")&&chat.matches("[1-9][0-9]{2,16}");
    }
    static List<String> senders(String list){
        List<String> approved=new ArrayList<>();
        if(list.isEmpty())return approved;
        for(String s:list.split("[,،\\n]",-1)){
            String id=s.trim();
            if(!validSender(id)||approved.size()>=30)
                throw new IllegalArgumentException();
            approved.add(id);
        }
        return approved;
    }
    static int selected(String list,String sender){
        if(list.isEmpty())return 0;
        List<String> options=senders(list);
        for(int i=0;i<options.size();i++)if(Deposit.sender(options.get(i)).equals(Deposit.sender(sender)))return i+1;
        return -1;
    }
    static AlertTemplate forEvent(String list,boolean optedIn,String sender,Deposit deposit){
        int index=selected(list,sender);
        if(index<0)return null;
        if(deposit==null)return new AlertTemplate(index,0,"");
        if(index>0)return new AlertTemplate(index,deposit.rials,"");
        if(!anySender(list,optedIn)||!validSender(sender))return new AlertTemplate(0,0,"");
        return new AlertTemplate(0,deposit.rials,sender);
    }
    String body(String list,boolean optedIn){
        if(this==TEST)return "آزمون اعلان واریزبان";
        String quote;
        if(list.isEmpty()){
            if(index!=0||!anySender(list,optedIn)||!validSender(origin))return "پیامک جدید";
            quote=origin;
        }else{
            List<String> approved=senders(list);
            if(index<1||index>approved.size())throw new IllegalArgumentException();
            quote=approved.get(index-1);
        }
        if(amount<=0||amount>Deposit.LIMIT)return "پیامک جدید";
        return "<blockquote>"+quote+"</blockquote>\nواریز شناسایی شد\n"+String.format(Locale.US,"%,d",amount)+" ریال\nبرای بررسی • تأیید بانکی نشده";
    }
    byte[] form(String chat,String list,boolean optedIn)throws Exception{
        if(!chat.matches("[1-9][0-9]{2,16}"))throw new IllegalArgumentException();
        String fixed=body(list,optedIn);
        return ("chat_id="+chat+"&parse_mode=HTML&protect_content=true&text="+URLEncoder.encode(fixed,"UTF-8")).getBytes(StandardCharsets.US_ASCII);
    }
}
