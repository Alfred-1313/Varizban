package android.content;
import java.util.*;
public class SharedPreferences {
    private final Map<String,Object> data=new HashMap<>();
    public String getString(String k,String fallback){return (String)data.getOrDefault(k,fallback);}
    public boolean getBoolean(String k,boolean fallback){return (boolean)data.getOrDefault(k,fallback);}
    public Editor edit(){return new Editor();}
    public final class Editor {
        public Editor clear(){data.clear();return this;}
        public Editor putString(String k,String val){data.put(k,val);return this;}
        public Editor putBoolean(String k,boolean val){data.put(k,val);return this;}
        public Editor remove(String k){data.remove(k);return this;}
        public boolean commit(){return true;}
        public void apply(){}
    }
}
