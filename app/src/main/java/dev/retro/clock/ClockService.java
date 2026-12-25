package dev.retro.clock;

import android.app.*;
import android.app.usage.*;
import android.content.*;
import android.content.res.Configuration;
import android.graphics.*;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.Toast;
import java.time.*;


public class ClockService extends Service {
    static boolean running;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private WindowManager wm;
    private WindowManager.LayoutParams params;
    private Dial dial;
    private Meter meter;
    private SharedPreferences data,ui;
    private UsageStatsManager usage;
    private long cursor,lastSave;
    private String top,activity;
    private boolean attached, listening;
    private final BroadcastReceiver screen=new BroadcastReceiver(){
        @Override public void onReceive(Context context,Intent intent){
            handler.removeCallbacksAndMessages(null);
            tick();
        }
    };
    static boolean allowed(Context c){
        return c.getSystemService(AppOpsManager.class).checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS,
            android.os.Process.myUid(),c.getPackageName())==AppOpsManager.MODE_ALLOWED;
    }
    static String today(){return LocalDate.now().toString();}
    @Override public IBinder onBind(Intent i){return null;}
    @Override public int onStartCommand(Intent intent,int flags,int id){
        if(intent!=null && "stop".equals(intent.getAction())){ stopSelf(); return START_NOT_STICKY; }
        if(!running){
            try { startClock(); }
            catch(RuntimeException e){
                android.util.Log.e("Clock","Cannot start clock",e);
                Toast.makeText(this,"无法启动，请检查悬浮窗和使用情况权限",Toast.LENGTH_LONG).show(); stopSelf();
            }
        }
        return START_NOT_STICKY;
    }
    private void startClock(){
        NotificationManager nm=getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel("clock","悬浮钟",NotificationManager.IMPORTANCE_LOW));
        PendingIntent open=PendingIntent.getActivity(this,0,new Intent(this,MainActivity.class),PendingIntent.FLAG_IMMUTABLE);
        PendingIntent stop=PendingIntent.getService(this,1,new Intent(this,ClockService.class).setAction("stop"),PendingIntent.FLAG_IMMUTABLE);
        startForeground(1,new Notification.Builder(this,"clock").setSmallIcon(R.drawable.status)
            .setContentTitle("刻度悬浮钟正在计时").setContentText("轻触切换计时 / 统计，长按打开设置")
            .setContentIntent(open).setOngoing(true).addAction(new Notification.Action.Builder(null,"停止",stop).build()).build());
        wm=getSystemService(WindowManager.class); usage=getSystemService(UsageStatsManager.class);
        ui=getSharedPreferences("ui",0); data=getSharedPreferences("usage",0);
        meter=new Meter(today(),SystemClock.elapsedRealtime());
        meter.restore(data.getAll());
        dial=new Dial(this); dial.details=ui.getBoolean("details",false);
        params=new WindowManager.LayoutParams(dp(212),dp(126),WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,PixelFormat.TRANSLUCENT);
        params.alpha=Dial.WINDOW_ALPHA;
        params.gravity=Gravity.TOP|Gravity.LEFT; params.x=ui.getInt("x",dp(12)); params.y=ui.getInt("y",dp(72));
        clamp(); gestures(); wm.addView(dial,params); attached=true; running=true;
        IntentFilter filter=new IntentFilter(Intent.ACTION_SCREEN_OFF);
        filter.addAction(Intent.ACTION_SCREEN_ON); filter.addAction(Intent.ACTION_USER_PRESENT);
        registerReceiver(screen,filter); listening=true; tick();
    }
    private int dp(int v){return Math.round(v*getResources().getDisplayMetrics().density);}
    private void clamp(){
        Configuration c=getResources().getConfiguration();
        params.x=Math.max(0,Math.min(params.x,dp(c.screenWidthDp)-params.width));
        params.y=Math.max(0,Math.min(params.y,dp(c.screenHeightDp)-params.height));
        if(attached) wm.updateViewLayout(dial,params);
    }
    @Override public void onConfigurationChanged(Configuration c){super.onConfigurationChanged(c); if(attached)clamp();}
    private void gestures(){
        dial.setOnClickListener(v->{dial.details=!dial.details; ui.edit().putBoolean("details",dial.details).apply(); display();});
        dial.setOnLongClickListener(v->{startActivity(new Intent(this,MainActivity.class).putExtra("clock",true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP));return true;});
        dial.setOnTouchListener(new View.OnTouchListener(){
            float x,y; int left,up; boolean drag;
            public boolean onTouch(View v,MotionEvent e){
                float dx=e.getRawX()-x,dy=e.getRawY()-y;
                switch(e.getActionMasked()){
                    case MotionEvent.ACTION_DOWN:
                        x=e.getRawX();y=e.getRawY();left=params.x;up=params.y;drag=false;break;
                    case MotionEvent.ACTION_MOVE:
                        if(Math.hypot(dx,dy)>ViewConfiguration.get(v.getContext()).getScaledTouchSlop()){
                            drag=true; v.cancelLongPress(); v.setPressed(false);
                        }
                        if(drag){params.x=left+Math.round(dx);params.y=up+Math.round(dy);clamp();} break;
                    case MotionEvent.ACTION_UP:
                        if(drag){ui.edit().putInt("x",params.x).putInt("y",params.y).apply();return true;}
                }
                return false;
            }
        });
    }
    // Read only events since the previous poll. A pause for the old activity
    // must not clear a newer activity that has already resumed.
    private String foreground(long now){
        if(cursor==0||cursor>now){cursor=now-3600000; top=null;}
        UsageEvents events=usage.queryEvents(cursor,now);
        cursor=now;
        UsageEvents.Event e=new UsageEvents.Event();
        while(events!=null && events.getNextEvent(e)){
            if(e.getEventType()==UsageEvents.Event.MOVE_TO_FOREGROUND){top=e.getPackageName();activity=e.getClassName();}
            else if(e.getEventType()==UsageEvents.Event.MOVE_TO_BACKGROUND && e.getPackageName().equals(top)
                && java.util.Objects.equals(activity,e.getClassName())) top=null;
        }
        return top;
    }
    private void tick(){
        if(!Settings.canDrawOverlays(this)||!allowed(this)){stopSelf();return;}
        boolean awake=getSystemService(PowerManager.class).isInteractive()&&!getSystemService(KeyguardManager.class).isKeyguardLocked();
        String next=null;
        if(awake) next=foreground(System.currentTimeMillis());
        else cursor=0;
        boolean settings=getPackageName().equals(next);
        account(settings?null:next);
        dial.setVisibility(awake&&!settings?View.VISIBLE:View.GONE);
        if(awake) display();
        handler.postDelayed(this::tick,awake?500:1500);
    }
    private void account(String next){
        long now=SystemClock.elapsedRealtime(); ZonedDateTime z=ZonedDateTime.now();
        boolean changed=!java.util.Objects.equals(next,meter.app);
        meter.update(next,now,z.toLocalDate().toString(),Duration.between(z.toLocalDate().atStartOfDay(z.getZone()),z).toMillis());
        if(changed){
            dial.label=next==null?"已暂停":MainActivity.name(this,next);
        }
        if(changed || now-lastSave>=15000) save();
    }
    private void save(){
        SharedPreferences.Editor edit=data.edit().clear().putString("day",meter.day);
        meter.totals.forEach((k,v)->edit.putLong(k,v));
        meter.counts.forEach((k,v)->edit.putLong("count:"+k,v));
        meter.longest.forEach((k,v)->edit.putLong("max:"+k,v));
        edit.apply(); lastSave=SystemClock.elapsedRealtime();
    }
    private void display(){
        dial.transparency=ui.getInt("transparency",Dial.DEFAULT_TRANSPARENCY);
        dial.seconds=ui.getBoolean("seconds",true);
        dial.details=ui.getBoolean("details",false);
        dial.elapsed=meter.session;
        dial.total=meter.total();
        dial.count=meter.counts.getOrDefault(meter.app,0L);
        dial.longest=meter.longest.getOrDefault(meter.app,0L);
        dial.share=meter.share(meter.app);
        dial.invalidate();
    }
    @Override public void onDestroy(){
        handler.removeCallbacksAndMessages(null);
        if(listening) unregisterReceiver(screen);
        if(attached){wm.removeView(dial);attached=false;}
        if(running){account(null);save();} running=false; super.onDestroy();
    }
}
