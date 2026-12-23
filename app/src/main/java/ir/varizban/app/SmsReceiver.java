package ir.varizban.app;

import android.content.*;
import android.provider.Telephony.Sms.Intents;
import android.telephony.SmsMessage;

public final class SmsReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context,Intent intent) {
        if(!Intents.SMS_RECEIVED_ACTION.equals(intent.getAction()))return;
        Store store=new Store(context);
        if(!store.on())return;
        long at=System.currentTimeMillis();
        PendingResult result=goAsync();
        Store.IO.execute(()->{
            try {
                SmsMessage[] parts=Intents.getMessagesFromIntent(intent);
                if(parts==null || parts.length==0 || parts.length>24)return;
                String from=parts[0].getOriginatingAddress();
                if(from==null||from.length()>128)return;
                String safeOrigin=Deposit.latin(from).replace(" ","");
                if(!safeOrigin.matches("[a-zA-Z0-9+._-]{2,24}")||Deposit.sender(safeOrigin).isEmpty())safeOrigin="";
                StringBuilder body=new StringBuilder();
                for(SmsMessage p:parts){
                    if(!from.equals(p.getOriginatingAddress())||p.getMessageBody()==null)return;
                    body.append(p.getMessageBody());
                }
                String localText=body.toString();
                Deposit d=Deposit.parse(localText);
                AlertJob.onEvent(store,safeOrigin,d,at);
                if(d==null)return;
                int index=intent.getIntExtra("android.telephony.extra.SLOT_INDEX",intent.getIntExtra("slot",-1));
                int slot=(index==0||index==1)?index+1:0;
                store.receive(d,safeOrigin,slot,parts[0].getTimestampMillis(),at,localText);
            } catch(Exception e){store.p.edit().putBoolean("receiveError",true).apply();}
            finally {result.finish();}
        });
    }
}
