package com.example.bmi;

import android.content.*;
import android.content.pm.*;
import android.app.job.*;
import android.os.Build;
import org.json.*;
import java.io.*;
import java.net.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.*;
import javax.net.ssl.HttpsURLConnection;

/** Public release metadata only. APKs must match the installed package and signing certificate. */
final class AppUpdates {
    static final String REPO="jran3614-cpu/Daywell";
    static final String MANIFEST="https://github.com/"+REPO+"/releases/latest/download/update.json";
    static final ExecutorService IO=Executors.newSingleThreadExecutor();
    static final long MAX_APK=50*1024*1024,DAY=24*60*60*1000L;
    static SharedPreferences prefs(Context c){return c.getSharedPreferences("app_updates",0);}
    static final class Release {
        final int code,minSdk;final long size;final String version,url,sha,notes,packageName;
        Release(JSONObject j)throws Exception {
            code=integer(j,"versionCode");minSdk=integer(j,"minSdk");size=integer(j,"size");
            version=j.getString("versionName");packageName=j.getString("packageName");url=j.getString("apkUrl");sha=j.getString("sha256");notes=j.optString("notes","");
            if(code<=0 || minSdk<21 || size<=0 || size>MAX_APK || version.length()>40 || notes.length()>2000 || !sha.matches("[a-fA-F0-9]{64}"))throw new IOException();
            URI u=new URI(url);String prefix="/"+REPO+"/releases/download/";
            if(!trusted(url) || !"github.com".equals(u.getHost()) || u.getRawQuery()!=null || !u.getRawPath().startsWith(prefix)
                    || !u.getRawPath().substring(prefix.length()).matches("[A-Za-z0-9._-]+/[A-Za-z0-9._-]+\\.apk"))throw new IOException();
        }
    }
    static int integer(JSONObject j,String key)throws Exception {Object n=j.get(key);if(!(n instanceof Number) || ((Number)n).doubleValue()!=((Number)n).intValue())throw new IOException();return ((Number)n).intValue();}
    static boolean trusted(String address)throws Exception {
        URI u=new URI(address);String h=u.getHost();return "https".equals(u.getScheme()) && u.getUserInfo()==null && u.getPort()==-1 && u.getFragment()==null
                && ("github.com".equals(h) || "release-assets.githubusercontent.com".equals(h) || "objects.githubusercontent.com".equals(h));
    }
    static HttpsURLConnection open(String url)throws Exception {
        for(int n=0;n<6;n++) {
            if(!trusted(url))throw new IOException();
            HttpsURLConnection c=(HttpsURLConnection)new URL(url).openConnection();
            c.setInstanceFollowRedirects(false);c.setConnectTimeout(10000);c.setReadTimeout(20000);c.setUseCaches(false);c.setRequestProperty("Accept-Encoding","identity");
            try {
                int status=c.getResponseCode();
                if(status==200)return c;
                if(status==301 || status==302 || status==303 || status==307 || status==308){String next=c.getHeaderField("Location");if(next==null)throw new IOException();url=new URL(new URL(url),next).toString();}
                else throw new IOException();
            } catch(Exception e){c.disconnect();throw e;}
            c.disconnect();
        }throw new IOException();
    }
    static long installedCode(Context c)throws Exception {PackageInfo p=c.getPackageManager().getPackageInfo(c.getPackageName(),0);return Build.VERSION.SDK_INT>=28?p.getLongVersionCode():p.versionCode;}
    static boolean newer(Context c,Release r)throws Exception {return r.packageName.equals(c.getPackageName()) && r.code>installedCode(c) && r.minSdk<=Build.VERSION.SDK_INT;}
    static synchronized Release check(Context c,boolean force)throws Exception {
        long now=System.currentTimeMillis(),last=prefs(c).getLong("attempt",0);
        if(!force && now>=last && now-last<DAY)return available(c);
        prefs(c).edit().putLong("attempt",now).apply();
        HttpsURLConnection connection=open(MANIFEST);String raw;
        try(InputStream in=connection.getInputStream()){raw=new String(BailianClient.read(in,16384),"UTF-8");}finally{connection.disconnect();}
        Release release=new Release(new JSONObject(raw));
        if(!release.packageName.equals(c.getPackageName()))throw new IOException();
        prefs(c).edit().putString("release",raw).putLong("success",now).apply();return newer(c,release)?release:null;
    }
    static Release available(Context c){try{Release r=new Release(new JSONObject(prefs(c).getString("release","")));return newer(c,r)?r:null;}catch(Exception e){return null;}}
    static File apk(Context c){return new File(c.getFilesDir(),"updates/update.apk");}
    static String digest(File file)throws Exception {
        MessageDigest d=MessageDigest.getInstance("SHA-256");try(InputStream in=new FileInputStream(file)){byte[] b=new byte[8192];int n;while((n=in.read(b))!=-1)d.update(b,0,n);}
        StringBuilder out=new StringBuilder();for(byte b:d.digest())out.append(String.format(Locale.US,"%02x",b&255));return out.toString();
    }
    @SuppressWarnings("deprecation")
    static void verify(Context c,File file,Release r)throws Exception {
        if(!newer(c,r) || file.length()!=r.size || !digest(file).equalsIgnoreCase(r.sha))throw new IOException();
        int flags=Build.VERSION.SDK_INT>=28?PackageManager.GET_SIGNING_CERTIFICATES:PackageManager.GET_SIGNATURES;
        PackageManager pm=c.getPackageManager();PackageInfo candidate=pm.getPackageArchiveInfo(file.getPath(),flags),current=pm.getPackageInfo(c.getPackageName(),flags);
        if(candidate==null || !candidate.packageName.equals(c.getPackageName()) || (Build.VERSION.SDK_INT>=28?candidate.getLongVersionCode():candidate.versionCode)!=r.code
                || !r.version.equals(candidate.versionName) || (Build.VERSION.SDK_INT>=24 && (candidate.applicationInfo.minSdkVersion!=r.minSdk || candidate.applicationInfo.minSdkVersion>Build.VERSION.SDK_INT)))throw new IOException();
        Signature[] a=Build.VERSION.SDK_INT>=28?candidate.signingInfo.getApkContentsSigners():candidate.signatures;
        Signature[] b=Build.VERSION.SDK_INT>=28?current.signingInfo.getApkContentsSigners():current.signatures;
        if(a==null || b==null || a.length==0 || a.length!=b.length || !new HashSet<>(Arrays.asList(a)).equals(new HashSet<>(Arrays.asList(b))))throw new IOException();
    }
    static synchronized File download(Context c,Release r)throws Exception {
        File target=apk(c);File dir=target.getParentFile();if(!dir.isDirectory() && !dir.mkdirs())throw new IOException();File temp=new File(dir,"update.part");
        HttpsURLConnection connection=null;
        try {
            connection=open(r.url);long total=0;
            try(InputStream in=connection.getInputStream();FileOutputStream out=new FileOutputStream(temp)) {
                byte[] b=new byte[16384];int n;while((n=in.read(b))!=-1){total+=n;if(total>r.size)throw new IOException();out.write(b,0,n);}out.getFD().sync();
            }
            verify(c,temp,r);if(target.exists() && !target.delete())throw new IOException();if(!temp.renameTo(target))throw new IOException();return target;
        }finally{if(connection!=null)connection.disconnect();if(temp.exists())temp.delete();}
    }
    static void schedule(Context c){
        if(!prefs(c).getBoolean("auto",true))return;
        JobScheduler scheduler=(JobScheduler)c.getSystemService(Context.JOB_SCHEDULER_SERVICE);
        if(scheduler!=null)scheduler.schedule(new JobInfo.Builder(2601,new ComponentName(c,UpdateJobService.class)).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setPersisted(true).setPeriodic(DAY).build());
    }
    static void automatic(Context context){Context c=context.getApplicationContext();if(!prefs(c).getBoolean("auto",true))return;schedule(c);IO.execute(()->{try{check(c,false);}catch(Exception ignored){}});}
    private AppUpdates(){}
}
