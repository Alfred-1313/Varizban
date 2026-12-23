package ir.varizban.app;

import android.content.*;
import android.os.Build;
import java.io.*;
import org.json.*;

final class XCore {
    private static File verified;
    private static volatile String verifiedTag="";
    static String abi()throws IOException{
        for(String a:Build.SUPPORTED_ABIS)if(a.equals("arm64-v8a")||a.equals("x86_64"))return a;
        throw new XEngine.Failure("این نسخه برای پردازندهٔ ۶۴ بیتی ARM یا x86 است.");
    }
    static JSONObject spec(Context app,String slot)throws Exception{
        return new JSONObject(XRelease.read(app.getAssets().open("xray.json"),8192)).getJSONObject(slot);
    }
    static String tag(Context app,String slot)throws Exception{return spec(app,slot).getString("tag");}
    static String version(Context app){
        try{return verifiedTag.isEmpty()?tag(app,"current"):verifiedTag;}
        catch(Exception e){return "—";}
    }
    static XProfile example()throws Exception{
        return XProfile.parse("vless://00000000-0000-4000-8000-000000000001@127.0.0.1:39919?security=none&type=tcp");
    }
    private static File test(Context app,String slot)throws Exception{
        File file=new File(app.getApplicationInfo().nativeLibraryDir,slot.equals("current")?"libxray.so":"libxray_previous.so");
        if(!file.canExecute()||!XRelease.hash(new FileInputStream(file),110*XRelease.M).equals(spec(app,slot).getString(abi())))
            throw new IOException();
        XEngine.check(file,example());
        if(XRoutes.enabled(app)){
            XRoutes.Profiles profiles=new XRoutes.Profiles(app);
            XRoutes.Item selected=profiles.find(profiles.active);
            if(selected!=null)XEngine.check(file,XProfile.parse(selected.raw));
        }
        return file;
    }
    static synchronized File file(Context app)throws Exception{
        if(verified!=null)return verified;
        String slot="current";
        File file;
        try{file=test(app,slot);}
        catch(Exception primary){
            slot="previous";
            try{file=test(app,slot);}
            catch(Exception broken){throw new XEngine.Failure("هیچ هستهٔ سالمی اجرا نشد. فایل نصب و معماری گوشی را بررسی کن.");}
        }
        verifiedTag=tag(app,slot);
        verified=file;
        return file;
    }
    static boolean rollback(Context app){
        try{return version(app).equals(tag(app,"previous"));}catch(Exception e){return false;}
    }
}
