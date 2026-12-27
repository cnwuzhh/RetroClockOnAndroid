package dev.retro.clock;

import android.app.*;
import android.content.*;
import android.os.*;
import android.provider.Settings;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;

/** Local-only, bounded log. No app usage, third-party names, identifiers or stack traces. */
final class RunDiagnostics {
    static final int LIMIT=12;
    private static final DateTimeFormatter TIME=DateTimeFormatter.ofPattern("MM-dd HH:mm:ss", Locale.ROOT);
    private static SharedPreferences store(Context c){return c.getSharedPreferences("service_log",0);}
    static String format(long time){
        return time<=0?"暂无记录":TIME.format(Instant.ofEpochMilli(time).atZone(ZoneId.systemDefault()));
    }
    static String lastStart(Context c){return format(store(c).getLong("start",0));}
    static String history(Context c){return store(c).getString("events","");}
    static int recoveries(Context c){
        SharedPreferences p=store(c);
        return ClockService.today().equals(p.getString("day",""))?p.getInt("count",0):0;
    }
    static void started(Context c,String text,boolean automatic){
        SharedPreferences.Editor edit=store(c).edit().putLong("start",System.currentTimeMillis());
        if(automatic)edit.putString("day",ClockService.today()).putInt("count",recoveries(c)+1);
        edit.apply();event(c,text);
    }
    static void event(Context c,String text){
        StringBuilder lines=new StringBuilder(format(System.currentTimeMillis())).append("  ").append(text);
        String old=history(c);
        if(!old.isEmpty()){
            String[] entries=old.split("\n");
            for(int i=0;i<Math.min(LIMIT-1,entries.length);i++)lines.append('\n').append(entries[i]);
        }
        store(c).edit().putString("events",lines.toString()).apply();
    }
    static boolean notifications(Context c){
        NotificationManager nm=c.getSystemService(NotificationManager.class);
        NotificationChannel channel=nm.getNotificationChannel("clock");
        return nm.areNotificationsEnabled() && (channel==null || channel.getImportance()!=NotificationManager.IMPORTANCE_NONE);
    }
    static String reason(int code){
        switch(code){
            case ApplicationExitInfo.REASON_LOW_MEMORY:return "内存不足";
            case ApplicationExitInfo.REASON_CRASH:return "应用崩溃";
            case ApplicationExitInfo.REASON_CRASH_NATIVE:return "原生代码崩溃";
            case ApplicationExitInfo.REASON_ANR:return "应用无响应";
            case ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE:return "资源使用过高";
            case ApplicationExitInfo.REASON_USER_REQUESTED:return "用户请求停止";
            case ApplicationExitInfo.REASON_USER_STOPPED:return "用户会话停止";
            case ApplicationExitInfo.REASON_PERMISSION_CHANGE:return "权限变更";
            case ApplicationExitInfo.REASON_PACKAGE_UPDATED:return "应用更新";
            case ApplicationExitInfo.REASON_PACKAGE_STATE_CHANGE:return "应用状态变化";
            case ApplicationExitInfo.REASON_SIGNALED:return "进程收到终止信号";
            case ApplicationExitInfo.REASON_EXIT_SELF:return "进程自行退出";
            case ApplicationExitInfo.REASON_INITIALIZATION_FAILURE:return "初始化失败";
            case ApplicationExitInfo.REASON_DEPENDENCY_DIED:return "依赖进程退出";
            default:return "其他或未知（"+code+"）";
        }
    }
    static String exits(Context c){
        if(Build.VERSION.SDK_INT<30)return "需要 Android 11 或更高版本";
        try{
            StringJoiner lines=new StringJoiner("\n");
            for(ApplicationExitInfo exit:c.getSystemService(ActivityManager.class)
                    .getHistoricalProcessExitReasons(c.getPackageName(),0,5)){
                lines.add(format(exit.getTimestamp())+"  "+reason(exit.getReason()));
            }
            return lines.length()==0?"系统暂无退出记录":lines.toString();
        }catch(RuntimeException unavailable){return "系统未提供退出记录";}
    }
    static String report(Context c){
        String version="";
        try{version=c.getPackageManager().getPackageInfo(c.getPackageName(),0).versionName;}
        catch(android.content.pm.PackageManager.NameNotFoundException ignored){}
        return "刻度悬浮钟 v"+version+" · "+Build.MANUFACTURER+" "+Build.MODEL+" · Android "+Build.VERSION.RELEASE+
            "\n生成时间："+format(System.currentTimeMillis())+
            "\n服务："+(ClockService.running?"运行中，连续 "+ClockService.uptime():"未运行")+
            "\n最近启动："+lastStart(c)+"；今日自动恢复："+recoveries(c)+" 次"+
            "\n悬浮窗："+yn(Settings.canDrawOverlays(c))+"；用量访问："+yn(ClockService.allowed(c))+"；通知："+yn(notifications(c))+
            "\n电池优化豁免："+yn(c.getSystemService(PowerManager.class).isIgnoringBatteryOptimizations(c.getPackageName()))+
            "；后台受限："+(Build.VERSION.SDK_INT>=28?yn(c.getSystemService(ActivityManager.class).isBackgroundRestricted()):"未知")+
            "\n重启或更新后恢复："+yn(ClockRecovery.enabled(c))+
            "\n最近服务事件\n"+(history(c).isEmpty()?"暂无记录":history(c))+"\n系统进程退出记录\n"+exits(c);
    }
    private static String yn(boolean value){return value?"是":"否";}
}
