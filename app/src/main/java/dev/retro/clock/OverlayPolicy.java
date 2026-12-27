package dev.retro.clock;

import android.content.Context;
import android.os.SystemClock;
import android.provider.Settings;
import android.content.SharedPreferences;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;

/** The foreground service and the presence of its window are independent. */
final class OverlayPolicy {
    static final String AUTO="avoidEnabled", PACKAGES="avoidPackages", COUNT="countDuringAvoidance";
    static final String PAUSE="overlayPause";
    static final long MANUAL=-1, UNLOCK=-2;
    static final String[] CHOICES={"暂停显示 5 分钟","暂停显示 15 分钟","暂停显示 30 分钟","暂停至下次解锁","暂停至手动恢复"};
    static final int[] MINUTES={5,15,30};
    private final int boot;
    private final SharedPreferences state;
    final SharedPreferences prefs;

    OverlayPolicy(Context context){
        boot=Settings.Global.getInt(context.getContentResolver(),Settings.Global.BOOT_COUNT,-1);
        prefs=context.getSharedPreferences("ui",0);
        state=context.getSharedPreferences("clock_state",0);
    }
    void choose(int index){
        if(index<0||index>=CHOICES.length)throw new IllegalArgumentException("pause");
        if(index<MINUTES.length)pauseMinutes(MINUTES[index]);
        else state.edit().putLong(PAUSE,index==MINUTES.length?UNLOCK:MANUAL).apply();
    }
    void pauseMinutes(int minutes){
        long duration=minutes*60000L;
        state.edit().putLong(PAUSE,System.currentTimeMillis()+duration)
                .putLong("pauseElapsed",SystemClock.elapsedRealtime()+duration)
                .putInt("pauseBoot",boot).apply();
    }
    void resume(){state.edit().remove(PAUSE).apply();}
    void unlocked(){if(state.getLong(PAUSE,0)==UNLOCK)resume();}
    long pause(){
        long value=state.getLong(PAUSE,0);
        if(value>0){
            // Include deep sleep without expiring early when wall time is corrected.
            // After a reboot the old elapsed clock no longer applies.
            boolean sameBoot=state.getInt("pauseBoot",-2)==boot;
            boolean expired=sameBoot ? SystemClock.elapsedRealtime()>=state.getLong("pauseElapsed",0)
                    : System.currentTimeMillis()>=value;
            if(expired){resume();return 0;}
        }
        return value;
    }
    static String describe(long pause){
        if(pause==UNLOCK)return "暂停至下次解锁";
        if(pause==MANUAL)return "暂停至手动恢复";
        if(pause<=0)return "正常显示";
        return "暂停至 "+DateTimeFormatter.ofPattern("HH:mm:ss",Locale.ROOT)
                .format(Instant.ofEpochMilli(pause).atZone(ZoneId.systemDefault()));
    }
    Set<String> packages(){return prefs.getStringSet(PACKAGES,Collections.emptySet());}
    boolean enabled(){return prefs.getBoolean(AUTO,true);}
    boolean count(){return prefs.getBoolean(COUNT,true);}
    boolean avoids(String pkg){
        if(!enabled())return false;
        Set<String> blocked=packages();
        // Between PAUSE and RESUME Android may report no current package. Don't flash
        // the overlay during that gap when the user has configured an exclusion list.
        return pkg==null?!blocked.isEmpty():blocked.contains(pkg);
    }
}
