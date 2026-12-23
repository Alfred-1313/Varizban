package android.app.job;
public class JobScheduler {
    public static final int RESULT_FAILURE=0;
    public final java.util.Queue<JobWorkItem> alerts=new java.util.ArrayDeque<>();
    public int enqueue(JobInfo job,JobWorkItem item){alerts.add(item);return 1;}
    public JobInfo next;
    public int schedule(JobInfo job){next=job;return 1;}
    public void cancel(int id){if(id==409)alerts.clear();else next=null;}
    public JobInfo getPendingJob(int id){return next;}
}
