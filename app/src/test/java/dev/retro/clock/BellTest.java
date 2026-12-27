package dev.retro.clock;

import android.app.*;
import android.content.*;
import android.media.*;
import android.os.Looper;
import android.view.*;
import android.widget.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.android.controller.ServiceController;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.*;
import org.robolectric.util.ReflectionHelpers;
import java.time.Duration;
import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

@RunWith(RobolectricTestRunner.class)
@Config(sdk={34,35})
public class BellTest {
    private Application app;
    private AudioManager audio;
    private NotificationManager notifications;
    private ServiceController<BellService> controller;
    @Before public void setup(){
        app=RuntimeEnvironment.getApplication();
        app.getSharedPreferences("updates",0).edit().putBoolean("automatic",false).commit();
        audio=app.getSystemService(AudioManager.class);
        audio.setStreamVolume(AudioManager.STREAM_MUSIC,7,0);
        audio.setRingerMode(AudioManager.RINGER_MODE_NORMAL);
        notifications=app.getSystemService(NotificationManager.class);
        shadowOf(notifications).setNotificationPolicyAccessGranted(true);
        notifications.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALL);
        ShadowMediaPlayer.setMediaInfoProvider(source->new ShadowMediaPlayer.MediaInfo(38000,5));
    }
    @After public void cleanup(){BellService.stopPlayback();if(controller!=null)controller.destroy();}
    private void advance(long ms){shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms));}
    private BellService play(){
        assertTrue(BellService.audible(app));BellService.toggle(new View(app));
        Intent launch=shadowOf(app).getNextStartedService();assertNotNull(launch);
        assertEquals(BellService.class.getName(),launch.getComponent().getClassName());
        controller=Robolectric.buildService(BellService.class).create();BellService s=controller.get();
        assertEquals(Service.START_NOT_STICKY,s.onStartCommand(launch,0,1));advance(50);return s;
    }
    @Test public void naturalFinishDoesNotRestartClock(){
        BellService s=play();assertTrue(BellService.active());assertFalse(ClockService.running);
        MediaPlayer player=ReflectionHelpers.getField(s,"player");assertTrue(player.isPlaying());
        advance(26000);assertTrue(BellService.active());advance(12100);
        assertFalse(BellService.active());assertFalse(ClockService.running);assertNotNull(shadowOf(audio).getLastAbandonedAudioFocusRequest());
        assertNull(ReflectionHelpers.getField(s,"player"));assertTrue(shadowOf(s).isStoppedBySelf());
    }
    @Test public void repeatedTapFadesSingleStrike(){
        BellService s=play();assertTrue(BellService.active());BellService.level(app,75);
        BellService.toggle(new View(app));advance(300);assertTrue(BellService.active());
        BellService.toggle(new View(app));advance(650);assertFalse(BellService.active());assertNull(shadowOf(app).getNextStartedService());
        assertEquals(75,BellService.volume(app));assertFalse(shadowOf(s).isLastForegroundNotificationAttached());
    }
    @Test public void focusDeniedNoPlayback(){
        shadowOf(audio).setNextFocusRequestResponse(AudioManager.AUDIOFOCUS_REQUEST_FAILED);
        BellService s=play();assertFalse(BellService.active());assertTrue(shadowOf(s).isStoppedBySelf());
    }
    @Test public void respectQuietAndCall(){
        BellService.level(app,0);BellService.toggle(new View(app));assertNull(shadowOf(app).getNextStartedService());
        BellService.level(app,30);notifications.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_NONE);
        assertFalse(BellService.audible(app));notifications.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALL);
        audio.setRingerMode(AudioManager.RINGER_MODE_SILENT);assertFalse(BellService.audible(app));
        audio.setRingerMode(AudioManager.RINGER_MODE_NORMAL);audio.setMode(AudioManager.MODE_IN_COMMUNICATION);assertFalse(BellService.audible(app));
    }
    @Test public void unplugStopsAndStaleControlsNeverReplay(){
        BellService s=play();assertTrue(BellService.active());app.sendBroadcast(new Intent(AudioManager.ACTION_AUDIO_BECOMING_NOISY));advance(100);
        assertFalse(BellService.active());assertEquals(Service.START_NOT_STICKY,s.onStartCommand(null,0,2));
        s.onStartCommand(new Intent(BellService.STOP),0,3);assertFalse(BellService.active());
    }
    private View find(View root,String text){
        if(text.contentEquals(String.valueOf(root.getContentDescription()))||root instanceof TextView&&text.contentEquals(((TextView)root).getText()))return root;
        if(root instanceof ViewGroup){ViewGroup group=(ViewGroup)root;
            for(int i=0;i<group.getChildCount();i++){View v=find(group.getChildAt(i),text);if(v!=null)return v;}}
        return null;
    }
    private void scenes(){
        MainActivity a=Robolectric.buildActivity(MainActivity.class,new Intent(app,MainActivity.class).putExtra("bell",true)).setup().get();
        View root=a.getWindow().getDecorView();assertNotNull(find(root,"敲响颂钵"));
        for(Instrument item:Instrument.ALL){
            View option=find(root,item.label+"，"+item.seconds+" 秒");
            assertNotNull(option);option.performClick();assertTrue(option.isSelected());
            assertEquals(item.ordinal(),BellService.tone(a));
            assertSame(item,find(root,"敲响"+item.label).getTag());
        }
        find(root,"铜磬，34 秒").performClick();assertEquals(2,BellService.tone(a));
        for(int index:new int[]{1,2,0}){
            find(root,"切换静心场景").performClick();AlertDialog dialog=ShadowAlertDialog.getLatestAlertDialog();
            dialog.getListView().performItemClick(null,index,index);advance(30);
            assertEquals(index,BellService.prefs(a).getInt(BellService.SCENE,-1));assertEquals(2,BellService.tone(a));
            assertNotNull(find(root,"轻触敲响"));
            assertSame(Instrument.CHIME,find(root,"敲响铜磬").getTag());
        }
        assertNull(shadowOf(app).getNextStartedService());
        play();assertNotNull(find(root,"回响中"));find(root,"淡停钟声").performClick();advance(950);
        assertNotNull(find(root,"轻触敲响"));assertFalse(ClockService.running);
    }
    @Test public void phoneScenes(){scenes();}
    @Test public void switchDuringPlaybackAndRestore(){
        Dial dial=new Dial(app);play();assertTrue(BellService.active());
        BellService.choose(app,Instrument.HANDPAN);assertFalse(BellService.active());
        dial.updateBell();assertEquals("敲响手碟",dial.bell.getContentDescription());
        assertNull(shadowOf(app).getNextStartedService());
        Dial recreated=new Dial(app);assertEquals("敲响手碟",recreated.bell.getContentDescription());
        assertSame(Instrument.BOWL,Instrument.get(-1));assertSame(Instrument.BOWL,Instrument.get(99));
    }
    @Test public void allInstrumentsDistinctAndPackaged()throws Exception{
        java.util.Set<Integer> ids=new java.util.HashSet<>();
        for(Instrument item:Instrument.ALL){
            assertTrue(ids.add(item.art));assertTrue(ids.add(item.sound));assertTrue(ids.add(item.mini));
            try(android.content.res.AssetFileDescriptor fd=app.getResources().openRawResourceFd(item.sound)){
                assertEquals(item.seconds*64000L+44,fd.getLength());
            }
            assertNotNull(app.getDrawable(item.art));assertNotNull(app.getDrawable(item.mini));
        }
    }
    @Test public void notificationFadeAndHiddenShortcut(){
        BellService.prefs(app).edit().putBoolean(BellService.SHORTCUT,false).apply();
        Dial d=new Dial(app);d.updateBell();assertEquals(View.GONE,d.bell.getVisibility());
        assertEquals(View.VISIBLE,d.avoid.getVisibility());
        BellService service=play();assertTrue(BellService.active());
        service.onStartCommand(new Intent(BellService.STOP),0,2);advance(950);
        assertFalse(BellService.active());assertNull(shadowOf(app).getNextStartedService());
    }
    @Test public void lossOfFocusStopsWithoutReplay(){
        BellService s=play();assertTrue(BellService.active());
        AudioFocusRequest focus=ReflectionHelpers.getField(s,"focus");
        AudioManager.OnAudioFocusChangeListener listener=ReflectionHelpers.callInstanceMethod(focus,"getOnAudioFocusChangeListener");
        listener.onAudioFocusChange(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT);assertFalse(BellService.active());
        listener.onAudioFocusChange(AudioManager.AUDIOFOCUS_GAIN);assertFalse(BellService.active());
    }
    @Test @Config(qualifiers="zh-rCN-sw800dp-w1280dp-h800dp-land-night-xhdpi") public void tabletScenes(){scenes();}
    @Test public void floatingBellDragThenTap(){
        ShadowSettings.setCanDrawOverlays(true);
        shadowOf(app.getSystemService(AppOpsManager.class)).setMode(AppOpsManager.OPSTR_GET_USAGE_STATS,
            android.os.Process.myUid(),app.getPackageName(),AppOpsManager.MODE_ALLOWED);
        ServiceController<ClockService> clock=Robolectric.buildService(ClockService.class).create();
        try{
            ClockService s=clock.get();s.onStartCommand(new Intent(),0,1);advance(100);
            Dial d=ReflectionHelpers.getField(s,"dial");float scale=app.getResources().getDisplayMetrics().density;
            for(int action:new int[]{0,2,1}){
                MotionEvent e=MotionEvent.obtain(0,0,action,(action==0?183:140)*scale,98*scale,0);
                assertTrue(d.dispatchTouchEvent(e));e.recycle();
            }
            advance(20);assertNull(shadowOf(app).getNextStartedService());assertEquals(0,new OverlayPolicy(app).pause());
            for(int action:new int[]{0,1}){
                MotionEvent e=MotionEvent.obtain(0,0,action,183*scale,98*scale,0);d.dispatchTouchEvent(e);e.recycle();
            }
            advance(20);Intent launch=shadowOf(app).getNextStartedService();assertNotNull(launch);
            controller=Robolectric.buildService(BellService.class).create();controller.get().onStartCommand(launch,0,1);advance(30);
            assertTrue(BellService.active());assertEquals("淡停钟声",d.bell.getContentDescription());
            d.avoid.performClick();assertNull(d.getParent());assertTrue(BellService.active());
            s.onStartCommand(new Intent("stop"),0,2);assertFalse(BellService.active());
        }finally{clock.destroy();}
    }
}
