package dev.retro.clock;

import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import java.util.*;

public class MainActivity extends Activity {
    private final Handler h=new Handler(Looper.getMainLooper());
    private LinearLayout page;
    private Button overlay,usage,start;
    private TextView stats,hint;
    private Dial preview;
    private Updater updater;
    private static final int ORANGE=0xffff8857, LIGHT=0xfff5f2e9, MUTED=0xffb4bcbc;
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    static String name(Context c,String pkg){
        try {PackageManager pm=c.getPackageManager();return pm.getApplicationLabel(pm.getApplicationInfo(pkg,0)).toString();}
        catch(PackageManager.NameNotFoundException e){return pkg.substring(pkg.lastIndexOf('.')+1);}
    }
    private void add(View v,int w,int height,int top){
        LinearLayout.LayoutParams l=new LinearLayout.LayoutParams(w,height);l.topMargin=dp(top);l.gravity=Gravity.CENTER_HORIZONTAL;page.addView(v,l);
    }
    private TextView line(String s,int size,int color,int margin){
        TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);t.setLineSpacing(dp(3),1);add(t,-1,-2,margin);return t;
    }
    private Button button(boolean primary,View.OnClickListener action){
        Button b=new Button(this);b.setTextSize(15);b.setTextColor(primary?0xff171a1b:LIGHT);
        GradientDrawable bg=new GradientDrawable();bg.setColor(primary?ORANGE:0xff2b3033);bg.setCornerRadius(dp(12));
        b.setBackground(bg);b.setOnClickListener(action);add(b,-1,dp(52),10);return b;
    }
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        ScrollView scroll=new ScrollView(this);scroll.setBackgroundColor(0xff15191b);
        scroll.setOnApplyWindowInsetsListener((v,i)->{v.setPadding(i.getSystemWindowInsetLeft(),i.getSystemWindowInsetTop(),i.getSystemWindowInsetRight(),i.getSystemWindowInsetBottom());return i;});
        page=new LinearLayout(this);page.setOrientation(LinearLayout.VERTICAL);page.setPadding(dp(24),dp(20),dp(24),dp(32));
        scroll.addView(page);setContentView(scroll);
        line("T I C K   /   0 2     •     DIGITAL",12,ORANGE,0);
        line("刻度悬浮钟",28,LIGHT,5).setTypeface(Typeface.DEFAULT_BOLD);
        preview=new Dial(this);preview.label="表盘预览";
        FrameLayout sample=new FrameLayout(this);
        GradientDrawable backdrop=new GradientDrawable(GradientDrawable.Orientation.TL_BR,
            new int[]{0xffa1c6df,0xffbf8862,0xff375672,0xff142e41});
        backdrop.setCornerRadius(dp(14)); sample.setBackground(backdrop);
        preview.setAlpha(Dial.WINDOW_ALPHA);
        sample.addView(preview,new FrameLayout.LayoutParams(dp(265),dp(158),Gravity.CENTER));
        add(sample,-1,dp(186),20);
        preview.elapsed=1396000; preview.total=4962000; preview.count=6;
        preview.longest=1845000; preview.share=38;
        preview.setOnClickListener(v->{preview.details=!preview.details;preview.invalidate();});
        SharedPreferences ui=getSharedPreferences("ui",0);
        preview.transparency=ui.getInt("transparency",Dial.DEFAULT_TRANSPARENCY);
        TextView opacity=line("背景透明度  "+preview.transparency+"%",14,LIGHT,16);
        SeekBar slider=new SeekBar(this);
        slider.setMin(10);slider.setMax(100);slider.setProgress(preview.transparency);
        slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(SeekBar b,int value,boolean user){
                preview.transparency=value; preview.invalidate();
                opacity.setText("背景透明度  "+value+"%");
                ui.edit().putInt("transparency",value).apply();
            }
            public void onStartTrackingTouch(SeekBar b){}
            public void onStopTrackingTouch(SeekBar b){}
        });
        add(slider,-1,dp(40),2);
        hint=line("",13,MUTED,14);hint.setGravity(Gravity.CENTER);
        line("权限设置",16,LIGHT,22);
        line("允许在其他应用上显示表盘，并通过使用情况访问权限识别当前应用。计时记录仅保存在本机，联网仅用于检查和下载更新。",13,MUTED,6);
        overlay=button(false,v->settings(Settings.ACTION_MANAGE_OVERLAY_PERMISSION));
        usage=button(false,v->settings(Settings.ACTION_USAGE_ACCESS_SETTINGS));
        start=button(true,v->{
            if(ClockService.running){stopService(new Intent(this,ClockService.class));h.postDelayed(this::refresh,200);return;}
            if(!Settings.canDrawOverlays(this)){settings(Settings.ACTION_MANAGE_OVERLAY_PERMISSION);return;}
            if(!ClockService.allowed(this)){settings(Settings.ACTION_USAGE_ACCESS_SETTINGS);return;}
            if(Build.VERSION.SDK_INT>=33 && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED
                && !getPreferences(0).getBoolean("asked",false)){
                getPreferences(0).edit().putBoolean("asked",true).apply();requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS},1);
            }else launch();
        });
        line("版本更新",16,LIGHT,22);
        Button check=button(false,v->updater.check(true));
        updater=new Updater(this,check);
        CheckBox automatic=new CheckBox(this);
        automatic.setText("打开应用时自动检查更新（每天一次）");
        automatic.setTextColor(MUTED);automatic.setChecked(updater.enabled());
        automatic.setOnCheckedChangeListener((v,enabled)->updater.enable(enabled));
        add(automatic,-1,-2,4);
        line("今日用时",17,LIGHT,26);stats=line("",15,MUTED,10);
        line("仅统计悬浮钟开启期间的前台使用时间。切换应用或锁屏后，本次计时重新开始。次数按今日使用段统计，跨午夜分段。升级前仅保留原有时长。",12,MUTED,15);
    }
    private void launch(){startForegroundService(new Intent(this,ClockService.class));moveTaskToBack(true);}
    @Override public void onRequestPermissionsResult(int code,String[] perms,int[] result){super.onRequestPermissionsResult(code,perms,result);if(code==1)launch();}
    private void settings(String action){
        try{startActivity(new Intent(action,Uri.parse("package:"+getPackageName())));}
        catch(ActivityNotFoundException ex){try{startActivity(new Intent(action));}catch(ActivityNotFoundException e){Toast.makeText(this,"请在系统设置中搜索相应权限",Toast.LENGTH_LONG).show();}}
    }
    private void refresh(){
        boolean a=Settings.canDrawOverlays(this),b=ClockService.allowed(this);
        overlay.setText("01    悬浮窗权限                 "+(a?"已允许  ✓":"去设置  →"));
        usage.setText("02    使用情况访问             "+(b?"已允许  ✓":"去设置  →"));
        start.setText(ClockService.running?"停止悬浮钟":a&&b?"开启悬浮钟":"继续授权");
        hint.setText(ClockService.running?"运行中 · 离开此页后显示悬浮钟":"拖动移位   /   单击切换统计   /   长按打开设置");
        preview.invalidate();
        SharedPreferences data=getSharedPreferences("usage",0);
        Meter record=new Meter(ClockService.today(),0);
        record.restore(data.getAll());
        ArrayList<String> keys=new ArrayList<>(record.totals.keySet());
        keys.removeIf(k->record.totals.get(k)==0);
        keys.sort((x,y)->Long.compare(record.totals.get(y),record.totals.get(x)));
        StringBuilder s=new StringBuilder("合计  ").append(Dial.duration(record.sum())).append("    ").append(keys.size()).append(" 个应用");
        for(String k:keys){
            s.append("\n\n").append(name(this,k)).append("    ").append(Dial.duration(record.totals.get(k)))
                .append("    ").append(record.share(k)).append("%");
            if(record.counts.containsKey(k)) s.append("\n").append(record.counts.get(k)).append(" 次    单次最长  ")
                .append(Dial.duration(record.longest.getOrDefault(k,0L)));
        }
        stats.setText(keys.isEmpty()?"尚无记录，开启悬浮钟后开始统计。":s.toString());
        h.removeCallbacksAndMessages(null);h.postDelayed(this::refresh,1000);
    }
    @Override protected void onResume(){super.onResume();refresh();updater.resume();}
    @Override protected void onPause(){updater.pause();h.removeCallbacksAndMessages(null);super.onPause();}
}
