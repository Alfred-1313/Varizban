package ir.varizban.app;

import android.content.*;
import android.content.pm.*;
import android.net.Uri;
import android.os.*;
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.zip.*;
import javax.net.ssl.HttpsURLConnection;
import org.json.*;

final class XUpdate {
    private static final String API="https://api.github.com/repos/";
    static final String AUTHORITY="ir.varizban.app.coreupdate";
    static File file(Context c){return new File(c.getCacheDir(),"xray-app-update.apk");}
    static Uri uri(){return Uri.parse("content://"+AUTHORITY+"/Varizban.apk");}
    private static HttpsURLConnection get(String location,int offset,XTransfer control)throws Exception{
        for(int i=0;i<5;i++){
            if(Thread.currentThread().isInterrupted())throw new InterruptedException();
            URL u=new URL(location);
            String host=u.getHost().toLowerCase(Locale.ROOT);
            if(!"https".equals(u.getProtocol())||u.getUserInfo()!=null||u.getPort()!=-1||
                !(host.equals("api.github.com")||host.equals("github.com")||host.equals("release-assets.githubusercontent.com")||
                    host.equals("objects.githubusercontent.com")))throw new IOException();
            HttpsURLConnection c=(HttpsURLConnection)u.openConnection(Proxy.NO_PROXY);
            c.setUseCaches(false);c.setInstanceFollowRedirects(false);
            c.setRequestProperty("User-Agent","Varizban-Android");
            c.setRequestProperty("Accept-Encoding","identity");
            if(offset>0)c.setRequestProperty("Range","bytes="+offset+"-");
            c.setConnectTimeout(10000);c.setReadTimeout(16000);
            try{
                if(control!=null)control.attach(c);
                int code=c.getResponseCode();
                if(code==200||(offset>0&&code==206))return c;
                if(code==403||code==429)throw new XEngine.Failure("دسترسی به GitHub محدود شد. کمی بعد امتحان کن.");
                if(!(code==301||code==302||code==303||code==307||code==308))throw new IOException();
                location=new URL(u,c.getHeaderField("Location")).toString();
            }catch(Exception e){c.disconnect();throw e;}
            c.disconnect();
        }
        throw new IOException();
    }
    static XRelease latest(Context c)throws Exception{return latest(c,null);}
    static XRelease latest(Context c,XTransfer control)throws Exception{
        String arch=XCore.abi().equals("x86_64")?"amd64":"arm64-v8a";
        XRelease release=read(XRelease.REPO,"Xray-android-"+arch+".zip",control);
        if(control!=null)control.check();
        XRoutes.prefs(c).edit().putString("latest",release.tag).apply();
        return release;
    }
    private static XRelease read(String repo,String asset,XTransfer control)throws Exception{
        HttpsURLConnection c=get(API+repo+"/releases/latest",0,control);
        try{return new XRelease(new JSONObject(XRelease.read(c.getInputStream(),2*XRelease.M)),repo,asset);}
        finally{c.disconnect();}
    }
    private static void download(XRelease release,File dest,String step,XTransfer control)throws Exception{
        control.copy(offset->get(release.url,offset,control),dest,release.length,step);
        control.progress.update("بررسی اندازه و SHA-256 …",-1);
        release.verify(dest);
        control.check();
    }
    @SuppressWarnings("deprecation")
    static void signed(Context app,File apk)throws Exception{
        PackageManager pm=app.getPackageManager();
        PackageInfo current=pm.getPackageInfo(app.getPackageName(),PackageManager.GET_SIGNATURES);
        PackageInfo next=pm.getPackageArchiveInfo(apk.getAbsolutePath(),PackageManager.GET_SIGNATURES);
        if(next==null||!current.packageName.equals(next.packageName)||
           next.versionCode<=current.versionCode||next.signatures==null||current.signatures==null||
           next.signatures.length!=1||!Arrays.equals(current.signatures,next.signatures))
            throw new XEngine.Failure("نسخه یا امضای بستهٔ واریزبان معتبر نیست. نصب انجام نشد.");
    }
    static boolean prepare(Context app,XTransfer control)throws Exception{
        control.progress.update("بررسی آخرین انتشار پایدار XTLS …",-1);
        XRelease core=latest(app,control);
        String abi=XCore.abi();
        XCore.file(app);
        int comparison=XRelease.compare(core.tag,XCore.version(app));
        if(comparison<0)throw new XEngine.Failure("نسخهٔ پیشنهادی قدیمی‌تر است. نصب انجام نشد.");
        File zip=File.createTempFile("xray-official",".zip",app.getCacheDir());
        File apk=File.createTempFile("varizban-update",".part",app.getCacheDir());
        try{
            download(core,zip,"دریافت هستهٔ رسمی "+abi,control);
            String digest;
            try(ZipFile z=new ZipFile(zip)){digest=XRelease.binaryHash(z,"xray");}
            String previous=XRelease.hash(new FileInputStream(XCore.file(app)),110*XRelease.M);
            if(comparison==0){
                if(!previous.equals(digest))throw new XEngine.Failure("فایل نصب‌شده با نسخهٔ رسمی یکسان نیست.");
                control.finish();
                return false;
            }
            control.check();
            control.progress.update("بررسی بستهٔ یکپارچهٔ واریزبان …",-1);
            XRelease payload;
            try{payload=read(XRelease.APP,"Varizban.apk",control);}
            catch(Exception e){control.check();throw new XEngine.Failure("هستهٔ رسمی بررسی شد. بستهٔ امضاشدهٔ سازگار واریزبان هنوز در دسترس نیست.");}
            download(payload,apk,"دریافت به‌روزرسانی واریزبان",control);
            control.progress.update("بررسی امضای برنامه و هستهٔ بازگشت …",-1);
            signed(app,apk);
            try(ZipFile z=new ZipFile(apk)){XRelease.match(z,abi,core.tag,digest,previous);}
            control.finish();
            if(!apk.renameTo(file(app)))throw new IOException();
            XRoutes.prefs(app).edit().putString("pendingSha",payload.sha).apply();
            return true;
        }finally{zip.delete();apk.delete();}
    }
    static void verifyInstall(Context c)throws Exception{
        File f=file(c);
        if(!XRelease.hash(new FileInputStream(f),200*XRelease.M).equals(XRoutes.prefs(c).getString("pendingSha","")))throw new IOException();
        signed(c,f);
    }
}
