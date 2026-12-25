package dev.retro.clock;

import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.content.res.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.function.IntConsumer;

public class MainActivity extends Activity {
    private final Handler handler=new Handler(Looper.getMainLooper());
    private SharedPreferences prefs,usage;
    private LinearLayout root,page,nav;
    private ScrollView scroll;
    private Button check;
    private Updater updater;
    private Ui u;
    private int tab;
    private String selected;
    private boolean byCount,wasRunning;
    private Dashboard model;
    private Map<String,?> snapshot;
    private Dial preview;
    private final Map<String,String> names=new HashMap<>();

    static String name(Context c,String pkg){
        try {PackageManager pm=c.getPackageManager();return pm.getApplicationLabel(pm.getApplicationInfo(pkg,0)).toString();}
        catch(PackageManager.NameNotFoundException e){return pkg.substring(pkg.lastIndexOf('.')+1);}
    }
    private String label(String pkg){return names.computeIfAbsent(pkg,key->name(this,key));}
    private boolean night(){
        int mask=getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        return Dashboard.dark(prefs.getInt("theme",0),mask==Configuration.UI_MODE_NIGHT_YES);
    }
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        prefs=getSharedPreferences("ui",0);usage=getSharedPreferences("usage",0);
        setTheme(night()?android.R.style.Theme_Material_NoActionBar:android.R.style.Theme_Material_Light_NoActionBar);
        if(state!=null){tab=state.getInt("tab");selected=state.getString("selected");byCount=state.getBoolean("byCount");}
        else if(getIntent().getBooleanExtra("clock",false))tab=1;
        check=new Button(this);check.setAllCaps(false);check.setOnClickListener(v->updater.check(true));
        updater=new Updater(this,check);
        root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);
        root.setOnApplyWindowInsetsListener((v,i)->{
            v.setPadding(i.getSystemWindowInsetLeft(),i.getSystemWindowInsetTop(),i.getSystemWindowInsetRight(),i.getSystemWindowInsetBottom());return i;
        });
        scroll=new ScrollView(this);scroll.setVerticalScrollBarEnabled(false);
        page=new LinearLayout(this);page.setOrientation(LinearLayout.VERTICAL);scroll.addView(page);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        nav=new LinearLayout(this);nav.setGravity(Gravity.CENTER_VERTICAL);root.addView(nav,-1,-2);
        setContentView(root);
    }
    @Override protected void onSaveInstanceState(Bundle b){
        b.putInt("tab",tab);b.putBoolean("byCount",byCount);b.putString("selected",selected);super.onSaveInstanceState(b);
    }
    @Override protected void onNewIntent(Intent intent){
        super.onNewIntent(intent);setIntent(intent);if(intent.getBooleanExtra("clock",false))go(1);
    }
    @Override public void onBackPressed(){if(selected!=null||tab!=0)go(0);else super.onBackPressed();}
    @Override protected void onResume(){super.onResume();render(false);updater.resume();handler.postDelayed(this::tick,1000);}
    @Override protected void onPause(){handler.removeCallbacksAndMessages(null);updater.pause();super.onPause();}
    private void tick(){
        if(preview!=null)preview.invalidate();
        if(wasRunning!=ClockService.running || !model.meter.day.equals(ClockService.today()) ||
                (tab==0 && !snapshot.equals(usage.getAll())))render(false);
        handler.postDelayed(this::tick,1000);
    }
    private void go(int destination){tab=destination;selected=null;render(true);}
    private void theme(int mode){prefs.edit().putInt("theme",mode).apply();render(false);}
    private void render(boolean reset){
        int y=reset?0:scroll.getScrollY();
        u=new Ui(this,night());
        Window w=getWindow();w.setStatusBarColor(u.bg);w.setNavigationBarColor(u.bg);
        w.getDecorView().setSystemUiVisibility(u.dark?0:View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        root.setBackgroundColor(u.bg);page.setPadding(u.dp(21),u.dp(6),u.dp(21),u.dp(16));
        if(check.getParent()!=null)((ViewGroup)check.getParent()).removeView(check);
        page.removeAllViews();nav.removeAllViews();preview=null;
        snapshot=usage.getAll();model=new Dashboard(ClockService.today(),snapshot);wasRunning=ClockService.running;
        if(selected!=null&&!model.apps.contains(selected))selected=null;
        if(tab==1)clockPage();else if(tab==2)settingsPage();else if(selected!=null)appPage();else home();
        String[] tabs={"统计","悬浮钟","设置"};int[] icons={R.drawable.stats,R.drawable.display,R.drawable.sliders};
        GradientDrawable edge=u.round(u.line,0);nav.setBackground(edge);nav.setPadding(0,1,0,0);
        for(int i=0;i<3;i++){
            int pos=i,color=tab==i?u.accent:u.muted;
            LinearLayout item=u.stack();item.setGravity(Gravity.CENTER);item.setMinimumHeight(u.dp(68));item.setBackgroundColor(u.bg);
            item.addView(u.icon(icons[i],color),u.dp(22),u.dp(22));
            u.add(item,u.text(tabs[i],12,color,tab==i),-2,-2,0,4);
            item.setOnClickListener(v->go(pos));item.setSelected(tab==i);u.fill(nav,item);
        }
        scroll.post(()->scroll.scrollTo(0,y));
    }
    private LinearLayout title(String value){
        LinearLayout r=u.row(56);u.fill(r,u.text(value,25,u.ink,true));u.put(page,r,0);return r;
    }
    private TextView state(){
        TextView t=u.text(wasRunning?"●  计时中":"○  未开启",13,wasRunning?u.accent:u.muted,false);
        t.setMinimumHeight(u.dp(40));t.setOnClickListener(v->go(1));return t;
    }
    private void date(){
        LinearLayout row=u.row(36);String day=LocalDate.now().format(DateTimeFormatter.ofPattern("M 月 d 日　EEEE",Locale.CHINA));
        u.fill(row,u.text(day,13,u.muted,false));row.addView(state());u.put(page,row,0);
    }
    private void section(String s){u.put(page,u.text(s,14,u.accent,true),18);}
    private void note(String s){TextView t=u.text(s,13,u.muted,false);t.setLineSpacing(u.dp(3),1);u.put(page,t,11);}
    private void primary(String s,View.OnClickListener click){
        TextView t=u.text(s,16,u.bg,true);t.setGravity(Gravity.CENTER);t.setBackground(u.round(u.accent,15));
        t.setMinimumHeight(u.dp(52));t.setOnClickListener(click);u.put(page,t,18);
    }
    private void metrics(String[] numbers,String[] labels){
        LinearLayout r=u.row(84);r.setBackground(u.round(u.tile,17));
        for(int i=0;i<numbers.length;i++){
            if(i>0){View d=new View(this);d.setBackgroundColor(u.line);r.addView(d,1,u.dp(40));}
            LinearLayout box=u.stack();box.setGravity(Gravity.CENTER);
            TextView t=u.text(numbers[i],numbers[i].length()>5?15:19,u.ink,true);t.setGravity(Gravity.CENTER);
            u.add(box,t,-2,-2,0,0);u.add(box,u.text(labels[i],12,u.muted,false),-2,-2,0,3);u.fill(r,box);
        }
        u.put(page,r,14);
    }
    private void home(){
        LinearLayout header=title("使用统计");
        ImageView theme=u.icon(u.dark?R.drawable.sun:R.drawable.moon,u.ink);theme.setPadding(u.dp(10),u.dp(10),u.dp(10),u.dp(10));
        theme.setContentDescription(u.dark?"切换浅色":"切换深色");theme.setOnClickListener(v->theme(u.dark?1:2));
        u.add(header,theme,44,44,0,0);date();u.put(page,u.text("今日累计",14,u.muted,false),14);
        LinearLayout amount=u.row(76);amount.setGravity(Gravity.BOTTOM);
        long mins=model.total/60000;
        for(String str:new String[]{""+mins/60,"小时",""+mins%60,"分钟"}){
            boolean unit=!Character.isDigit(str.charAt(0));
            TextView t=u.text(str,unit?16:60,u.ink,!unit);
            if(unit)t.setPadding(u.dp(5),0,u.dp(12),u.dp(8));
            else {t.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP,getResources().getConfiguration().screenWidthDp<360?44:59);}
            amount.addView(t);
        }
        u.put(page,amount,0);
        long[] parts=model.segments();u.add(page,u.stripe(parts,u.colors),-1,15,0,14);
        LinearLayout legend=u.row(40);
        for(int i=0;i<parts.length;i++){
            String key=model.apps.get(i);boolean rest=i==3&&model.apps.size()>4;
            LinearLayout item=u.row(40);View dot=new View(this);dot.setBackground(u.round(u.colors[i],5));u.add(item,dot,9,9,0,0);
            TextView t=u.single(rest?"其他":label(key),13,u.ink,false);t.setPadding(u.dp(5),0,u.dp(4),0);u.fill(item,t);
            if(!rest)item.setOnClickListener(v->open(key));u.fill(legend,item);
        }
        if(parts.length>0)u.put(page,legend,3);
        metrics(new String[]{model.apps.size()+" 个",model.visits+" 次",compact(model.longest)},
                new String[]{"应用数量","使用次数","单次最长"});
        if(parts.length==0){
            note(wasRunning?"切换到其他应用后开始记录。返回这里即可查看今天的应用排行。":"开启悬浮钟后，将在这里显示今天的应用使用时长和次数。");
            primary(wasRunning?"查看悬浮钟":"设置并开启悬浮钟",v->go(1));return;
        }
        LinearLayout heading=u.row(48);u.fill(heading,u.text("应用排行",19,u.ink,true));
        TextView sort=u.text(byCount?"按次数  ":"按时长  ",13,u.muted,false);
        sort.setCompoundDrawablesWithIntrinsicBounds(null,null,u.icon(R.drawable.sort,u.muted).getDrawable(),null);
        sort.setMinimumHeight(u.dp(44));sort.setOnClickListener(v->{byCount=!byCount;render(false);});heading.addView(sort);u.put(page,heading,12);
        int index=0;
        for(String key:model.ranking(byCount)){
            if(index++>0)u.divider(page);
            LinearLayout row=u.row(66);row.setOnClickListener(v->open(key));u.add(row,appIcon(key),40,40,0,0);
            LinearLayout left=u.stack();left.setPadding(u.dp(12),0,u.dp(6),0);
            left.addView(u.single(label(key),16,u.ink,true));
            String time=Dashboard.duration(model.time(key)),count=model.count(key)+" 次";
            u.put(left,u.single(byCount?time:count+"使用",12,u.muted,false),3);u.fill(row,left);
            LinearLayout right=u.stack();right.setGravity(Gravity.END);
            u.add(right,u.single(byCount?count:time,14,u.ink,true),-2,-2,0,0);u.add(right,u.text(model.percent(key)+"%",12,u.muted,false),-2,-2,0,3);
            u.add(row,right,-2,-2,0,0);u.add(row,u.icon(R.drawable.next,u.muted),17,17,0,0);u.put(page,row,0);
        }
    }
    private String compact(long ms){return ms<60000?Dashboard.duration(ms):ms/60000+" 分";}
    private View appIcon(String pkg){
        ImageView v=new ImageView(this);
        try{v.setImageDrawable(getPackageManager().getApplicationIcon(pkg));}
        catch(PackageManager.NameNotFoundException ignored){ /* Fall back to an initial for hidden apps. */ }
        if(v.getDrawable()!=null)return v;
        String title=label(pkg);
        int color=u.colors[Math.min(3,Math.max(0,model.apps.indexOf(pkg)))];
        TextView fallback=u.text(title.isEmpty()?"?":title.substring(0,title.offsetByCodePoints(0,1)),18,u.dark?color:u.ink,true);
        fallback.setGravity(Gravity.CENTER);fallback.setBackground(u.round((color & 0xffffff)|0x30000000,12));return fallback;
    }
    private void open(String key){selected=key;render(true);}
    private void appPage(){
        String key=selected;int rank=model.apps.indexOf(key);long ms=model.time(key);
        LinearLayout back=u.row(56);back.addView(u.icon(R.drawable.back,u.ink));back.addView(u.text("  应用详情",22,u.ink,true));
        back.setOnClickListener(v->go(0));u.put(page,back,0);date();
        LinearLayout intro=u.row(104);u.add(intro,appIcon(key),56,56,0,0);
        LinearLayout name=u.stack();name.setPadding(u.dp(15),0,0,0);name.addView(u.single(label(key),15,u.muted,false));
        TextView duration=u.single(Dashboard.duration(ms),24,u.ink,true);u.add(name,duration,-1,46,0,1);u.fill(intro,name);u.put(page,intro,0);
        metrics(new String[]{model.count(key)+" 次",compact(model.max(key)),model.percent(key)+"%"},new String[]{"使用次数","单次最长","用时占比"});
        section("今日用时占比");LinearLayout card=u.card(page,8);pair(card,label(key),"其他应用  "+(100-model.percent(key))+"%",null);
        u.add(card,u.stripe(new long[]{ms,model.total-ms},new int[]{u.colors[Math.min(3,rank)],u.line}),-1,15,0,0);
        card.setPadding(u.dp(15),0,u.dp(15),u.dp(20));section("使用明细");card=u.card(page,8);
        pair(card,"应用排名","第 "+(rank+1)+" 名",null);
        pair(card,"平均每次",Dial.duration(model.average(key)),null);pair(card,"累计时长",Dial.duration(ms),null);
        pair(card,"全部应用合计",Dashboard.duration(model.total),null);note("仅统计悬浮钟开启期间的前台用时，锁屏时暂停。");
    }
    private LinearLayout field(LinearLayout group,String label){
        if(group.getChildCount()>0)u.divider(group);
        LinearLayout row=u.row(53);u.fill(row,u.single(label,15,u.ink,false));u.put(group,row,0);return row;
    }
    private void pair(LinearLayout group,String title,String value,View.OnClickListener action){
        LinearLayout row=field(group,title);row.addView(u.text(value,13,u.muted,false));
        if(action!=null){u.add(row,u.icon(R.drawable.next,u.muted),17,17,0,0);row.setOnClickListener(action);}
    }
    private void options(LinearLayout group,String label,String[] choices,int selected,IntConsumer change){
        LinearLayout row=field(group,label),buttons=u.row(38);buttons.setBackground(u.round(u.line,19));buttons.setPadding(u.dp(3),0,u.dp(3),0);
        for(int i=0;i<choices.length;i++){
            int index=i;boolean chosen=i==selected;
            TextView button=u.text(choices[i],13,chosen?u.accent:u.muted,chosen);
            int pad=u.dp(getResources().getConfiguration().screenWidthDp<360?6:10);
            button.setPadding(pad,0,pad,0);button.setGravity(Gravity.CENTER);button.setSelected(chosen);
            if(chosen)button.setBackground(u.round(u.bg,17));button.setOnClickListener(v->change.accept(index));
            u.add(buttons,button,-2,34,0,0);
        }
        row.addView(buttons);
    }
    private void toggle(LinearLayout group,String label,boolean value,CompoundButton.OnCheckedChangeListener change){
        LinearLayout row=field(group,label);Switch b=new Switch(this);b.setContentDescription(label);b.setChecked(value);
        int[][] states={{android.R.attr.state_checked},{}};
        b.setTrackTintList(new ColorStateList(states,new int[]{u.accent,u.muted}));b.setThumbTintList(ColorStateList.valueOf(u.bg));
        b.setOnCheckedChangeListener(change);row.addView(b);row.setOnClickListener(v->b.toggle());
    }
    private void mode(boolean details){prefs.edit().putBoolean("details",details).apply();render(false);}
    private void clockPage(){
        title("悬浮钟").addView(state());
        preview=new Dial(this);preview.label="表盘预览";preview.setAlpha(Dial.WINDOW_ALPHA);
        preview.elapsed=1396000;preview.total=5160000;preview.count=12;preview.longest=1920000;preview.share=42;
        preview.transparency=prefs.getInt("transparency",Dial.DEFAULT_TRANSPARENCY);
        preview.details=prefs.getBoolean("details",false);preview.seconds=prefs.getBoolean("seconds",true);
        preview.setOnClickListener(v->mode(!preview.details));preview.setContentDescription("切换表盘预览");
        FrameLayout sample=new FrameLayout(this);
        GradientDrawable backdrop=new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xff739eb8,0xffe3af8a,0xff566482,0xff243744});
        backdrop.setCornerRadius(u.dp(20));sample.setBackground(backdrop);
        int width=Math.min(270,Math.max(156,getResources().getConfiguration().screenWidthDp-78));
        sample.addView(preview,new FrameLayout.LayoutParams(u.dp(width),u.dp(width*126/212),Gravity.CENTER));
        u.add(page,sample,-1,222,0,12);
        LinearLayout group=u.card(page,16);
        TextView opacity=u.text(preview.transparency+"%",15,u.accent,true);field(group,"背景透明度").addView(opacity);
        SeekBar slider=new SeekBar(this);slider.setContentDescription("背景透明度");slider.setMin(10);slider.setMax(100);
        slider.setProgress(preview.transparency);slider.setProgressTintList(ColorStateList.valueOf(u.accent));
        slider.setThumbTintList(ColorStateList.valueOf(u.accent));slider.setProgressBackgroundTintList(ColorStateList.valueOf(u.line));
        slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(SeekBar b,int value,boolean user){
                if(!user||preview==null)return;
                preview.transparency=value;preview.invalidate();opacity.setText(value+"%");
                prefs.edit().putInt("transparency",value).apply();
            }
            public void onStartTrackingTouch(SeekBar b){}
            public void onStopTrackingTouch(SeekBar b){}
        });
        u.add(group,slider,-1,40,0,0);
        section("显示内容");group=u.card(page,8);
        options(group,"表盘模式",new String[]{"计时","统计"},preview.details?1:0,v->mode(v==1));
        toggle(group,"显示时钟秒数",preview.seconds,(button,on)->{
            prefs.edit().putBoolean("seconds",on).apply();preview.seconds=on;preview.invalidate();
        });
        note("拖动悬浮钟调整位置，轻触切换计时与统计，长按返回此页。预览使用示例数据。");
        String action=wasRunning?"停止计时":!Settings.canDrawOverlays(this)?"允许悬浮窗":!ClockService.allowed(this)?"允许使用情况访问":"开启悬浮钟";
        primary(action,v->startOrStop());
    }
    private void settingsPage(){
        title("设置");section("外观");
        options(u.card(page,8),"主题",new String[]{"跟随系统","浅色","深色"},prefs.getInt("theme",0),this::theme);
        section("系统权限");LinearLayout group=u.card(page,8);
        pair(group,"悬浮窗",Settings.canDrawOverlays(this)?"已允许":"去设置",v->settings(Settings.ACTION_MANAGE_OVERLAY_PERMISSION));
        pair(group,"使用情况访问",ClockService.allowed(this)?"已允许":"去设置",v->settings(Settings.ACTION_USAGE_ACCESS_SETTINGS));
        pair(group,"通知",getSystemService(NotificationManager.class).areNotificationsEnabled()?"已允许":"去设置",v->{
            try{startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,getPackageName()));}
            catch(ActivityNotFoundException e){settings(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);}
        });
        section("数据与隐私");group=u.card(page,8);pair(group,"统计范围","仅当天",null);
        pair(group,"计时规则","",v->new AlertDialog.Builder(this).setTitle("计时规则")
                .setMessage("仅在悬浮钟开启、屏幕点亮并解锁时统计。切换应用或锁屏后，本次计时重新开始。每日零点重置当日统计，使用记录只保存在本机。")
                .setPositiveButton("知道了",null).show());
        section("版本更新");group=u.card(page,8);toggle(group,"自动检查更新",updater.enabled(),(b,on)->updater.enable(on));
        u.divider(group);check.setTextSize(15);check.setTextColor(u.accent);check.setBackgroundColor(Color.TRANSPARENT);u.put(group,check,0);
        note("开启后，打开应用时每天检查一次 GitHub 正式版。统计数据仅保存在本机。");
    }
    private void startOrStop(){
        if(ClockService.running){stopService(new Intent(this,ClockService.class));return;}
        if(!Settings.canDrawOverlays(this)){settings(Settings.ACTION_MANAGE_OVERLAY_PERMISSION);return;}
        if(!ClockService.allowed(this)){settings(Settings.ACTION_USAGE_ACCESS_SETTINGS);return;}
        if(Build.VERSION.SDK_INT>=33 && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED
            && !getPreferences(0).getBoolean("asked",false)){
            getPreferences(0).edit().putBoolean("asked",true).apply();requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS},1);
        }else launch();
    }
    private void launch(){startForegroundService(new Intent(this,ClockService.class));moveTaskToBack(true);}
    @Override public void onRequestPermissionsResult(int code,String[] perms,int[] result){super.onRequestPermissionsResult(code,perms,result);if(code==1)launch();}
    private void settings(String action){
        try{startActivity(new Intent(action,Uri.parse("package:"+getPackageName())));}
        catch(ActivityNotFoundException ex){try{startActivity(new Intent(action));}catch(ActivityNotFoundException e){Toast.makeText(this,"请在系统设置中搜索相应权限",Toast.LENGTH_LONG).show();}}
    }
}
