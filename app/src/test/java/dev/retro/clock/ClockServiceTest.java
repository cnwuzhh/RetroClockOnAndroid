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
}
