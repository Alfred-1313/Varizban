package android.app.job;
import android.content.ComponentName;
public class JobInfo {
    public static final int NETWORK_TYPE_ANY=1;
    public static class Builder {
        public Builder(int id,ComponentName service){}
        public Builder setRequiredNetworkType(int type){return this;}
        public Builder setMinimumLatency(long latency){return this;}
        public JobInfo build(){return new JobInfo();}
    }
}
