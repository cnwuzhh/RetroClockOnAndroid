package dev.retro.clock;

import android.app.*;
import android.content.*;
import android.content.res.AssetFileDescriptor;
import android.media.*;
import android.os.*;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.widget.Toast;
import java.io.IOException;
import java.util.LinkedHashSet;
import java.util.Set;

/** A single user-initiated strike. Never replay a bell on process recovery. */
public final class BellService extends Service {
    static final String TONE="bellTone", VOLUME="bellVolume", SCENE="bellScene";
    static final String HAPTIC="bellHaptic", REDUCE="bellReduce", SHORTCUT="bellShortcut";
    static final String STOP="dev.retro.clock.BELL_STOP";
    private static final String PLAY="dev.retro.clock.STRIKE";
    private static final Set<Runnable> observers=new LinkedHashSet<>();
    private static BellService current;
    private static boolean pending;
    private static long started;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private MediaPlayer player;
    private Impression impression;
    // A short note can finish before the screen effect. Retain only its selection,
    // never the service, audio focus, wake lock or an Activity.
    private static Impression tail;
    static Impression impression(){
        if(current!=null)return current.impression;
        if(SystemClock.elapsedRealtime()-started>=StillnessView.END)tail=null;
        return tail;
    }
    static boolean sounding(){return current!=null&&current.prepared;}
    static void dismissImpression(){tail=null;if(current!=null)current.impression=null;}
    private AudioManager audio;
    private AudioFocusRequest focus;
    private boolean listening,prepared,fading;
    private long fadeStart;
    private float fadeFactor=1f;
    private final BroadcastReceiver unplugged=new BroadcastReceiver(){
        @Override public void onReceive(Context c,Intent intent){
            if(AudioManager.ACTION_AUDIO_BECOMING_NOISY.equals(intent.getAction())||!audible(c))finish();
        }
    };
    static SharedPreferences prefs(Context c){return c.getSharedPreferences("bell",0);}
    static int volume(Context c){return Math.max(0,Math.min(100,prefs(c).getInt(VOLUME,38)));}
    static int tone(Context c){return Instrument.stored(prefs(c).getInt(TONE,0)).ordinal();}
    static void choose(Context c,Instrument instrument){
        if(tone(c)==instrument.ordinal())return;
        stopPlayback();
        prefs(c).edit().putInt(TONE,instrument.id).apply();
        changed();
    }
    static boolean active(){return current!=null;}
    static long elapsed(){return active()||tail!=null?Math.max(0,SystemClock.elapsedRealtime()-started):0;}
    static void observe(Runnable listener){observers.add(listener);}
    static void unobserve(Runnable listener){observers.remove(listener);}
    private static void changed(){for(Runnable listener:new LinkedHashSet<>(observers))listener.run();}
    static void level(Context c,int value){
        prefs(c).edit().putInt(VOLUME,value).apply();
        if(current!=null)current.applyVolume();
    }
    static void stopPlayback(){
        pending=false;tail=null;
        if(current!=null)current.finish();
    }
    static void toggle(View v){toggle(v,false);}
    static void strikeFromHome(View v){toggle(v,true);}
    private static void toggle(View v,boolean fromHome){
        if(current!=null){current.fade();return;}
        if(pending){pending=false;return;}
        Context c=v.getContext().getApplicationContext();
        if(!audible(c)){quiet(c);return;}
        tail=null;pending=true;
        try{
            c.startForegroundService(new Intent(c,BellService.class).setAction(PLAY).putExtra("fromHome",fromHome));
            if(prefs(c).getBoolean(HAPTIC,false))v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
        }catch(IllegalStateException | SecurityException e){
            pending=false;Toast.makeText(c,"系统限制后台播放，请打开静心页敲响",Toast.LENGTH_SHORT).show();
        }
    }
    private static void quiet(Context c){Toast.makeText(c,"请检查钟声音量、媒体音量、静音、勿扰和通话状态",Toast.LENGTH_SHORT).show();}
    static boolean audible(Context c){
        AudioManager m=c.getSystemService(AudioManager.class);
        return volume(c)>0 && m.getStreamVolume(AudioManager.STREAM_MUSIC)>0 && !m.isStreamMute(AudioManager.STREAM_MUSIC)
            && m.getRingerMode()==AudioManager.RINGER_MODE_NORMAL && m.getMode()==AudioManager.MODE_NORMAL
            && c.getSystemService(NotificationManager.class).getCurrentInterruptionFilter()==NotificationManager.INTERRUPTION_FILTER_ALL;
    }
    @Override public IBinder onBind(Intent intent){return null;}
    @Override public int onStartCommand(Intent intent,int flags,int id){
        if(intent==null||!PLAY.equals(intent.getAction())||!pending){
            if(current==this&&STOP.equals(intent==null?null:intent.getAction()))fade();
            else if(current==null)stopSelf(id);
            return START_NOT_STICKY;
        }
        pending=false;
        if(current!=null)return START_NOT_STICKY;
        try{
            Instrument instrument=Instrument.get(tone(this));
            startForeground(2,notification(instrument));
            if(!audible(this)){quiet(this);finish();return START_NOT_STICKY;}
            audio=getSystemService(AudioManager.class);
            AudioAttributes attributes=new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build();
            focus=new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                .setAudioAttributes(attributes).setWillPauseWhenDucked(true)
                .setOnAudioFocusChangeListener(change->{if(change<0)finish();},handler).build();
            if(audio.requestAudioFocus(focus)!=AudioManager.AUDIOFOCUS_REQUEST_GRANTED){
                Toast.makeText(this,"其他应用正在使用音频，请稍后再试",Toast.LENGTH_SHORT).show();finish();return START_NOT_STICKY;
            }
            IntentFilter filter=new IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY);
            filter.addAction(AudioManager.RINGER_MODE_CHANGED_ACTION);
            filter.addAction(NotificationManager.ACTION_INTERRUPTION_FILTER_CHANGED);
            if(Build.VERSION.SDK_INT>=33)registerReceiver(unplugged,filter,Context.RECEIVER_NOT_EXPORTED);
            else registerReceiver(unplugged,filter);
            listening=true;
            player=new MediaPlayer();player.setAudioAttributes(attributes);
            player.setWakeMode(this,PowerManager.PARTIAL_WAKE_LOCK);
            try(AssetFileDescriptor file=getResources().openRawResourceFd(instrument.nextSound())){
                player.setDataSource(file.getFileDescriptor(),file.getStartOffset(),file.getLength());
            }
            player.setOnCompletionListener(mp->{
                if(mp!=player)return;
                if(!fading&&elapsed()<StillnessView.END)tail=impression;
                finish();
            });
            player.setOnErrorListener((mp,what,extra)->{if(mp==player)finish();return true;});
            player.setOnPreparedListener(mp->{
                if(mp!=player)return;
                if(!audible(this)){finish();return;}
                try{
                    prepared=true;started=SystemClock.elapsedRealtime();applyVolume();mp.start();
                    if(intent.getBooleanExtra("fromHome",false)&&prefs(this).getBoolean(Impression.ENABLED,true)
                            &&!prefs(this).getBoolean(REDUCE,false)&&android.animation.ValueAnimator.areAnimatorsEnabled()){
                        impression=Impression.next(prefs(this));
                    }
                    changed();
                }catch(IllegalStateException e){finish();}
            });
            current=this;started=SystemClock.elapsedRealtime();changed();
            player.prepareAsync();
            handler.postDelayed(this::finish,(instrument.seconds+8)*1000L);
        }catch(IOException | RuntimeException e){
            android.util.Log.w("Bell","Playback unavailable",e);
            Toast.makeText(this,"暂时无法播放钟声",Toast.LENGTH_SHORT).show();finish();
        }
        return START_NOT_STICKY;
    }
    private Notification notification(Instrument instrument){
        NotificationManager manager=getSystemService(NotificationManager.class);
        manager.createNotificationChannel(new NotificationChannel("bell","静心钟播放",NotificationManager.IMPORTANCE_LOW));
        PendingIntent open=PendingIntent.getActivity(this,12,new Intent(this,MainActivity.class).putExtra("bell",true)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
        PendingIntent stop=PendingIntent.getService(this,13,new Intent(this,BellService.class).setAction(STOP),PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder builder=new Notification.Builder(this,"bell");
        if(Build.VERSION.SDK_INT>=31)builder.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE);
        return builder.setContentTitle("静心 · "+instrument.label).setContentText("钟声回响中")
            .setSmallIcon(R.drawable.bowl).setOnlyAlertOnce(true).setOngoing(true).setContentIntent(open)
            .addAction(new Notification.Action.Builder(null,"停止钟声",stop).build()).build();
    }
    private void applyVolume(){
        if(prepared&&player!=null){float value=volume(this)*.01f*fadeFactor;player.setVolume(value,value);}
    }
    private void fade(){
        if(!prepared){finish();return;}
        if(fading)return;
        if(impression!=null){impression=null;changed();}
        fading=true;fadeStart=SystemClock.elapsedRealtime();fadeStep();
    }
    private void fadeStep(){
        fadeFactor=1-(SystemClock.elapsedRealtime()-fadeStart)/820f;
        if(fadeFactor<=0){finish();return;}
        applyVolume();handler.postDelayed(this::fadeStep,25);
    }
    private void release(){
        handler.removeCallbacksAndMessages(null);
        if(listening){unregisterReceiver(unplugged);listening=false;}
        if(player!=null){player.release();player=null;}
        if(focus!=null){audio.abandonAudioFocusRequest(focus);focus=null;}
        impression=null;prepared=false;fading=false;fadeFactor=1;
        if(current==this){current=null;changed();}
    }
    private void finish(){release();stopForeground(STOP_FOREGROUND_REMOVE);stopSelf();}
    @Override public void onDestroy(){release();super.onDestroy();}
}
