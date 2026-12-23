package ir.varizban.app;

import org.json.*;
import java.util.*;

final class Rule {
    String id=UUID.randomUUID().toString(), name="", senders="", encrypted="", domain="";
    String include="", exclude="";
    // anySender is the legacy on-device review rule. Direct delivery is a separate, explicit choice.
    boolean allWords=false,anySender=false,direct=false;
    int mode,sim,start,end,format;
    long min,max;
    boolean enabled=true;

    boolean valid() {
        if(name.trim().isEmpty()||name.length()>40||name.matches("(?s).*[\\p{Cc}\\u202A-\\u202E\\u2066-\\u2069].*")
            ||!validWords(include)||!validWords(exclude)||senders.length()>512||(!anySender&&!direct&&senders.isEmpty())||mode<0||mode>2||sim<0||sim>2||
            start<0||end<0||start>=1440||end>=1440||min<0||min>Deposit.LIMIT||
            max<0||max>Deposit.LIMIT||(max!=0 && max<min)||format<0||format>1)return false;
        if(anySender)return !direct&&senders.isEmpty()&&encrypted.isEmpty()&&domain.isEmpty();
        if(direct&&senders.isEmpty())return true;
        for(String s:senders.split("[,،\\n]",-1)) if(Deposit.sender(s).isEmpty())return false;
        return true;
    }

    boolean matches(String from,int slot, int minute,Deposit d){
        if(anySender&&(!encrypted.isEmpty()||!domain.isEmpty()))return false;
        if(!enabled||d==null)return false;
        if(direct)return !anySender;
        if(anySender)return Deposit.conditions(mode,sim,slot,start,end,minute,min,max,d);
        return Deposit.accepts(senders,from,mode,sim,slot,start,end,minute,min,max,d);
    }
    static boolean validWords(String text) {
        return text.isEmpty() || (text.length()<=180 && text.matches("[\\p{L}\\p{M} ،,\\u200c]+") &&
            Arrays.stream(text.split("[،,]",-1)).allMatch(s->s.trim().length()>=2));
    }
    private static String normalizeWords(String value) {
        return value.replace('ي','ی').replace('ك','ک').replace('\u200c',' ').replaceAll("[\\p{Cf}]","")
            .replaceAll("\\s+"," ").toLowerCase(Locale.ROOT).trim();
    }
    boolean keywords(String localText) {
        if(direct||(include.isEmpty()&&exclude.isEmpty()))return true;
        String s=normalizeWords(localText);
        if(!exclude.isEmpty())for(String word:exclude.split("[،,]"))if(s.contains(normalizeWords(word)))return false;
        if(include.isEmpty())return true;
        for(String word:include.split("[،,]"))if(s.contains(normalizeWords(word))!=allWords)return !allWords;
        return allWords;
    }
    JSONObject json(boolean portable) throws JSONException {
        JSONObject o=new JSONObject().put("name",name).put("senders",senders).put("mode",mode)
            .put("sim",sim).put("from",start).put("to",end).put("min",min).put("max",max).put("format",format)
            .put("include",include).put("exclude",exclude).put("allWords",allWords).put("anySender",anySender).put("direct",direct);
        if(!portable)o.put("id",id).put("on",enabled).put("domain",domain).put("url",encrypted);
        return o;
    }
    static Rule read(JSONObject o,boolean portable) throws JSONException {
        Rule r=new Rule();
        r.name=o.getString("name"); r.senders=o.getString("senders");
        r.anySender=o.optBoolean("anySender",false);
        r.direct=o.optBoolean("direct",false);
        r.include=o.optString("include","");r.exclude=o.optString("exclude","");r.allWords=o.optBoolean("allWords",false);
        r.mode=o.getInt("mode"); r.sim=o.getInt("sim"); r.start=o.getInt("from");
        r.end=o.getInt("to"); r.min=o.getLong("min"); r.max=o.getLong("max");
        r.format=o.getInt("format"); r.enabled=false;
        if(!portable){
            r.id=o.getString("id"); r.enabled=o.getBoolean("on"); r.domain=o.getString("domain"); r.encrypted=o.getString("url");
        }
        if(!r.valid())throw new JSONException("rule");
        return r;
    }
    static List<Rule> decode(String raw,boolean portable) throws JSONException {
        JSONObject doc=new JSONObject(raw);
        if(doc.getInt("varizban")!=1)throw new JSONException("version");
        JSONArray a=doc.getJSONArray("rules");
        if(a.length()>30) throw new JSONException("size");
        ArrayList<Rule> rules=new ArrayList<>();
        for(int i=0;i<a.length();i++) rules.add(read(a.getJSONObject(i),portable));
        return rules;
    }
    static String encode(List<Rule> rules,boolean portable) throws JSONException {
        JSONArray a=new JSONArray();
        for(Rule r:rules)a.put(r.json(portable));
        return new JSONObject().put("varizban",1).put("rules",a).toString();
    }
}
