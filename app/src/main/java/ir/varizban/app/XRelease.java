package ir.varizban.app;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import java.util.zip.*;
import org.json.*;

final class XRelease {
    static final int M=1024*1024;
    static final String REPO="XTLS/Xray-core", APP="Alfred-1313/Varizban";
    static final String TAG="v[0-9]{1,4}\\.[0-9]{1,3}\\.[0-9]{1,3}";
    final String tag,url,sha;
    final int length;
    XRelease(JSONObject release,String repo,String name)throws Exception{
        tag=release.getString("tag_name");
        if(release.getBoolean("draft")||release.getBoolean("prerelease")||
           !tag.matches(repo.equals(REPO)?TAG:"[a-zA-Z0-9._-]{1,64}"))throw new IOException();
        JSONArray assets=release.getJSONArray("assets");
        for(int i=0;i<assets.length();i++){
            JSONObject asset=assets.getJSONObject(i);
            if(!asset.getString("name").equals(name))continue;
            url=asset.getString("browser_download_url");
            if(!url.equals("https://github.com/"+repo+"/releases/download/"+tag+"/"+name))throw new IOException();
            String digest=asset.getString("digest");
            if(!digest.matches("sha256:[a-f0-9]{64}"))throw new IOException();
            sha=digest.substring(7);
            length=asset.getInt("size");
            if(length<=0||length>(repo.equals(REPO)?65:200)*M)throw new IOException();
            return;
        }
        throw new IOException();
    }
    static int compare(String a,String b)throws IOException{
        if(!a.matches(TAG)||!b.matches(TAG))throw new IOException();
        String[] x=a.substring(1).split("\\."),y=b.substring(1).split("\\.");
        for(int i=0;i<3;i++){
            int d=Integer.compare(Integer.parseInt(x[i]),Integer.parseInt(y[i]));
            if(d!=0)return d;
        }
        return 0;
    }
    static String read(InputStream in,int limit)throws IOException{
        try(InputStream src=in;ByteArrayOutputStream all=new ByteArrayOutputStream()){
            byte[] b=new byte[8192];
            for(int n;(n=src.read(b))!=-1;){
                if(all.size()+n>limit)throw new IOException();
                all.write(b,0,n);
            }
            return new String(all.toByteArray(),StandardCharsets.UTF_8);
        }
    }
    static String hash(InputStream in,int limit)throws Exception{
        try(InputStream src=in){
            MessageDigest md=MessageDigest.getInstance("SHA-256");
            byte[] data=new byte[65536];int total=0;
            for(int n;(n=src.read(data))!=-1;){
                if((total+=n)>limit)throw new IOException();
                md.update(data,0,n);
            }
            StringBuilder s=new StringBuilder();
            for(byte v:md.digest())s.append(Integer.toHexString(256+(v&255)).substring(1));
            return s.toString();
        }
    }
    void verify(File file)throws Exception{
        if(file.length()!=length||!hash(new FileInputStream(file),length).equals(sha))
            throw new XEngine.Failure("اندازه یا اثر انگشت فایل با انتشار رسمی مطابقت ندارد.");
    }
    static String binaryHash(ZipFile zip,String entry)throws Exception{
        ZipEntry e=zip.getEntry(entry);
        if(e==null||e.getSize()<=0||e.getSize()>110L*M)throw new IOException();
        return hash(zip.getInputStream(e),110*M);
    }
    static void match(ZipFile apk,String abi,String version,String digest,String old)throws Exception{
        JSONObject meta=new JSONObject(read(apk.getInputStream(apk.getEntry("assets/xray.json")),8192));
        String lib="lib/"+abi+"/";
        if(!meta.getJSONObject("current").getString("tag").equals(version)||
            !meta.getJSONObject("current").getString(abi).equals(digest)||
            !binaryHash(apk,lib+"libxray.so").equals(digest)||
            !binaryHash(apk,lib+"libxray_previous.so").equals(old)||
            !meta.getJSONObject("previous").getString(abi).equals(old))
            throw new XEngine.Failure("هستهٔ بسته با نسخهٔ رسمی یا نسخهٔ بازگشت مطابقت ندارد.");
    }
}
