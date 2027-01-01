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
    private BellService play(){return play(false);}
    private BellService play(boolean home){
        assertTrue(BellService.audible(app));
        if(home)BellService.strikeFromHome(new View(app));else BellService.toggle(new View(app));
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
        BellService s=play(true);assertFalse(BellService.active());assertTrue(shadowOf(s).isStoppedBySelf());
        assertFalse(BellService.prefs(app).contains("glyphBag"));
    }
    @Test public void respectQuietAndCall(){
        BellService.level(app,0);BellService.strikeFromHome(new View(app));assertFalse(BellService.prefs(app).contains("glyphBag"));assertNull(shadowOf(app).getNextStartedService());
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
            assertTrue(BellService.active());assertNull(BellService.impression());assertEquals("淡停钟声",d.bell.getContentDescription());
            d.avoid.performClick();assertNull(d.getParent());assertTrue(BellService.active());
            s.onStartCommand(new Intent("stop"),0,2);assertFalse(BellService.active());
        }finally{clock.destroy();}
    }

    @Test public void allSelectionsRotateOnlyChosenWords(){
        SharedPreferences prefs=BellService.prefs(app);
        assertEquals(15,Impression.selection(prefs));
        int last=-1;
        for(int mask=1;mask<=15;mask++){
            Impression.select(prefs,mask);
            for(int round=0;round<8;round++){
                int seen=0;
                for(int j=0;j<Integer.bitCount(mask);j++){
                    int word=Impression.next(prefs).word.ordinal();
                    if(Integer.bitCount(mask)>1)assertNotEquals(last,word);
                    seen|=1<<word;last=word;
                }
                assertEquals(mask,seen);
            }
        }
    }
    @Test public void oldBagsAndDisabledSettingSurviveWordChanges(){
        SharedPreferences prefs=BellService.prefs(app);
        prefs.edit().putInt("glyphBag",4).putInt("inkBag0",8).putBoolean(Impression.ENABLED,false).apply();
        Impression.select(prefs,8);Impression.select(prefs,0);
        Impression next=Impression.next(prefs);
        assertSame(Impression.Word.KONG,next.word);assertEquals(2,next.glyph);assertEquals(3,next.palette);
        assertFalse(prefs.getBoolean(Impression.ENABLED,true));
        prefs.edit().putInt("calligraphyWords",32).apply();assertEquals(15,Impression.selection(prefs));
    }
    private AlertDialog openWords(MainActivity activity){
        find(activity.getWindow().getDecorView(),"静心设置").performClick();advance(40);
        AlertDialog settings=ShadowAlertDialog.getLatestAlertDialog();
        assertEquals("选字",settings.getButton(AlertDialog.BUTTON_NEGATIVE).getText().toString());
        settings.getButton(AlertDialog.BUTTON_NEGATIVE).performClick();advance(60);
        return ShadowAlertDialog.getLatestAlertDialog();
    }
    @Test public void wordPickerRequiresSelectionAndHonorsCancel(){
        MainActivity activity=Robolectric.buildActivity(MainActivity.class).setup().get();
        AlertDialog picker=openWords(activity);ListView list=picker.getListView();
        for(int i=0;i<4;i++){
            assertEquals("靜定安空".substring(i,i+1),list.getItemAtPosition(i));
            assertTrue(list.isItemChecked(i));list.performItemClick(list.getChildAt(i),i,i);
        }
        assertFalse(picker.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled());
        list.performItemClick(list.getChildAt(2),2,2);
        assertTrue(picker.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled());
        picker.getButton(AlertDialog.BUTTON_POSITIVE).performClick();advance(60);
        assertEquals(4,Impression.selection(BellService.prefs(app)));
        picker=openWords(activity);list=picker.getListView();assertEquals(1,list.getCheckedItemCount());
        assertTrue(list.isItemChecked(2));list.performItemClick(list.getChildAt(0),0,0);
        picker.getButton(AlertDialog.BUTTON_NEGATIVE).performClick();advance(60);
        play(true);assertSame(Impression.Word.AN,BellService.impression().word);
    }
    @Test public void allWordMasksPackaged(){
        java.util.Set<Integer> ids=new java.util.HashSet<>();
        for(Impression.Word word:Impression.WORDS){
            assertEquals(6,word.sharp.length);assertEquals(6,word.soft.length);
            for(int[] masks:new int[][]{word.sharp,word.soft})for(int mask:masks){
                assertTrue(ids.add(mask));assertNotNull(app.getDrawable(mask));
            }
        }
    }
    @Test public void randomRoundsAcrossScenes(){
        SharedPreferences prefs=BellService.prefs(app);
        int last=-1,seen=0;int[] previous={-1,-1,-1},colors=new int[3];
        for(int i=0;i<240;i++){
            int k=i%3;prefs.edit().putInt(BellService.SCENE,k).apply();
            Impression x=Impression.next(prefs);
            assertEquals(k,x.scene);assertNotEquals(last,x.glyph);assertNotEquals(previous[k],x.palette);
            last=x.glyph;previous[k]=x.palette;seen|=1<<x.glyph;colors[k]|=1<<x.palette;
            if(i%6==5){assertEquals(63,seen);seen=0;}
            if(i/3%4==3){assertEquals(15,colors[k]);colors[k]=0;}
        }
        assertFalse(prefs.contains(BellService.TONE));
    }
    @Test public void homeStrikeSurvivesRecreationAndEndsBeforeAudio(){
        org.robolectric.android.controller.ActivityController<MainActivity> screen=Robolectric.buildActivity(MainActivity.class).setup();
        View root=screen.get().getWindow().getDecorView();
        assertTrue(find(root,"敲响颂钵").performClick());Intent intent=shadowOf(app).getNextStartedService();
        assertTrue(intent.getBooleanExtra("fromHome",false));
        controller=Robolectric.buildService(BellService.class).create();controller.get().onStartCommand(intent,0,1);advance(80);
        Impression pick=BellService.impression();assertNotNull(pick);
        assertEquals(View.VISIBLE,((StillnessView)ReflectionHelpers.getField(screen.get(),"stillness")).getVisibility());
        int mask=BellService.prefs(app).getInt("glyphBag",-1);assertEquals(5,Integer.bitCount(mask));
        screen.recreate();advance(100);
        StillnessView view=ReflectionHelpers.getField(screen.get(),"stillness");
        assertSame(pick,ReflectionHelpers.getField(view,"choice"));assertSame(pick,BellService.impression());
        assertEquals(mask,BellService.prefs(app).getInt("glyphBag",-1));
        advance(19000);assertTrue(BellService.active());assertEquals(View.GONE,view.getVisibility());
        screen.pause().stop().destroy();
    }
    @Test public void tapOnInkFadesWithoutRedrawing(){
        MainActivity a=Robolectric.buildActivity(MainActivity.class).setup().get();play(true);
        StillnessView layer=ReflectionHelpers.getField(a,"stillness");assertEquals(View.VISIBLE,layer.getVisibility());
        int mask=BellService.prefs(app).getInt("glyphBag",-1);
        assertTrue(layer.performClick());advance(900);assertFalse(BellService.active());
        assertEquals(View.GONE,layer.getVisibility());assertEquals(mask,BellService.prefs(app).getInt("glyphBag",-1));
    }
    @Test public void disabledCalligraphyKeepsSound(){
        BellService.prefs(app).edit().putBoolean(Impression.ENABLED,false).apply();play(true);
        assertTrue(BellService.active());assertNull(BellService.impression());assertFalse(BellService.prefs(app).contains("glyphBag"));
    }
    @Test public void reducedMotionSkipsCalligraphy(){
        BellService.prefs(app).edit().putBoolean(BellService.REDUCE,true).apply();play(true);
        assertTrue(BellService.active());assertNull(BellService.impression());assertFalse(BellService.prefs(app).contains("glyphBag"));
    }

    @Test public void stableToneIdsAfterGongRetirement(){
        Instrument[] old={Instrument.BOWL,Instrument.TEMPLE,Instrument.CHIME,Instrument.BOWL,Instrument.CRYSTAL,Instrument.HANDPAN};
        for(int i=0;i<old.length;i++){
            BellService.prefs(app).edit().putInt(BellService.TONE,i).apply();
            assertSame(old[i],Instrument.get(BellService.tone(app)));
        }
        assertEquals(9,Instrument.ALL.length);
        for(Instrument item:Instrument.ALL){
            BellService.choose(app,item);
            assertSame(item,Instrument.stored(BellService.prefs(app).getInt(BellService.TONE,-1)));
            assertNotNull(app.getDrawable(item.icon));
            assertTrue(item.x>0&&item.x<1&&item.y>0&&item.y<1&&item.radius>0);
        }
    }
    @Test public void qinAvoidsRepeatingPluck()throws Exception{
        int last=0;
        for(int i=0;i<20;i++){
            int res=Instrument.QIN.nextSound();assertNotEquals(last,res);last=res;
            assertTrue(res==R.raw.qin0||res==R.raw.qin1||res==R.raw.qin2);
        }
        for(int id:new int[]{R.raw.qin0,R.raw.qin1,R.raw.qin2}){
            try(android.content.res.AssetFileDescriptor fd=app.getResources().openRawResourceFd(id)){
                assertEquals(9*64000L+44,fd.getLength());
            }
        }
    }
    @Test public void shortNoteReleasesAudioButCompletesCalligraphy(){
        BellService.choose(app,Instrument.QIN);
        ShadowMediaPlayer.setMediaInfoProvider(source->new ShadowMediaPlayer.MediaInfo(9000,5));
        MainActivity a=Robolectric.buildActivity(MainActivity.class).setup().get();
        assertNotNull(find(a.getWindow().getDecorView(),"轻拨琴弦"));
        BellService s=play(true);Impression pick=BellService.impression();assertNotNull(pick);
        StillnessView layer=ReflectionHelpers.getField(a,"stillness");advance(9300);
        assertFalse(BellService.active());assertNull(ReflectionHelpers.getField(s,"player"));
        assertNotNull(shadowOf(audio).getLastAbandonedAudioFocusRequest());
        assertSame(pick,BellService.impression());assertEquals(View.VISIBLE,layer.getVisibility());
        advance(9900);assertNull(BellService.impression());assertEquals(View.GONE,layer.getVisibility());
    }
    @Test public void swipeWrapsWithoutStartingPlayback(){
        MainActivity a=Robolectric.buildActivity(MainActivity.class).setup().get();advance(60);
        View stage=find(a.getWindow().getDecorView(),"敲响颂钵");
        for(int dir:new int[]{1,-1}){
            for(int event:new int[]{0,2,1}){
                MotionEvent m=MotionEvent.obtain(0,0,event,event==0?310:310+dir*240,180,0);
                stage.dispatchTouchEvent(m);m.recycle();
            }
            assertSame(dir==1?Instrument.CHURCH:Instrument.BOWL,stage.getTag());
            assertNull(shadowOf(app).getNextStartedService());
        }
    }
    @Test public void pictureCreditsAvailableOffline(){
        MainActivity a=Robolectric.buildActivity(MainActivity.class).setup().get();
        find(a.getWindow().getDecorView(),"静心设置").performClick();
        ShadowAlertDialog.getLatestAlertDialog().getButton(AlertDialog.BUTTON_NEUTRAL).performClick();advance(50);
        assertNotNull(find(ShadowAlertDialog.getLatestAlertDialog().getWindow().getDecorView(),"图片来源与许可"));
    }
}
