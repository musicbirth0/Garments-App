package com.garments.app;
import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import org.json.JSONObject;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;

final class Updates {
    static final String MANIFEST="https://raw.githubusercontent.com/musicbirth0/Garments-App/main/update.json";
    static final String RELEASE_PREFIX="https://github.com/musicbirth0/Garments-App/releases/download/";
    static final long MAX_APK=200L*1024*1024;
    static final class Release {final long code; final String name,url,sha,notes;Release(long c,String n,String u,String s,String no){code=c;name=n;url=u;sha=s;notes=no;}}
    interface Progress{void report(int percent);}
    static long currentCode(Context c)throws Exception{return c.getPackageManager().getPackageInfo(c.getPackageName(),0).getLongVersionCode();}
    static String currentName(Context c){try{return c.getPackageManager().getPackageInfo(c.getPackageName(),0).versionName;}catch(Exception e){return "Unknown";}}
    private static HttpURLConnection open(String value,Set<String> hosts)throws Exception{
        URL u=new URL(value);for(int i=0;i<6;i++){
            if(!"https".equals(u.getProtocol())||!hosts.contains(u.getHost().toLowerCase(Locale.ROOT))||u.getUserInfo()!=null||(u.getPort()!=-1&&u.getPort()!=443))throw new IOException("Unexpected download host");
            HttpURLConnection c=(HttpURLConnection)u.openConnection();c.setInstanceFollowRedirects(false);c.setConnectTimeout(15000);c.setReadTimeout(30000);c.setUseCaches(false);c.setRequestProperty("Cache-Control","no-cache");
            int status=c.getResponseCode();if(status>=300&&status<400){String next=c.getHeaderField("Location");c.disconnect();if(next==null)throw new IOException("Missing redirect");u=new URL(u,next);continue;}
            if(status!=200){c.disconnect();throw new IOException("HTTP "+status);}return c;
        }throw new IOException("Too many redirects");
    }
    static Release check(Context context)throws Exception{
        HttpURLConnection c=open(MANIFEST+"?t="+System.currentTimeMillis(),Collections.singleton("raw.githubusercontent.com"));
        String json;try(InputStream in=c.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] buf=new byte[4096];int n;while((n=in.read(buf))!=-1){if(out.size()+n>65536)throw new IOException("Manifest too large");out.write(buf,0,n);}json=new String(out.toByteArray(),StandardCharsets.UTF_8);}finally{c.disconnect();}
        JSONObject o=new JSONObject(json);long code=o.getLong("versionCode");if(code<=currentCode(context))return null;
        String name=o.getString("versionName"),url=o.getString("apkUrl"),sha=o.getString("sha256").toLowerCase(Locale.ROOT),notes=o.optString("releaseNotes","");
        if(!url.startsWith(RELEASE_PREFIX)||!sha.matches("[a-f0-9]{64}")||name.length()>80||code>Integer.MAX_VALUE)throw new IOException("Invalid update metadata");
        return new Release(code,name,url,sha,notes.substring(0,Math.min(notes.length(),3000)));
    }
    static File download(Context context,Release r,Progress progress)throws Exception{
        File folder=new File(context.getCacheDir(),"updates");if(!folder.isDirectory()&&!folder.mkdirs())throw new IOException("Could not prepare download folder");
        File file=new File(folder,"garments-update.apk");if(file.exists()&&!file.delete())throw new IOException("Could not replace old download");
        Set<String> hosts=new HashSet<>(Arrays.asList("github.com","release-assets.githubusercontent.com","objects.githubusercontent.com"));
        HttpURLConnection c=open(r.url,hosts);boolean verified=false;
        try{
            long length=c.getContentLengthLong();if(length>MAX_APK)throw new IOException("APK too large");long total=0;int last=-1;MessageDigest digest=MessageDigest.getInstance("SHA-256");
            try(InputStream in=c.getInputStream();OutputStream out=new FileOutputStream(file)){byte[] buffer=new byte[32768];int n;while((n=in.read(buffer))!=-1){if(Thread.currentThread().isInterrupted())throw new InterruptedIOException("Cancelled");total+=n;if(total>MAX_APK)throw new IOException("APK too large");digest.update(buffer,0,n);out.write(buffer,0,n);if(length>0){int percent=(int)Math.min(100,total*100/length);if(percent!=last){last=percent;progress.report(percent);}}}}
            StringBuilder hex=new StringBuilder();for(byte b:digest.digest())hex.append(String.format(Locale.ROOT,"%02x",b&255));if(!hex.toString().equals(r.sha))throw new IOException("Checksum mismatch");
            PackageManager pm=context.getPackageManager();PackageInfo installed=pm.getPackageInfo(context.getPackageName(),PackageManager.GET_SIGNING_CERTIFICATES);PackageInfo candidate=pm.getPackageArchiveInfo(file.getAbsolutePath(),PackageManager.GET_SIGNING_CERTIFICATES);
            if(candidate==null||!context.getPackageName().equals(candidate.packageName)||candidate.getLongVersionCode()!=r.code||r.code<=installed.getLongVersionCode())throw new IOException("Package or version mismatch");
            if(installed.signingInfo==null||candidate.signingInfo==null||!signers(installed.signingInfo.getApkContentsSigners()).equals(signers(candidate.signingInfo.getApkContentsSigners())))throw new IOException("Signing certificate mismatch");
            verified=true;return file;
        }finally{c.disconnect();if(!verified)file.delete();}
    }
    private static Set<String> signers(Signature[] signatures)throws Exception{Set<String> s=new HashSet<>();for(Signature signature:signatures)s.add(Base64.getEncoder().encodeToString(MessageDigest.getInstance("SHA-256").digest(signature.toByteArray())));if(s.isEmpty())throw new IOException("No signing certificate");return s;}
}
