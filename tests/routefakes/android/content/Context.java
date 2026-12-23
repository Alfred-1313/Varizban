package android.content;
import android.net.ConnectivityManager;
public class Context {
    public static final int MODE_PRIVATE=0;
    private final SharedPreferences prefs=new SharedPreferences();
    public final ConnectivityManager cm=new ConnectivityManager();
    public boolean vpn;
    public SharedPreferences getSharedPreferences(String key,int mode){return prefs;}
    public <T>T getSystemService(Class<T> type){return type.cast(cm);}
}
