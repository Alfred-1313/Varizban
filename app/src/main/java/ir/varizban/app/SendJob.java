package ir.varizban.app;

import android.app.job.*;
import java.util.concurrent.*;

public final class SendJob extends JobService {
    volatile boolean stopped;
    private static final ExecutorService NETWORK=Executors.newSingleThreadExecutor();
    @Override public boolean onStartJob(JobParameters params) {
        stopped=false;
        Store store=new Store(this);
        NETWORK.execute(()->{
            boolean retry=false;
            try {store.drain(this);}catch(Exception e){retry=true;}
            if(!stopped){
                jobFinished(params,retry);
                if(!retry)new android.os.Handler(getMainLooper()).postDelayed(()->Store.IO.execute(store::schedule),700);
            }
        });
        return true;
    }
    @Override public boolean onStopJob(JobParameters params){stopped=true;return true;}
}
