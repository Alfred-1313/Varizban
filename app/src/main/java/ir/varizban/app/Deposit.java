package ir.varizban.app;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Only a positive value and a template identifier leave the parser. */
final class Deposit {
    static final int ALL = 0, STANDARD = 1, BLU = 2;
    static final long LIMIT = 999_999_999_999_999L;
    static final String[] SAMPLES = {
        "بلو\nواریز پول\nنمونه آزمایشی، ۱۲۳٬۴۵۰ریال به حساب شما نشست.\nموجودی: ۹۸۰٬۰۰۰ ریال",
        "*بانک تجارت*\nحساب: 0000\nواریز: 250,000 ریال\nمانده: 980,000 ریال",
        "برداشت: 250,000 ریال\nمانده: 980,000 ریال",
        "رمز یکبار مصرف آزمایشی\nواریز: ۲۵۰٬۰۰۰ ریال",
        "بانک نمونه\nمبلغ ۳۵۰٬۰۰۰ ریال به حساب شما واریز شد.\nمانده: ۵۰۰٬۰۰۰ ریال",
        "بانک نمونه\nواریز وجه\nمبلغ: ۴۵٬۰۰۰ تومان\nمانده: ۱٬۰۰۰٬۰۰۰ ریال"
    };
    private static final Pattern REJECT = Pattern.compile(
        "رمز|برداشت|ناموفق|لغو|عودت|مرجوع|برگشت|برگشتی|ابطال|بدهکار|کسر شد|خرید|عدم |تایید|تأیید|کد ورود|ورود به|فعالسازی|فعال سازی|پرداخت از|کاهش موجودی|پایا در انتظار|انجام نشد|نشد|مسدود|درخواست|برداشتی|کد امنیت|کد فعال|واریز نشد|otp|pass(word|code)|verification|https?://|www\\.", Pattern.CASE_INSENSITIVE);
    private static final String MONEY = "([0-9]{1,3}(?:,[0-9]{3}){1,4}|[0-9]{1,15}) *";
    private static final Pattern STANDARD_LINE = Pattern.compile(
        "^ *(?:مبلغ[ :：]+)?(?:واریز(?:ی)?(?: +(?:وجه|نقدی|کارت به کارت))?|بستانکار(?:ی)?|افزایش +موجودی)"
        +"[ :：+]{0,12}(?:\\n *)?(?:(?:به +)?مبلغ[ :：+]+)?"+MONEY+"(ریال|تومان) *[+.!]? *$", Pattern.MULTILINE);
    private static final Pattern CREDIT_LINE = Pattern.compile(
        "^ *(?:مبلغ[ :：]+)?"+MONEY+"(ریال|تومان) +(?:به +(?:حساب|کارت|سپرده)(?: +شما)? +)?واریز +(?:شد|گردید) *[.!]? *$",Pattern.MULTILINE);
    private static final Pattern BLU_LINE = Pattern.compile(
        "\\A\\s*بلو *\\n+ *واریز +پول *\\n+ *[^,\\n]{1,120}, *"+MONEY+"(ریال|تومان) +به +حساب +شما +نشست *[.!]? *(?:\\n|\\z)");
    private static final Pattern LABEL=Pattern.compile("واریز|بستانکار|افزایش +موجودی");

    final int type;
    final long rials;
    private Deposit(int type, long rials) { this.type = type; this.rials = rials; }

    // Keep the bank's deposit label through parsing, the queue, the preview and the webhook.
    static String alfiText(int type,long rials) {
        if(type!=STANDARD && type!=BLU)throw new IllegalArgumentException("template");
        return (type==BLU?"ALFI|واریز پول: ":"ALFI|واریز: ")+rials+" ریال";
    }

    static String latin(String raw) {
        StringBuilder out = new StringBuilder(raw.length());
        for(int i=0;i<raw.length();i++){
            char ch = raw.charAt(i);
            if(ch>='۰'&&ch<='۹') ch = (char)(ch-'۰'+'0');
            if(ch>='٠'&&ch<='٩') ch = (char)(ch-'٠'+'0');
            if(ch=='٬'||ch=='،') ch=',';
            out.append(ch);
        }
        return out.toString();
    }

    static Deposit parse(String raw) {
        if(raw==null||raw.length()>4096) return null;
        String s = latin(raw).replace('ي','ی').replace('ك','ک').replace("﷼","ریال").replace("تومن","تومان")
            .replace("\r\n","\n").replace('\r','\n').replaceAll("[\\p{Cf}&&[^\\u200c]]","")
            .replaceAll("[\\t\\p{Zs}\\u200c]+"," ").trim();
        if(REJECT.matcher(s).find()) return null;
        Matcher tags=LABEL.matcher(s);
        if(!tags.find()||tags.find()) return null;
        Matcher m = BLU_LINE.matcher(s);
        int type = BLU;
        if(!m.find()){
            m = STANDARD_LINE.matcher(s);
            if(!m.find()){
                m=CREDIT_LINE.matcher(s);
                if(!m.find())return null;
            }
            type=STANDARD;
        }
        String v=m.group(1).replace(",","");
        if(v.charAt(0)=='0') return null;
        long n=Long.parseLong(v);
        if(m.group(2).equals("تومان")) n*=10;
        return n>0 && n<=LIMIT ? new Deposit(type,n) : null;
    }

    static String sender(String raw) {
        if(raw==null || raw.length()>40) return "";
        String s=latin(raw.trim()).replace(" ","");
        if(s.matches("[A-Za-z][A-Za-z0-9_.-]{1,23}")) return s.toLowerCase(Locale.ROOT);
        s=s.replace("-","");
        if(s.matches("00989[0-9]{9}")) s="+"+s.substring(2);
        if(s.matches("09[0-9]{9}")) s="+98"+s.substring(1);
        return s.matches("[+]?[0-9]{3,20}") ? s : "";
    }

    // Reject wildcard or partial matches. A SIM-specific rule fails closed on unknown slot.
    static boolean accepts(String allowed, String origin, int mode, int sim, int slot,
                           int start, int end, int minute, long min, long max, Deposit d) {
        if(!conditions(mode,sim,slot,start,end,minute,min,max,d))return false;
        String id=sender(origin);
        if(id.isEmpty()) return false;
        for(String a:allowed.split("[,،\\n]")) if(id.equals(sender(a))) return true;
        return false;
    }
    static boolean conditions(int mode,int sim,int slot,int start,int end,int minute,long min,long max,Deposit d){
        if(d==null||(sim!=0&&sim!=slot)||(mode!=ALL&&mode!=d.type))return false;
        if(d.rials<min||(max>0&&d.rials>max))return false;
        return start==end||(start<end ? minute>=start&&minute<end : minute>=start||minute<end);
    }
}
