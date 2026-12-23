package android.content;
import android.app.job.*;
public class Context {
    public boolean permission;
    public static final int MODE_PRIVATE=0;
    private final java.util.Map<String,SharedPreferences> prefs=new java.util.HashMap<>();
    public final JobScheduler scheduler=new JobScheduler();
    public Context getApplicationContext(){return this;}
    public SharedPreferences getSharedPreferences(String name,int mode){return prefs.computeIfAbsent(name,k->new SharedPreferences());}
    public int checkSelfPermission(String perm){return permission?0:-1;}
    public <T> T getSystemService(Class<T> type){return type.cast(scheduler);}
}
