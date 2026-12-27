package dev.retro.clock;

import android.app.ActivityManager;
import android.app.ApplicationExitInfo;
import android.content.*;
import android.os.Build;
import android.provider.Settings;
import android.util.Log;

/** System broadcasts are only a fallback for a previously active, opted-in clock. */
public final class ClockRecovery extends BroadcastReceiver {
    static final String RESTORE="dev.retro.clock.RESTORE";
    static final String AFTER_REBOOT="resumeAfterReboot";
    private static final String STARTED="clockStartedAt";

    private static SharedPreferences state(Context c){return c.getSharedPreferences("clock_state",0);}
    static boolean requested(Context c){return state(c).getLong(STARTED,0)>0;}
    static void started(Context c){
        state(c).edit().putLong(STARTED,System.currentTimeMillis()).apply();
    }
    static void stopped(Context c){
        // A stop must survive immediate process teardown, even if onDestroy never runs.
        state(c).edit().remove(STARTED).remove(OverlayPolicy.PAUSE).commit();
    }
    static boolean enabled(Context c){
        return c.getSharedPreferences("ui",0).getBoolean(AFTER_REBOOT,false);
    }
    static boolean permitted(Context c){return Settings.canDrawOverlays(c)&&ClockService.allowed(c);}

    // Android's active-apps Stop control does not deliver a service callback.
    static void respectSystemStop(Context c){
        if(Build.VERSION.SDK_INT<30||!requested(c)||ClockService.running)return;
        long since=state(c).getLong(STARTED,0);
        for(ApplicationExitInfo exit:c.getSystemService(ActivityManager.class)
                .getHistoricalProcessExitReasons(c.getPackageName(),0,8)){
            if(exit.getTimestamp()<since)continue;
            if(exit.getReason()==ApplicationExitInfo.REASON_USER_REQUESTED ||
                    exit.getReason()==ApplicationExitInfo.REASON_USER_STOPPED){
                RunDiagnostics.event(c,"系统记录到用户停止，已取消恢复");
                stopped(c);return;
            }
        }
    }
    @Override public void onReceive(Context context,Intent intent){
        String action=intent.getAction();
        if(!Intent.ACTION_BOOT_COMPLETED.equals(action)&&!Intent.ACTION_MY_PACKAGE_REPLACED.equals(action))return;
        if(ClockService.running||!enabled(context)||!requested(context))return;
        try {
            respectSystemStop(context);
            if(!requested(context))return;
            if(!permitted(context)){RunDiagnostics.event(context,"恢复取消：权限未开启");stopped(context);return;}
            context.startForegroundService(new Intent(context,ClockService.class).setAction(RESTORE).putExtra("source",action));
        } catch(RuntimeException e){
            // Do not retry from a background timer if Android denies the launch.
            RunDiagnostics.event(context,"恢复未能启动："+e.getClass().getSimpleName());
            Log.w("Clock","Automatic restore unavailable; open the app to resume",e);
        }
    }
}
