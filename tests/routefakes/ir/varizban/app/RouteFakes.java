package ir.varizban.app;
import android.content.Context;
import java.util.*;
import java.io.File;
class Vault {
    static String seal(String demo){return demo;}
    static String open(String demo){return demo;}
}
class ProxySettings {static boolean vpn(Context c){return c.vpn;}}
class XCore {
    static File testBinary;
    static File file(Context c){return testBinary;}
    static String version(Context c){return "test";}
}
class AlertJob {static boolean enabled(android.content.Context c){return false;}}
class Store {
    Store(Context c){}
    List<Rule> rules(){return Collections.emptyList();}
}
class Rule {boolean enabled; String domain;}
