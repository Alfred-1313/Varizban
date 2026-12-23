package android.app.job;
public class JobParameters {
    public boolean failed,complete;
    private JobWorkItem pending;
    public JobParameters(JobWorkItem item){pending=item;}
    public JobWorkItem dequeueWork(){JobWorkItem item=pending;pending=null;return item;}
    public void completeWork(JobWorkItem item){complete=true;}
}
