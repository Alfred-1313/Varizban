package android.app.job;
public class JobService extends android.content.Context {
    public void jobFinished(JobParameters p,boolean retry){p.failed=true;}
}
