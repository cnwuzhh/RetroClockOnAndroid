package dev.retro.clock;

import android.app.*;
import android.content.*;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.android.controller.ServiceController;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowSettings;
import static org.junit.Assert.*;
import org.robolectric.util.ReflectionHelpers;
import static org.robolectric.util.ReflectionHelpers.ClassParameter.from;
import static org.robolectric.Shadows.shadowOf;

@RunWith(RobolectricTestRunner.class)
@Config(sdk={34,35})
public class ClockServiceTest {
    private Application app;
    private ServiceController<ClockService> controller;
    private ClockService create(){
        controller=Robolectric.buildService(ClockService.class).create();
        return controller.get();
    }
    @Before public void grant(){
        app=RuntimeEnvironment.getApplication();
        ShadowSettings.setCanDrawOverlays(true);
        shadowOf(app.getSystemService(AppOpsManager.class)).setMode(AppOpsManager.OPSTR_GET_USAGE_STATS,
            android.os.Process.myUid(),app.getPackageName(),AppOpsManager.MODE_ALLOWED);
        assertTrue(ClockRecovery.permitted(app));
    }
    @After public void close(){if(controller!=null)controller.destroy();}

    @Test public void swipeAndStickyRebuildThenNotificationStop(){
        ClockService s=create();
        assertEquals(Service.START_STICKY,s.onStartCommand(new Intent(),0,1));
        assertTrue(ClockRecovery.requested(app));assertTrue(ClockService.running);
        assertEquals(0,RunDiagnostics.recoveries(app));
        SystemClock.sleep(2200);assertEquals("00:00:02",ClockService.uptime());
        assertTrue(shadowOf(s).isLastForegroundNotificationAttached());
        s.onTaskRemoved(new Intent());assertFalse(shadowOf(s).isStoppedBySelf());
        controller.destroy();assertFalse(ClockService.running);
        s=create();assertEquals(Service.START_STICKY,s.onStartCommand(null,0,2));
        assertTrue(shadowOf(s).isLastForegroundNotificationAttached());
        assertEquals(1,RunDiagnostics.recoveries(app));
        assertTrue(RunDiagnostics.history(app).contains("系统重建服务"));
        assertEquals(Service.START_NOT_STICKY,s.onStartCommand(new Intent("stop"),0,3));
        assertFalse(ClockRecovery.requested(app));assertTrue(shadowOf(s).isStoppedBySelf());
        controller.destroy();s=create();assertEquals(Service.START_NOT_STICKY,s.onStartCommand(null,0,4));
        assertFalse(ClockService.running);
    }
    @Test public void boundedLogAndPrivacy(){
        app.getSharedPreferences("usage",0).edit().putLong("app.sensitive.test",13257L).commit();
        for(int i=0;i<20;i++)RunDiagnostics.event(app,"event_"+i);
        String log=RunDiagnostics.history(app);
        assertEquals(12,log.split("\n").length);assertTrue(log.contains("event_19"));assertFalse(log.contains("event_0"));
        assertFalse(RunDiagnostics.report(app).contains("app.sensitive.test"));
        assertEquals("内存不足",RunDiagnostics.reason(ApplicationExitInfo.REASON_LOW_MEMORY));
        assertEquals("应用无响应",RunDiagnostics.reason(ApplicationExitInfo.REASON_ANR));
        assertTrue(RunDiagnostics.reason(999).contains("未知"));
        app.getSharedPreferences("service_log",0).edit().putString("day","2020-01-01").putInt("count",9).commit();
        assertEquals(0,RunDiagnostics.recoveries(app));
    }
    @Test public void restoredTotalsNeverCountDowntime(){
        SharedPreferences usage=app.getSharedPreferences("usage",0);
        usage.edit().putString("day",ClockService.today()).putLong("reader",12000L).commit();
        ClockRecovery.started(app);SystemClock.sleep(45000);
        ClockService s=create();assertEquals(Service.START_STICKY,s.onStartCommand(null,0,1));
        s.onTaskRemoved(new Intent());assertEquals(12000L,usage.getLong("reader",0));
    }
    @Test public void androidActiveAppsStopCancelsOptedInRecovery(){
        app.getSharedPreferences("ui",0).edit().putBoolean(ClockRecovery.AFTER_REBOOT,true).commit();
        ClockRecovery.started(app);
        ApplicationExitInfo exit=org.robolectric.shadows.ShadowActivityManager.ApplicationExitInfoBuilder.newBuilder()
                .setReason(ApplicationExitInfo.REASON_USER_REQUESTED).setTimestamp(System.currentTimeMillis()+10)
                .setProcessName(app.getPackageName()).setPid(123).build();
        shadowOf(app.getSystemService(ActivityManager.class)).addApplicationExitInfo(exit);
        assertTrue(RunDiagnostics.exits(app).contains("用户请求停止"));
        new ClockRecovery().onReceive(app,new Intent(Intent.ACTION_BOOT_COMPLETED));
        assertFalse(ClockRecovery.requested(app));assertNull(shadowOf(app).getNextStartedService());
    }
    @Test public void screenOffHidesOverlayButKeepsService(){
        ClockService s=create();assertEquals(Service.START_STICKY,s.onStartCommand(new Intent(),0,1));
        Dial dial=org.robolectric.util.ReflectionHelpers.getField(s,"dial");
        PowerManager power=app.getSystemService(PowerManager.class);
        shadowOf(power).setIsInteractive(false);
        app.sendBroadcast(new Intent(Intent.ACTION_SCREEN_OFF));shadowOf(Looper.getMainLooper()).idle();
        assertEquals(android.view.View.GONE,dial.getVisibility());
        assertTrue(ClockService.running);assertTrue(ClockRecovery.requested(app));
        shadowOf(power).setIsInteractive(true);
        app.sendBroadcast(new Intent(Intent.ACTION_USER_PRESENT));shadowOf(Looper.getMainLooper()).idle();
        assertEquals(android.view.View.VISIBLE,dial.getVisibility());
    }
    @Test public void permissionRevokedStopsRecovery(){
        ClockRecovery.started(app);ShadowSettings.setCanDrawOverlays(false);
        ClockService s=create();assertEquals(Service.START_NOT_STICKY,s.onStartCommand(null,0,1));
        assertFalse(ClockRecovery.requested(app));assertFalse(ClockService.running);
    }
    @Test public void rebootAndUpdateRequireOptInAndPreviousActiveSession(){
        ClockRecovery receiver=new ClockRecovery();Intent boot=new Intent(Intent.ACTION_BOOT_COMPLETED);
        ClockRecovery.started(app);receiver.onReceive(app,boot);
        assertNull(shadowOf(app).getNextStartedService());
        app.getSharedPreferences("ui",0).edit().putBoolean(ClockRecovery.AFTER_REBOOT,true).commit();
        receiver.onReceive(app,boot);assertEquals(ClockRecovery.RESTORE,shadowOf(app).getNextStartedService().getAction());
        receiver.onReceive(app,new Intent(Intent.ACTION_MY_PACKAGE_REPLACED));
        assertEquals(ClockRecovery.RESTORE,shadowOf(app).getNextStartedService().getAction());
        ClockRecovery.stopped(app);receiver.onReceive(app,boot);
        assertNull(shadowOf(app).getNextStartedService());
    }

    private void foreground(ClockService s,String appName){
        ReflectionHelpers.callInstanceMethod(s,"applyForeground",from(String.class,appName));
    }
    private Dial dial(ClockService s){return ReflectionHelpers.getField(s,"dial");}
    @Test public void manualPauseActuallyRemovesWindowAcrossRestart(){
        ClockService s=create();s.onStartCommand(new Intent(),0,1);
        assertNotNull(dial(s).getParent());
        Notification n=shadowOf(s).getLastForegroundNotification();
        assertEquals("暂停显示",n.actions[0].title.toString());assertEquals("完全停止",n.actions[1].title.toString());
        s.onStartCommand(new Intent(ClockService.HIDE),0,2);
        assertNull(dial(s).getParent());assertTrue(ClockService.running);
        foreground(s,"app.reader");assertNull(dial(s).getParent());
        Meter meter=ReflectionHelpers.getField(s,"meter");assertEquals("app.reader",meter.app);
        assertEquals(OverlayPolicy.MANUAL,new OverlayPolicy(app).pause());
        controller.destroy();s=create();s.onStartCommand(null,0,3);
        assertNull(dial(s).getParent());assertTrue(ClockService.running);
        assertEquals("恢复显示",shadowOf(s).getLastForegroundNotification().actions[0].title.toString());
        s.onStartCommand(new Intent(ClockService.SHOW),0,4);assertNotNull(dial(s).getParent());
        s.onStartCommand(new Intent(ClockService.HIDE),0,5);s.onStartCommand(new Intent("stop"),0,6);
        assertEquals(0,new OverlayPolicy(app).pause());assertFalse(ClockRecovery.requested(app));
        controller.destroy();s=create();assertEquals(Service.START_NOT_STICKY,s.onStartCommand(new Intent(ClockService.SHOW),0,7));
        assertFalse(ClockService.running);
    }
    @Test public void avoidanceSurvivesManualResumeAndSwitchGaps(){
        OverlayPolicy policy=new OverlayPolicy(app);
        policy.prefs.edit().putStringSet(OverlayPolicy.PACKAGES,java.util.Collections.singleton("app.pay")).apply();
        ClockService s=create();s.onStartCommand(new Intent(),0,1);
        Meter meter=ReflectionHelpers.getField(s,"meter");
        foreground(s,"app.other");assertNotNull(dial(s).getParent());
        foreground(s,"app.pay");assertNull(dial(s).getParent());assertEquals("app.pay",meter.app);
        policy.choose(4);foreground(s,"app.other");assertNull(dial(s).getParent());
        policy.resume();foreground(s,"app.pay");assertNull(dial(s).getParent());
        policy.prefs.edit().putBoolean(OverlayPolicy.COUNT,false).apply();
        foreground(s,"app.pay");assertNull(meter.app);
        foreground(s,null);assertNull(dial(s).getParent());
        foreground(s,"app.other");assertNotNull(dial(s).getParent());assertEquals("app.other",meter.app);
        policy.prefs.edit().putBoolean(OverlayPolicy.AUTO,false).apply();
        foreground(s,"app.pay");assertNotNull(dial(s).getParent());assertEquals("app.pay",meter.app);
    }
    @Test public void timedAndUnlockPause(){
        ClockService s=create();s.onStartCommand(new Intent(),0,1);OverlayPolicy policy=new OverlayPolicy(app);
        for(int i=0;i<3;i++){
            policy.choose(i);long duration=OverlayPolicy.MINUTES[i]*60000L;
            SystemClock.sleep(duration-1000);foreground(s,"reader");assertNull(dial(s).getParent());
            SystemClock.sleep(1001);foreground(s,"reader");assertNotNull(dial(s).getParent());
        }
        policy.choose(3);foreground(s,"reader");assertNull(dial(s).getParent());
        app.sendBroadcast(new Intent(Intent.ACTION_SCREEN_ON));shadowOf(Looper.getMainLooper()).idle();
        assertEquals(OverlayPolicy.UNLOCK,policy.pause());
        app.sendBroadcast(new Intent(Intent.ACTION_USER_PRESENT));shadowOf(Looper.getMainLooper()).idle();
        assertEquals(0,policy.pause());assertNotNull(dial(s).getParent());
        policy.choose(4);policy.unlocked();assertEquals(OverlayPolicy.MANUAL,policy.pause());
    }
    @Test public void longPressOpensHomeWithoutPausingOrPlaying(){
        ClockService s=create();s.onStartCommand(new Intent(),0,1);
        for(android.view.View target:new android.view.View[]{dial(s),dial(s).bell,dial(s).avoid}){
            assertTrue(target.performLongClick());
            Intent open=shadowOf(app).getNextStartedActivity();assertNotNull(open);
            assertTrue(open.getBooleanExtra("bell",false));assertEquals(MainActivity.class.getName(),open.getComponent().getClassName());
            assertTrue((open.getFlags()&Intent.FLAG_ACTIVITY_NEW_TASK)!=0);
            assertEquals(0,new OverlayPolicy(app).pause());assertFalse(BellService.active());
        }
    }

    private void touch(Dial d,int action,float x,float y){
        long now=SystemClock.uptimeMillis();
        android.view.MotionEvent event=android.view.MotionEvent.obtain(now,now,action,x,y,0);
        try{assertTrue(d.dispatchTouchEvent(event));}finally{event.recycle();}
    }
    @Test public void quickButtonTenMinutesKeepsServiceAndAvoidance(){
        ClockService s=create();s.onStartCommand(new Intent(),0,1);
        OverlayPolicy policy=new OverlayPolicy(app);
        Dial d=dial(s);shadowOf(Looper.getMainLooper()).idle();
        float density=app.getResources().getDisplayMetrics().density;
        int w=Math.round(212*density),h=Math.round(126*density);
        d.measure(android.view.View.MeasureSpec.makeMeasureSpec(w,android.view.View.MeasureSpec.EXACTLY),android.view.View.MeasureSpec.makeMeasureSpec(h,android.view.View.MeasureSpec.EXACTLY));
        d.layout(0,0,w,h);
        float x=183*density,y=13*density;
        touch(d,0,x,y);touch(d,2,x-36*density,y);touch(d,1,x-36*density,y);
        shadowOf(Looper.getMainLooper()).idle();assertEquals(0,policy.pause());assertFalse(d.details);
        touch(d,0,x,y);touch(d,1,x,y);shadowOf(Looper.getMainLooper()).idle();
        assertTrue(policy.pause()>0);assertTrue(ClockService.running);assertNull(d.getParent());
        long deadline=app.getSharedPreferences("clock_state",0).getLong("pauseElapsed",0);
        long remaining=deadline-SystemClock.elapsedRealtime();
        assertEquals(600000L,remaining,100L);
        foreground(s,"reader");SystemClock.sleep(remaining-1000);foreground(s,"reader");
        assertNull(d.getParent());assertTrue(policy.pause()>0);
        Meter m=ReflectionHelpers.getField(s,"meter");assertTrue(m.total()>=remaining-1000);
        SystemClock.sleep(1000);foreground(s,"reader");assertNotNull(d.getParent());assertEquals(0,policy.pause());
        d.performClick();assertTrue(d.details);d.avoid.performClick();assertNull(d.getParent());
        policy.prefs.edit().putStringSet(OverlayPolicy.PACKAGES,java.util.Collections.singleton("listed")).apply();
        SystemClock.sleep(600000);foreground(s,"listed");assertEquals(0,policy.pause());assertNull(d.getParent());
        foreground(s,"reader");assertNotNull(d.getParent());assertTrue(d.details);
        d.avoid.performClick();s.onStartCommand(new Intent(ClockService.SHOW),0,2);
        foreground(s,"reader");assertEquals(0,policy.pause());assertNotNull(d.getParent());
    }
}
