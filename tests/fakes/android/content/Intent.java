package android.content;
public class Intent {
    private final java.util.Map<String,Object> fields=new java.util.HashMap<>();
    public Intent putExtra(String key,Object value){fields.put(key,value);return this;}
    public String getStringExtra(String key){return (String)fields.get(key);}
    public long getLongExtra(String key,long fallback){return (long)fields.getOrDefault(key,fallback);}
}
