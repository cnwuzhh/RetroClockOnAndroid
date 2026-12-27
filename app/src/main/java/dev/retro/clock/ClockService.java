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
    static final String HIDE="dev.retro.clock.HIDE", SHOW="dev.retro.clock.SHOW";
    private OverlayPolicy policy;
    private AlertDialog menu;
    private String lastNotice;
    private boolean lastPause;
    private static long startedElapsed;
    static String uptime(){
        return running?Dial.duration(Math.max(0,SystemClock.elapsedRealtime()-startedElapsed)):"00:00:00";
    }
    private final Handler handler=new Handler(Looper.getMainLooper());
    private WindowManager wm;
    private WindowManager.LayoutParams params;
    private Dial dial;
    private Meter meter;
    private SharedPreferences data,ui;
    private UsageStatsManager usage;
    private long cursor,lastSave;
    private String top,activity;
    private boolean attached, listening, stopping;
    private final Runnable poll=this::tick;
    private final Runnable bellState=()->{if(dial!=null)dial.updateBell();};
    private final BroadcastReceiver screen=new BroadcastReceiver(){
        @Override public void onReceive(Context context,Intent intent){
            handler.removeCallbacks(poll);
            if(Intent.ACTION_SCREEN_OFF.equals(intent.getAction())){
                if(!stopping)pauseTracking();
            }else{
                if(Intent.ACTION_USER_PRESENT.equals(intent.getAction()))policy.unlocked();
                tick();
            }
        }
    };
    static boolean allowed(Context c){
        return c.getSystemService(AppOpsManager.class).checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS,
            android.os.Process.myUid(),c.getPackageName())==AppOpsManager.MODE_ALLOWED;
    }
    static String today(){return LocalDate.now().toString();}
    @Override public IBinder onBind(Intent i){return null;}
    @Override public int onStartCommand(Intent intent,int flags,int id){
        String action=intent==null?null:intent.getAction();
        boolean automatic=intent==null||ClockRecovery.RESTORE.equals(action);
        if("stop".equals(action))return finishClock("通知栏手动停止");
        if(HIDE.equals(action)||SHOW.equals(action)){
            // Stale notification actions must never start a stopped session.
            if(!running||stopping||!ClockRecovery.requested(this)){
                stopSelf();return START_NOT_STICKY;
            }
            if(HIDE.equals(action))policy.choose(4);else policy.resume();
            tick();return stopping?START_NOT_STICKY:START_STICKY;
        }
        // A null intent is Android rebuilding a sticky service, not a new user start.
        if(automatic && (!ClockRecovery.requested(this)||
                (intent!=null && !ClockRecovery.enabled(this)))){
            if(running)return START_STICKY;
            stopSelf();return START_NOT_STICKY;
        }
        if(running)return START_STICKY;
        try {
            if(!ClockRecovery.permitted(this))return finishClock("缺少必要权限");
            stopping=false;
            startClock();
            ClockRecovery.started(this);
            tick();
            if(stopping)return START_NOT_STICKY;
            startedElapsed=SystemClock.elapsedRealtime();
            String source="手动开启";
            if(intent==null)source="系统重建服务";
            else if(automatic)source=Intent.ACTION_BOOT_COMPLETED.equals(intent.getStringExtra("source"))
                    ?"开机后恢复":"更新后恢复";
            RunDiagnostics.started(this,source,automatic);
            return START_STICKY;
        }catch(RuntimeException e){
            android.util.Log.e("Clock","Cannot start clock",e);
            if(!automatic)Toast.makeText(this,"无法启动，请检查悬浮窗和使用情况权限",Toast.LENGTH_LONG).show();
            return finishClock("启动失败："+e.getClass().getSimpleName());
        }
    }
    private int finishClock(String reason){
        RunDiagnostics.event(this,reason);
        stopping=true;
        handler.removeCallbacks(poll);
        BellService.stopPlayback();
        ClockRecovery.stopped(this);
        detach();
        stopForeground(STOP_FOREGROUND_REMOVE);
        stopSelf();
        return START_NOT_STICKY;
    }
    @Override public void onTaskRemoved(Intent rootIntent){
        // Swiping away the UI should not end the user's active session.
        if(running&&!stopping){
            save();RunDiagnostics.event(this,"移除最近任务，服务仍在运行");
        }
        super.onTaskRemoved(rootIntent);
    }
    private PendingIntent command(String action){
        return PendingIntent.getService(this,0,new Intent(this,ClockService.class).setAction(action),PendingIntent.FLAG_IMMUTABLE);
    }
    private void updateNotice(boolean avoiding,boolean locked){
        long pause=policy.pause();
        boolean manual=pause!=0;
        String detail=locked?"锁屏期间暂停计时":avoiding&&!policy.count()?"避让期间不计时":"后台统计中";
        String text=manual?OverlayPolicy.describe(pause)+" · "+detail:
                locked?detail:avoiding?"正在自动避让 · "+detail:"轻触切换计时 / 统计，长按打开快捷菜单";
        if(text.equals(lastNotice)&&manual==lastPause)return;
        PendingIntent open=PendingIntent.getActivity(this,0,new Intent(this,MainActivity.class)
            .putExtra("clock",true).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder notice=new Notification.Builder(this,"clock").setSmallIcon(R.drawable.status)
            .setContentTitle(manual||avoiding?"刻度悬浮钟 · 已暂停显示":"刻度悬浮钟 · 运行中").setContentText(text)
            .setContentIntent(open).setOngoing(true).setOnlyAlertOnce(true).setCategory(Notification.CATEGORY_SERVICE)
            .addAction(new Notification.Action.Builder(null,manual?"恢复显示":"暂停显示",command(manual?SHOW:HIDE)).build())
            .addAction(new Notification.Action.Builder(null,"完全停止",command("stop")).build());
        if(Build.VERSION.SDK_INT>=31)notice.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE);
        if(lastNotice==null)startForeground(1,notice.build());
        else getSystemService(NotificationManager.class).notify(1,notice.build());
        lastNotice=text;lastPause=manual;
    }
    private void startClock(){
        NotificationManager nm=getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel("clock","悬浮钟",NotificationManager.IMPORTANCE_LOW));
        policy=new OverlayPolicy(this);
        updateNotice(false,false);
        wm=getSystemService(WindowManager.class); usage=getSystemService(UsageStatsManager.class);
        ui=getSharedPreferences("ui",0); data=getSharedPreferences("usage",0);
        meter=new Meter(today(),SystemClock.elapsedRealtime());
        meter.restore(data.getAll());
        dial=new Dial(this); dial.details=ui.getBoolean("details",false);
        params=new WindowManager.LayoutParams(dp(212),dp(126),WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,PixelFormat.TRANSLUCENT);
        params.alpha=Dial.WINDOW_ALPHA;
        params.gravity=Gravity.TOP|Gravity.LEFT; params.x=ui.getInt("x",dp(12)); params.y=ui.getInt("y",dp(72));
        dial.setVisibility(View.GONE);
        // No window is registered until the current foreground app has been checked.
        gestures();running=true;
        BellService.observe(bellState);
        IntentFilter filter=new IntentFilter(Intent.ACTION_SCREEN_OFF);
        filter.addAction(Intent.ACTION_SCREEN_ON); filter.addAction(Intent.ACTION_USER_PRESENT);
        registerReceiver(screen,filter); listening=true;
    }
    private int dp(int v){return Math.round(v*getResources().getDisplayMetrics().density);}
    private void clamp(){
        Configuration c=getResources().getConfiguration();
        params.x=Math.max(0,Math.min(params.x,dp(c.screenWidthDp)-params.width));
        params.y=Math.max(0,Math.min(params.y,dp(c.screenHeightDp)-params.height));
        if(attached) wm.updateViewLayout(dial,params);
    }
    @Override public void onConfigurationChanged(Configuration c){super.onConfigurationChanged(c); if(attached)clamp();}
    private void detach(){
        if(menu!=null){menu.dismiss();menu=null;}
        if(!attached)return;
        attached=false;
        dial.setVisibility(View.GONE);
        wm.removeViewImmediate(dial);
    }
    private void attach(){
        if(attached)return;
        clamp();dial.setVisibility(View.VISIBLE);
        wm.addView(dial,params);attached=true;
    }
    private void openSettings(){
        startActivity(new Intent(this,MainActivity.class).putExtra("clock",true)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP));
    }
    private void quickMenu(){
        if(menu!=null||!attached)return;
        String[] choices=java.util.Arrays.copyOf(OverlayPolicy.CHOICES,OverlayPolicy.CHOICES.length+2);
        choices[choices.length-2]="完全停止";choices[choices.length-1]="打开悬浮钟设置";
        boolean night=Dashboard.dark(ui.getInt("theme",0),(getResources().getConfiguration().uiMode&Configuration.UI_MODE_NIGHT_MASK)==Configuration.UI_MODE_NIGHT_YES);
        menu=new AlertDialog.Builder(this,night?android.R.style.Theme_Material_Dialog_Alert:android.R.style.Theme_Material_Light_Dialog_Alert)
            .setTitle("刻度悬浮钟").setItems(choices,(d,i)->{
                d.dismiss();
                if(i<OverlayPolicy.CHOICES.length){policy.choose(i);tick();}
                else if(i==choices.length-2)finishClock("快捷菜单手动停止");
                else openSettings();
            }).setNegativeButton("取消",null).create();
        menu.getWindow().setType(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY);
        menu.setOnDismissListener(d->{if(menu==d)menu=null;});
        try{menu.show();}
        catch(WindowManager.BadTokenException | SecurityException denied){menu=null;openSettings();}
    }
    private void gestures(){
        dial.setOnClickListener(v->{dial.details=!dial.details; ui.edit().putBoolean("details",dial.details).apply(); display();});
        dial.setOnLongClickListener(v->{quickMenu();return true;});
        dial.avoid.setOnClickListener(v->{
            if(stopping||!attached||!ClockRecovery.requested(this))return;
            policy.pauseMinutes(Dial.QUICK_MINUTES);
            tick();
        });
        dial.bell.setOnClickListener(v->{if(attached&&!stopping)BellService.toggle(v);});
        // All targets can drag the overlay. A drag must never trigger either click.
        View.OnTouchListener move=new View.OnTouchListener(){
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
        };
        dial.setMotionEventSplittingEnabled(false);
        dial.setOnTouchListener(move);
        dial.avoid.setOnTouchListener(move);
        dial.bell.setOnTouchListener(move);
    }
    // Re-read a short overlap for delayed event delivery. A pause for the old activity
    // must not clear a newer activity that has already resumed.
    private String foreground(long now){
        if(cursor==0||cursor>now){cursor=now-3600000; top=null;}
        UsageEvents events=usage.queryEvents(cursor-1500,now);
        cursor=now;
        UsageEvents.Event e=new UsageEvents.Event();
        while(events!=null && events.getNextEvent(e)){
            if(e.getEventType()==UsageEvents.Event.MOVE_TO_FOREGROUND){top=e.getPackageName();activity=e.getClassName();}
            else if(e.getEventType()==UsageEvents.Event.MOVE_TO_BACKGROUND && e.getPackageName().equals(top)
                && java.util.Objects.equals(activity,e.getClassName())) top=null;
        }
        return top;
    }
    private void pauseTracking(){
        cursor=0;
        detach();
        account(null);
        updateNotice(false,true);
    }
    private void tick(){
        if(stopping||!running)return;
        handler.removeCallbacks(poll);
        if(!ClockRecovery.permitted(this)){finishClock("悬浮窗或使用情况权限被撤销");return;}
        if(!getSystemService(PowerManager.class).isInteractive()){
            // SCREEN_ON and USER_PRESENT wake the loop; no wake lock or sleeping poll.
            pauseTracking();return;
        }
        if(getSystemService(KeyguardManager.class).isKeyguardLocked()){
            pauseTracking();handler.postDelayed(poll,3000);return;
        }
        String next;
        try {next=foreground(System.currentTimeMillis());}
        catch(SecurityException denied){finishClock("系统拒绝访问使用情况");return;}
        applyForeground(next);
        if(!stopping)handler.postDelayed(poll,500);
    }
    private void applyForeground(String next){
        boolean settings=getPackageName().equals(next);
        boolean avoiding=policy.avoids(next);
        boolean hide=settings||avoiding||policy.pause()!=0;
        if(hide)detach();
        // Manual display pauses never stop counting. The user's opt-out for listed
        // apps still takes effect if a manual pause overlaps automatic avoidance.
        account(settings||(avoiding&&!policy.count())?null:next);
        if(!hide){
            display();
            try{attach();}
            catch(WindowManager.BadTokenException | SecurityException e){
                finishClock("系统拒绝显示悬浮窗");return;
            }
        }
        updateNotice(avoiding,false);
    }
    private void account(String next){
        long now=SystemClock.elapsedRealtime(); ZonedDateTime z=ZonedDateTime.now();
        boolean changed=!java.util.Objects.equals(next,meter.app);
        meter.update(next,now,z.toLocalDate().toString(),Duration.between(z.toLocalDate().atStartOfDay(z.getZone()),z).toMillis());
        if(changed){
            dial.label=next==null?"已暂停":MainActivity.name(this,next);
        }
        if(changed || (next!=null && now-lastSave>=15000)) save();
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
        dial.updateBell();
    }
    @Override public void onDestroy(){
        BellService.unobserve(bellState);
        handler.removeCallbacksAndMessages(null);
        if(listening) unregisterReceiver(screen);
        detach();
        if(running){
            account(null);save();
            if(!stopping&&ClockRecovery.requested(this))RunDiagnostics.event(this,"服务销毁，未收到手动停止");
        }
        running=false;super.onDestroy();
    }
}
