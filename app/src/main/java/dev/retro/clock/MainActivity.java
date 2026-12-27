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
    private BellPage bellPage;
    private static final int BELL=3;
    private ScrollView scroll;
    private Button check;
    private Updater updater;
    private Ui u;
    private int tab=BELL;
    private StillnessView stillness;
    private final Runnable updateImpression=this::showImpression;
    private String selected;
    private boolean byCount,wasRunning,health,avoidance;
    private OverlayPolicy overlay;
    private long lastPause;
    private TextView uptime;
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
        overlay=new OverlayPolicy(this);
        prefs=getSharedPreferences("ui",0);usage=getSharedPreferences("usage",0);
        try { ClockRecovery.respectSystemStop(this); }
        catch(RuntimeException e){android.util.Log.w("Clock","Exit history unavailable",e);}
        setTheme(night()?android.R.style.Theme_Material_NoActionBar:android.R.style.Theme_Material_Light_NoActionBar);
        if(state!=null){avoidance=state.getBoolean("avoidance");health=state.getBoolean("health");tab=state.getInt("tab");selected=state.getString("selected");byCount=state.getBoolean("byCount");}
        else if(getIntent().getBooleanExtra("bell",false))tab=BELL;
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
        FrameLayout content=new FrameLayout(this);
        content.addView(root,-1,-1);
        stillness=new StillnessView(this);content.addView(stillness,-1,-1);
        setContentView(content);
    }
    @Override protected void onSaveInstanceState(Bundle b){
        b.putBoolean("avoidance",avoidance);b.putBoolean("health",health);b.putInt("tab",tab);b.putBoolean("byCount",byCount);b.putString("selected",selected);super.onSaveInstanceState(b);
    }
    @Override protected void onNewIntent(Intent intent){
        super.onNewIntent(intent);setIntent(intent);if(intent.getBooleanExtra("bell",false))go(BELL);else if(intent.getBooleanExtra("clock",false))go(1);
        else if(Intent.ACTION_MAIN.equals(intent.getAction()))go(BELL);
    }
    private void showImpression(){
        Impression choice=BellService.impression();
        if(choice!=null&&bellPage!=null&&choice.scene==bellPage.sceneIndex()){
            stillness.show(choice,bellPage.backdrop());
        }else stillness.clear();
    }
    @Override public void onBackPressed(){
        if(stillness.getVisibility()==View.VISIBLE){BellService.dismissImpression();stillness.clear();}
        else if(health||avoidance)go(tab);
        else if(selected!=null)go(0);
        else if(tab!=BELL)go(BELL);
        else super.onBackPressed();
    }
    @Override protected void onResume(){
        super.onResume();BellService.observe(updateImpression);render(false);
        updater.resume();handler.postDelayed(this::tick,1000);
    }
    @Override protected void onPause(){
        BellService.unobserve(updateImpression);stillness.clear();
        handler.removeCallbacksAndMessages(null);updater.pause();super.onPause();
    }
    private void tick(){
        if(preview!=null)preview.updateBell();
        if(uptime!=null&&ClockService.running)uptime.setText(ClockService.uptime());
        if(tab!=BELL && (lastPause!=overlay.pause() || wasRunning!=ClockService.running || !model.meter.day.equals(ClockService.today()) ||
                (tab==0 && !snapshot.equals(usage.getAll()))))render(false);
        handler.postDelayed(this::tick,1000);
    }
    private void go(int destination){health=false;avoidance=false;tab=destination;selected=null;render(true);}
    private void theme(int mode){prefs.edit().putInt("theme",mode).apply();render(false);}
    private void render(boolean reset){
        int y=reset?0:scroll.getScrollY();
        u=new Ui(this,night());
        if(bellPage!=null){root.removeView(bellPage);bellPage=null;}
        scroll.setVisibility(tab==BELL?View.GONE:View.VISIBLE);
        if(tab==BELL){
            bellPage=new BellPage(this,u,()->render(false));
            root.addView(bellPage,0,new LinearLayout.LayoutParams(-1,0,1));
        }
        int background=tab==BELL?bellPage.bg:u.bg;
        int highlight=tab==BELL?bellPage.accent:u.accent;
        int secondary=tab==BELL?bellPage.soft:u.muted;
        boolean dark=tab==BELL?background!=0xffeef7ff:u.dark;
        Window w=getWindow();w.setStatusBarColor(background);w.setNavigationBarColor(background);
        w.getDecorView().setSystemUiVisibility(dark?0:View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        root.setBackgroundColor(background);
        int side=(health||avoidance)?Math.max(21,(getResources().getConfiguration().screenWidthDp-620)/2):21;
        page.setPadding(u.dp(side),u.dp(6),u.dp(side),u.dp(16));
        if(check.getParent()!=null)((ViewGroup)check.getParent()).removeView(check);
        page.removeAllViews();nav.removeAllViews();preview=null;uptime=null;
        lastPause=overlay.pause();
        snapshot=usage.getAll();model=new Dashboard(ClockService.today(),snapshot);wasRunning=ClockService.running;
        if(selected!=null&&!model.apps.contains(selected))selected=null;
        if(avoidance)avoidancePage();else if(health)healthPage();else if(tab==1)clockPage();else if(tab==2)settingsPage();else if(selected!=null)appPage();else if(tab==0)home();
        String[] tabs={"静心","统计","悬浮钟","设置"};
        int[] icons={R.drawable.bowl,R.drawable.stats,R.drawable.display,R.drawable.sliders};
        int[] destinations={BELL,0,1,2};
        GradientDrawable edge=u.round(tab==BELL?background:u.line,0);nav.setBackground(edge);nav.setPadding(0,1,0,0);
        for(int i=0;i<tabs.length;i++){
            int pos=destinations[i],color=tab==pos?highlight:secondary;
            LinearLayout item=u.stack();item.setGravity(Gravity.CENTER);item.setMinimumHeight(u.dp(68));item.setBackgroundColor(background);
            item.addView(u.icon(icons[i],color),u.dp(22),u.dp(22));
            u.add(item,u.text(tabs[i],12,color,tab==pos),-2,-2,0,4);
            item.setOnClickListener(v->go(pos));item.setSelected(tab==pos);u.fill(nav,item);
        }
        showImpression();
        scroll.post(()->scroll.scrollTo(0,y));
    }
    private LinearLayout title(String value){
        LinearLayout r=u.row(56);u.fill(r,u.text(value,25,u.ink,true));u.put(page,r,0);return r;
    }
    private TextView state(){
        TextView t=u.text(wasRunning?(lastPause!=0?"●  已暂停显示":"●  计时中"):"○  未开启",13,wasRunning?u.accent:u.muted,false);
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
        preview.updateBell();
        preview.bell.setOnClickListener(BellService::toggle);
        preview.avoid.setContentDescription("预览：避让 10 分钟");
        preview.avoid.setOnClickListener(v->Toast.makeText(this,"预览模式：在实际悬浮钟上轻触可避让 10 分钟",Toast.LENGTH_SHORT).show());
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
        note("右上角避让 10 分钟，右下角轻触敲钟、再触淡停。拖动移位，轻触空白处切换统计，长按表盘直达静心首页。预览数据仅供示意。");
        group=u.card(page,10);
        if(wasRunning)pauseRow(group);
        avoidanceRow(group);
        String action=wasRunning?"完全停止":!Settings.canDrawOverlays(this)?"允许悬浮窗":!ClockService.allowed(this)?"允许使用情况访问":"开启悬浮钟";
        primary(action,v->startOrStop());
        if(!wasRunning&&ClockRecovery.requested(this)){
            note("上次运行已中断。重新开启可继续统计，或取消等待恢复。");
            pair(u.card(page,8),"取消等待恢复","",v->stopClock());
        }
        pair(u.card(page,12),"运行保障","查看",v->showHealth());
    }
    private void settingsPage(){
        title("设置");section("外观");
        options(u.card(page,8),"主题",new String[]{"跟随系统","浅色","深色"},prefs.getInt("theme",0),this::theme);
        section("权限与后台");
        LinearLayout group=u.card(page,8);
        avoidanceRow(group);
        pair(group,"运行保障",wasRunning?"运行中":"检查设置",v->showHealth());
        permissions(group);
        section("数据与隐私");group=u.card(page,8);pair(group,"统计范围","仅当天",null);
        pair(group,"计时规则","",v->new AlertDialog.Builder(this).setTitle("计时规则")
                .setMessage("仅在悬浮钟开启、屏幕点亮并解锁时统计。切换应用或锁屏后，本次计时重新开始。每日零点重置当日统计，使用记录只保存在本机。")
                .setPositiveButton("知道了",null).show());
        section("版本更新");group=u.card(page,8);toggle(group,"自动检查更新",updater.enabled(),(b,on)->updater.enable(on));
        u.divider(group);check.setTextSize(15);check.setTextColor(u.accent);check.setBackgroundColor(Color.TRANSPARENT);u.put(group,check,0);
        note("开启后，打开应用时每天检查一次 GitHub 正式版。统计数据仅保存在本机。");
    }
    private void pauseRow(LinearLayout group){
        if(lastPause!=0){
            pair(group,"恢复显示",OverlayPolicy.describe(lastPause),v->{
                overlay.resume();render(false);
                Toast.makeText(this,"已取消暂停，自动避让仍然有效",Toast.LENGTH_SHORT).show();
            });
        }else pair(group,"暂停显示","选择时长",v->new AlertDialog.Builder(this,
                u.dark?android.R.style.Theme_Material_Dialog_Alert:android.R.style.Theme_Material_Light_Dialog_Alert)
            .setTitle("暂停显示，继续计时").setItems(OverlayPolicy.CHOICES,(d,i)->{
                if(ClockService.running&&ClockRecovery.requested(this))overlay.choose(i);
                render(false);
            }).setNegativeButton("取消",null).show());
    }
    private void avoidanceRow(LinearLayout group){
        String status=!overlay.enabled()?"已关闭":overlay.packages().isEmpty()?"选择应用":overlay.packages().size()+" 个应用";
        pair(group,"悬浮窗避让",status,v->{avoidance=true;render(true);});
    }
    private void avoidancePage(){
        LinearLayout back=u.row(54);back.addView(u.icon(R.drawable.back,u.ink));
        back.addView(u.text("  悬浮窗避让",22,u.ink,true));back.setOnClickListener(v->go(tab));u.put(page,back,0);
        if(wasRunning){
            section("手动控制");pauseRow(u.card(page,8));
            note("暂停期间继续统计。可通过通知栏或悬浮钟页面恢复。恢复不会覆盖下方的自动避让规则。");
        }
        section("避让规则");LinearLayout group=u.card(page,8);
        toggle(group,"自动避让",overlay.enabled(),(b,on)->prefs.edit().putBoolean(OverlayPolicy.AUTO,on).apply());
        toggle(group,"避让期间继续统计",overlay.count(),(b,on)->prefs.edit().putBoolean(OverlayPolicy.COUNT,on).apply());
        pair(group,"选择避让应用","已选 "+overlay.packages().size()+" 个",v->
            new AvoidPicker(this,u,overlay.packages()).show(model.apps,()->render(false)));
        note("检测到名单内应用在前台时移除表盘，离开后再显示。关闭继续统计仅影响名单内应用。名单仅保存在本机。若找不到应用，可先在计时开启时使用它，再回来选择。");
        section("避让名单");
        if(overlay.packages().isEmpty())note("还没有添加应用。也可以只用手动暂停。");
        else{
            group=u.card(page,8);
            List<String> keys=new ArrayList<>(overlay.packages());keys.sort(Comparator.comparing(this::label));
            for(String key:keys)pair(group,label(key),"移除",v->{
                Set<String> copy=new HashSet<>(overlay.packages());copy.remove(key);
                prefs.edit().putStringSet(OverlayPolicy.PACKAGES,copy).apply();render(false);
            });
        }
        section("使用提示");
        note("识别前台应用可能有延迟，分屏、平板小窗和其他悬浮工具不一定会被识别。建议在进入敏感页面前先手动暂停。若对方要求关闭悬浮窗权限，请完全停止并在系统设置中关闭该权限。");
        pair(u.card(page,8),"系统悬浮窗权限","前往设置",v->settings(Settings.ACTION_MANAGE_OVERLAY_PERMISSION));
    }
    private void showHealth(){health=true;render(true);}
    private void permissions(LinearLayout group){
        pair(group,"悬浮窗",Settings.canDrawOverlays(this)?"已允许":"去设置",v->settings(Settings.ACTION_MANAGE_OVERLAY_PERMISSION));
        pair(group,"使用情况访问",ClockService.allowed(this)?"已允许":"去设置",v->settings(Settings.ACTION_USAGE_ACCESS_SETTINGS));
        pair(group,"通知",RunDiagnostics.notifications(this)?"已允许":"去设置",v->{
            try{startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,getPackageName()));}
            catch(ActivityNotFoundException | SecurityException e){settings(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);}
        });
    }
    private void healthPage(){
        LinearLayout back=u.row(54);back.addView(u.icon(R.drawable.back,u.ink));
        back.addView(u.text("  运行保障",22,u.ink,true));back.setOnClickListener(v->go(tab));u.put(page,back,0);
        LinearLayout group=u.card(page,10);
        boolean interrupted=!wasRunning&&ClockRecovery.requested(this);
        String status=wasRunning?"●  前台服务运行中":interrupted?"○  上次运行已中断":"○  前台服务未开启";
        u.put(group,u.text(status,15,wasRunning?u.accent:u.muted,true),12);
        if(wasRunning){
            uptime=u.text(ClockService.uptime(),31,u.ink,true);u.put(group,uptime,5);
            u.put(group,u.text("本次连续运行时长（含息屏）",12,u.muted,false),2);
        }
        pair(group,"今日自动恢复",RunDiagnostics.recoveries(this)+" 次",null);
        if(!wasRunning)pair(group,"悬浮钟",interrupted?"重新开启或取消恢复":"前往开启",v->go(1));
        section("基础权限");permissions(u.card(page,8));
        section("系统后台管理");group=u.card(page,8);
        boolean exempt=getSystemService(PowerManager.class).isIgnoringBatteryOptimizations(getPackageName());
        pair(group,"电池优化",exempt?"已豁免":"未豁免",v->batterySettings());
        String limit=Build.VERSION.SDK_INT<28?"请手动确认":getSystemService(ActivityManager.class).isBackgroundRestricted()?"受限":"未报告限制";
        pair(group,"后台活动",limit,v->settings(Settings.ACTION_APPLICATION_DETAILS_SETTINGS));
        toggle(group,"重启或更新后恢复",ClockRecovery.enabled(this),
            (v,on)->prefs.edit().putBoolean(ClockRecovery.AFTER_REBOOT,on).apply());
        note("系统回收后会请求重建，恢复时机由系统决定。此开关仅控制重启或更新后恢复此前开启的悬浮钟，手动停止优先。");
        section("vivo · OriginOS 6 手动检查");group=u.card(page,8);
        pair(group,"后台耗电管理","查看指引",v->guide("后台耗电管理",
            "请在系统设置中搜索「后台耗电管理」或「后台高耗电」，找到刻度悬浮钟。如需保持运行，选择允许后台运行或不限制。允许后可能增加耗电。",true));
        pair(group,"自启动","查看指引",v->guide("自启动",
            "在系统设置或 i 管家中搜索「自启动」，找到刻度悬浮钟并允许。如果需要重启后恢复，还要打开本页的「重启或更新后恢复」。",true));
        pair(group,"最近任务锁定","查看指引",v->guide("最近任务锁定",
            "打开最近任务，找到刻度悬浮钟卡片，查看卡片菜单或下拉卡片，若有锁定选项可开启。平板横屏或多窗口下请先回到完整的最近任务视图。锁定只减少一键清理的影响。",false));
        note("手机和平板的菜单可能不同。上述三项需要手动确认，系统电池优化状态不能替代厂商设置。");
        section("运行诊断");group=u.card(page,8);
        pair(group,"最近启动",RunDiagnostics.lastStart(this),null);
        pair(group,"进程退出原因","查看记录",v->guide("系统进程退出记录",RunDiagnostics.exits(this)+
            "\n\n这是系统记录的应用进程退出，不一定代表悬浮服务被杀。系统可能没有提供完整原因。",false));
        pair(group,"服务事件","最近 12 条",v->{
            String log=RunDiagnostics.history(this);guide("服务事件",log.isEmpty()?"暂无记录":log,false);
        });
        pair(group,"复制诊断摘要","预览",v->report());
        note("诊断只保存在本机，不包含应用使用明细。出现中断时可复制摘要并附上当时的操作。长时间运行不代表期间一直在计时。");
    }
    private void guide(String title,String message,boolean open){
        AlertDialog.Builder dialog=new AlertDialog.Builder(this).setTitle(title).setMessage(message).setNegativeButton("关闭",null);
        if(open)dialog.setPositiveButton("打开系统设置",(d,w)->{
            try{startActivity(new Intent(Settings.ACTION_SETTINGS));}
            catch(ActivityNotFoundException | SecurityException e){Toast.makeText(this,"请手动打开系统设置",Toast.LENGTH_SHORT).show();}
        });
        dialog.show();
    }
    private void report(){
        String text=RunDiagnostics.report(this);
        new AlertDialog.Builder(this).setTitle("诊断摘要预览").setMessage(text).setNegativeButton("取消",null)
            .setPositiveButton("复制",(d,w)->{
                getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("刻度诊断",text));
                if(Build.VERSION.SDK_INT<33)Toast.makeText(this,"诊断摘要已复制",Toast.LENGTH_SHORT).show();
            }).show();
    }
    private void batterySettings(){
        try{startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));}
        catch(ActivityNotFoundException | SecurityException e){settings(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);}
    }
    private void stopClock(){
        BellService.stopPlayback();
        RunDiagnostics.event(this,ClockService.running?"应用内手动停止":"取消等待恢复");
        ClockRecovery.stopped(this);
        stopService(new Intent(this,ClockService.class));
        render(false);
    }
    private void startOrStop(){
        if(ClockService.running){stopClock();return;}
        if(!Settings.canDrawOverlays(this)){settings(Settings.ACTION_MANAGE_OVERLAY_PERMISSION);return;}
        if(!ClockService.allowed(this)){settings(Settings.ACTION_USAGE_ACCESS_SETTINGS);return;}
        if(Build.VERSION.SDK_INT>=33 && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED
            && !getPreferences(0).getBoolean("asked",false)){
            getPreferences(0).edit().putBoolean("asked",true).apply();requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS},1);
        }else launch();
    }
    private void launch(){
        try{startForegroundService(new Intent(this,ClockService.class));moveTaskToBack(true);}
        catch(IllegalStateException | SecurityException e){
            RunDiagnostics.event(this,"系统未允许启动服务");
            Toast.makeText(this,"系统限制了前台服务，请检查后台运行设置",Toast.LENGTH_LONG).show();
        }
    }
    @Override public void onRequestPermissionsResult(int code,String[] perms,int[] result){super.onRequestPermissionsResult(code,perms,result);if(code==1)launch();}
    private void settings(String action){
        try{startActivity(new Intent(action,Uri.parse("package:"+getPackageName())));}
        catch(ActivityNotFoundException | SecurityException ex){try{startActivity(new Intent(action));}catch(ActivityNotFoundException | SecurityException e){Toast.makeText(this,"请在系统设置中搜索相应权限",Toast.LENGTH_LONG).show();}}
    }
}
