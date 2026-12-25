package dev.retro.clock;

import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.net.Uri;
import android.provider.Settings;
import android.widget.*;
import java.io.*;
import java.net.*;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;
import javax.net.ssl.HttpsURLConnection;
import org.json.*;

final class Updater {
    private static final String REPO="cnwuzhh/RetroClockOnAndroid";
    private static final String RELEASES="https://github.com/"+REPO+"/releases";
    private static final String API="https://api.github.com/repos/"+REPO+"/releases/latest";
    private static final ExecutorService IO=Executors.newSingleThreadExecutor();
    private final Activity host;
    private final Button button;
    private final SharedPreferences prefs;
    private final PackageInfo installed;
    private boolean active,waitingForPermission,busy;
    private Runnable pending;

    Updater(Activity host,Button button){
        this.host=host;
        this.button=button;
        prefs=host.getSharedPreferences("updates",0);
        try { installed=host.getPackageManager().getPackageInfo(host.getPackageName(),PackageManager.GET_SIGNATURES); }
        catch(PackageManager.NameNotFoundException impossible){throw new IllegalStateException(impossible);}
        status(null);
    }
    boolean enabled(){return prefs.getBoolean("automatic",true);}
    void enable(boolean value){prefs.edit().putBoolean("automatic",value).apply();if(value) check(false);}
    void pause(){active=false;}
    void resume(){
        active=true;
        if(waitingForPermission){waitingForPermission=false;install();return;}
        if(pending!=null){Runnable r=pending;pending=null;r.run();return;}
        if(enabled())check(false);
    }
    private void status(String message){
        busy=message!=null;
        button.setEnabled(!busy);
        button.setText(busy?message:"检查更新    ·    v"+installed.versionName);
    }
    private void deliver(Runnable action){
        host.runOnUiThread(()->{
            if(host.isFinishing()||host.isDestroyed())return;
            if(active) action.run(); else pending=action;
        });
    }
    private void notifyUser(String text){Toast.makeText(host,text,Toast.LENGTH_LONG).show();}
    private void failure(String message){
        new AlertDialog.Builder(host).setTitle("更新未完成").setMessage(message)
            .setNegativeButton("关闭",null).setPositiveButton("打开发布页",(d,w)->{
                try {host.startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(RELEASES+"/latest")));}
                catch(ActivityNotFoundException e){notifyUser("未找到浏览器");}
            }).show();
    }
    void check(boolean manual){
        long age=System.currentTimeMillis()-prefs.getLong("checked",0);
        if(busy||(!manual&&age>=0&&age<86400000L)) return;
        status("正在检查 GitHub 更新…");
        IO.execute(()->{
            try {
                Release release=latest();
                deliver(()->{
                    status(null);
                    if(!manual&&!enabled())return;
                    prefs.edit().putLong("checked",System.currentTimeMillis()).apply();
                    if(release==null){if(manual)notifyUser("当前已是最新正式版");return;}
                    new AlertDialog.Builder(host).setTitle("发现新版本 v"+release.version)
                        .setMessage(release.notes+"\n\n下载大小："+((release.size+1023)/1024)+" KB")
                        .setNegativeButton("稍后",null).setPositiveButton("下载更新",(d,w)->download(release)).show();
                });
            }catch(Exception e){
                deliver(()->{status(null);if(manual)failure("无法读取最新正式版，请检查网络或稍后重试。");});
            }
        });
    }
    private static class Release {String version,url,notes,digest;long size;}
    private Release latest() throws Exception {
        ByteArrayOutputStream data=new ByteArrayOutputStream();
        fetch(API,data,1024*1024);
        JSONObject info=new JSONObject(data.toString("UTF-8"));
        String tag=info.getString("tag_name");
        if(!tag.startsWith("v")||info.getBoolean("draft")||info.getBoolean("prerelease"))throw new IOException();
        Release r=new Release();r.version=tag.substring(1);
        if(!ReleaseVersion.newer(r.version,installed.versionName)) return null;
        r.notes=info.optString("body","").trim();
        if(r.notes.length()>900) r.notes=r.notes.substring(0,900)+"…";
        String filename="RetroClock-"+r.version+".apk";
        JSONArray assets=info.getJSONArray("assets");
        for(int i=0;i<assets.length();i++){
            JSONObject asset=assets.getJSONObject(i);
            if(!filename.equals(asset.getString("name")))continue;
            r.url=RELEASES+"/download/"+tag+"/"+filename;
            r.size=asset.getLong("size");r.digest=asset.getString("digest");
            if(r.size<=0||r.size>64*1024*1024||!r.digest.matches("sha256:[0-9a-f]{64}")
                    ||!r.url.equals(asset.getString("browser_download_url")))throw new IOException();
            return r;
        }
        throw new IOException("Missing APK");
    }
    private static long fetch(String url,OutputStream output,long limit) throws IOException {
        HttpsURLConnection c=(HttpsURLConnection)new URL(url).openConnection();
        c.setConnectTimeout(12000);c.setReadTimeout(20000);c.setUseCaches(false);
        c.setRequestProperty("User-Agent","RetroClock-Android");
        try {
            if(c.getResponseCode()!=200)throw new IOException("HTTP "+c.getResponseCode());
            long size=0;
            try(InputStream input=c.getInputStream()){
                byte[] buffer=new byte[16384];int n;
                while((n=input.read(buffer))!=-1){
                    size+=n;if(size>limit)throw new IOException("Size limit");
                    output.write(buffer,0,n);
                }
            }
            return size;
        }finally{c.disconnect();}
    }
    private void download(Release r){
        status("正在下载并验证安装包…");
        IO.execute(()->{
            try {
                File temp=new File(host.getCacheDir(),"pending.apk");
                MessageDigest hash=MessageDigest.getInstance("SHA-256");
                try(OutputStream out=new java.security.DigestOutputStream(new FileOutputStream(temp),hash)){
                    if(fetch(r.url,out,r.size)!=r.size)throw new IOException();
                }
                StringBuilder digest=new StringBuilder("sha256:");
                for(byte b:hash.digest())digest.append(String.format(java.util.Locale.ROOT,"%02x",b&255));
                if(!r.digest.equals(digest.toString()))throw new IOException();
                PackageInfo apk=host.getPackageManager().getPackageArchiveInfo(temp.getPath(),PackageManager.GET_SIGNATURES);
                if(apk==null||!installed.packageName.equals(apk.packageName)||!r.version.equals(apk.versionName)
                        ||apk.versionCode<=installed.versionCode||installed.signatures==null||installed.signatures.length==0
                        ||!Arrays.equals(installed.signatures,apk.signatures))throw new IOException();
                if(!temp.renameTo(UpdateProvider.apk(host)))throw new IOException();
                deliver(()->{status(null);requestInstall();});
            }catch(Exception e){deliver(()->{status(null);failure("下载失败或安装包与本机版本不匹配，已停止安装。");});}
        });
    }
    private void requestInstall(){
        if(host.getPackageManager().canRequestPackageInstalls()){install();return;}
        new AlertDialog.Builder(host).setTitle("允许安装本次更新")
            .setMessage("请在系统设置中允许刻度悬浮钟安装应用，返回后由系统确认安装。更新后可撤销此权限。")
            .setNegativeButton("取消",null).setPositiveButton("去设置",(d,w)->{
                try {
                    waitingForPermission=true;
                    host.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,Uri.parse("package:"+installed.packageName)));
                }catch(RuntimeException e){waitingForPermission=false;failure("无法打开系统安装权限设置。");}
            }).show();
    }
    private void install(){
        if(!host.getPackageManager().canRequestPackageInstalls()){notifyUser("未授权，已取消安装");return;}
        try {
            host.startActivity(new Intent(Intent.ACTION_VIEW).setDataAndType(UpdateProvider.URI,UpdateProvider.MIME)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
        }catch(RuntimeException e){failure("无法启动系统安装器。");}
    }
}
