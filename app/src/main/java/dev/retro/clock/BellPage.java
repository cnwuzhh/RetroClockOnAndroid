package dev.retro.clock;

import android.app.*;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.view.*;
import android.widget.*;

/** Independent of usage access and overlay permissions. */
final class BellPage extends LinearLayout {
    static final String[] SCENES={"听钵","水镜","暮山"};
    private static final int[] ART={R.drawable.scene_bowl,R.drawable.scene_water,R.drawable.scene_hills_wide};
    private final Activity host;
    private final Ui ui;
    private final SharedPreferences prefs;
    private final int scene;
    final int bg,ink,soft,accent;
    private final TextView title,hint;
    private final TextView[] tones=new TextView[Instrument.ALL.length];
    private final LinearLayout[] keys=new LinearLayout[Instrument.ALL.length];
    private final SoundView art;
    private final Runnable refresh;
    private final Runnable onBell=this::update;

    BellPage(Activity activity,Ui ui,Runnable refresh){
        super(activity);host=activity;this.ui=ui;this.refresh=refresh;
        prefs=BellService.prefs(host);scene=Math.max(0,Math.min(2,prefs.getInt(BellService.SCENE,0)));
        boolean compact=getResources().getConfiguration().screenHeightDp<570;
        boolean light=scene==1;
        bg=light?0xffeef7ff:scene==0?0xff10181b:0xff172431;
        ink=light?0xff152f50:0xfffff2dd;
        soft=light?0xff49627b:0xffc7c5bf;
        accent=light?0xff185bb3:scene==0?0xffffda95:0xffffd4a7;
        setOrientation(VERTICAL);setGravity(Gravity.CENTER_HORIZONTAL);
        int top=scene==2?0xff43546a:bg;
        setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,new int[]{top,bg,bg}));
        LinearLayout head=ui.row(compact?48:58);head.setPadding(ui.dp(22),0,ui.dp(12),0);
        head.setBackgroundColor(top);
        ui.fill(head,ui.text("静心",25,ink,true));
        TextView style=ui.text(SCENES[scene]+"  ▾",14,ink,false);style.setGravity(Gravity.CENTER);
        style.setContentDescription("切换静心场景");style.setOnClickListener(v->chooseScene());ui.add(head,style,84,48,0,0);
        ImageView settings=ui.icon(R.drawable.sliders,ink);settings.setContentDescription("静心设置");
        int iconPad=ui.dp(11);settings.setPadding(iconPad,iconPad,iconPad,iconPad);
        settings.setOnClickListener(v->options());ui.add(head,settings,46,48,0,0);ui.put(this,head,0);
        art=new SoundView();art.setOnClickListener(BellService::strikeFromHome);
        ui.add(this,art,-1,0,1,0);
        title=ui.text("",20,ink,true);title.setGravity(Gravity.CENTER);title.setLetterSpacing(.1f);
        hint=ui.text("",14,soft,false);hint.setGravity(Gravity.CENTER);
        title.setOnClickListener(BellService::strikeFromHome);hint.setOnClickListener(BellService::strikeFromHome);
        ui.put(this,title,0);ui.put(this,hint,5);
        int width=Math.min(540,Math.max(240,getResources().getConfiguration().screenWidthDp-20));
        LinearLayout selector=ui.row(compact?48:74);
        for(Instrument item:Instrument.ALL){
            int i=item.ordinal();
            LinearLayout key=ui.stack();key.setGravity(Gravity.CENTER);
            key.setContentDescription(item.label+"，"+item.seconds+" 秒");
            ImageView mini=new ImageView(host);mini.setImageResource(item.mini);
            mini.setScaleType(ImageView.ScaleType.FIT_CENTER);
            ui.add(key,mini,-1,compact?27:42,0,0);
            TextView name=ui.text(item.label,12,ink,false);name.setGravity(Gravity.CENTER);
            name.setAutoSizeTextTypeUniformWithConfiguration(9,12,1,android.util.TypedValue.COMPLEX_UNIT_SP);
            ui.add(key,name,-1,19,0,0);
            key.setOnClickListener(v->BellService.choose(host,item));
            tones[i]=name;keys[i]=key;
            if(i!=0)ui.add(selector,new View(host),2,1,0,0);
            ui.add(selector,key,0,compact?48:74,1,0);
        }
        if(compact)hint.setVisibility(GONE);
        ui.add(this,selector,width,-2,0,compact?4:17);
        LinearLayout volume=ui.row(48);
        ImageView speaker=ui.icon(R.drawable.volume,soft);ui.add(volume,speaker,28,38,0,0);
        TextView value=ui.text("",13,soft,false);value.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);
        SeekBar slider=new SeekBar(host);slider.setContentDescription("钟声音量");slider.setMax(100);
        slider.setThumbTintList(ColorStateList.valueOf(accent));slider.setProgressTintList(ColorStateList.valueOf(accent));
        slider.setProgressBackgroundTintList(ColorStateList.valueOf(soft&0xffffff|0x60000000));
        int initial=BellService.volume(host);slider.setProgress(initial);value.setText(initial+"%");
        slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(SeekBar bar,int progress,boolean user){
                if(user){BellService.level(host,progress);value.setText(progress+"%");}
            }
            public void onStartTrackingTouch(SeekBar bar){}
            public void onStopTrackingTouch(SeekBar bar){}
        });
        ui.fill(volume,slider);ui.add(volume,value,47,-2,0,0);ui.add(this,volume,width-22,-2,0,compact?0:8);
        setPadding(0,0,0,ui.dp(compact?2:14));update();
    }
    Bitmap backdrop(){return art.image;}
    int sceneIndex(){return scene;}
    private void chooseScene(){
        new AlertDialog.Builder(host,ui.dark?android.R.style.Theme_Material_Dialog_Alert:android.R.style.Theme_Material_Light_Dialog_Alert)
            .setTitle("静心场景").setSingleChoiceItems(SCENES,scene,(d,i)->{
                prefs.edit().putInt(BellService.SCENE,i).apply();d.dismiss();refresh.run();
            }).setNegativeButton("取消",null).show();
    }
    private void options(){
        String[] keys={BellService.SHORTCUT,BellService.HAPTIC,BellService.REDUCE,Impression.ENABLED};
        boolean[] defaults={true,false,false,true};boolean[] chosen=new boolean[keys.length];
        for(int i=0;i<keys.length;i++)chosen[i]=prefs.getBoolean(keys[i],defaults[i]);
        new AlertDialog.Builder(host,ui.dark?android.R.style.Theme_Material_Dialog_Alert:android.R.style.Theme_Material_Light_Dialog_Alert)
            .setTitle("静心设置").setMultiChoiceItems(new String[]{"悬浮钟快捷敲击","敲击时轻震（跟随系统）","减少动效（含书法）","随机书法「静」"},chosen,
                (d,i,on)->{prefs.edit().putBoolean(keys[i],on).apply();art.invalidate();})
            .setPositiveButton("完成",null).show();
    }
    private void update(){
        boolean playing=BellService.active();
        Instrument item=Instrument.get(BellService.tone(host));
        title.setText(playing?"回响中":"轻触敲响");
        hint.setText(item.label+"  ·  "+item.seconds+" 秒"+(playing?"  ·  再触淡停":""));
        art.setContentDescription(playing?"淡停钟声":"敲响"+item.label);
        art.select(item);
        for(int i=0;i<tones.length;i++){
            boolean selected=i==item.ordinal();
            GradientDrawable face=ui.round(selected?(scene==1?0x99ffffff:0x19ffffff):0,14);
            if(selected)face.setStroke(ui.dp(1),accent);
            keys[i].setBackground(face);keys[i].setSelected(selected);
            tones[i].setTextColor(selected?accent:ink);
        }
    }
    @Override protected void onAttachedToWindow(){super.onAttachedToWindow();BellService.observe(onBell);update();}
    @Override protected void onDetachedFromWindow(){BellService.unobserve(onBell);super.onDetachedFromWindow();}

    private final class SoundView extends View {
        private final Bitmap image;
        private final Runnable resumeWaves=this::invalidate;
        @Override protected void onDetachedFromWindow(){removeCallbacks(resumeWaves);super.onDetachedFromWindow();}
        private Bitmap instrument;
        private final RectF target=new RectF();
        void select(Instrument item){
            if(getTag()!=item){
                instrument=BitmapFactory.decodeResource(getResources(),item.art);
                setTag(item);
            }
            invalidate();
        }
        private final Paint brush=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
        private final RectF bounds=new RectF();
        private Shader sky;
        private final RectF panorama=new RectF();
        SoundView(){super(host);image=BitmapFactory.decodeResource(getResources(),ART[scene]);}
        @Override protected void onSizeChanged(int w,int h,int oldW,int oldH){
            if(w==0||h==0)return;
            float width=Math.min(w,h*1.135f),height=width*1050/900;
            float top=(h-height)*.5f+height*.05f;
            bounds.set((w-width)*.5f,top,(w+width)*.5f,top+height);
            float size=Math.min(Math.min(w*.84f,h*.88f),ui.dp(400))*(scene==2?.85f:1f);
            float cy=h*(scene==2?.625f:scene==1?.46f:.5f);
            size=Math.min(size,2*Math.min(cy,h-cy));
            target.set((w-size)/2,cy-size/2,(w+size)/2,cy+size/2);
            float half=Math.max(w*.5f,width*2.5f);
            panorama.set(w*.5f-half,top,w*.5f+half,top+height);
            if(scene==0)sky=new RadialGradient(w*.5f,h*.5f,Math.max(1,Math.min(w,h)*.64f),0xff3e3426,bg,Shader.TileMode.CLAMP);
            else if(scene==1)sky=new LinearGradient(0,0,0,h,new int[]{bg,0xffcde7fc,bg},null,Shader.TileMode.CLAMP);
            else sky=new LinearGradient(0,0,0,h,new int[]{0xff43546a,0xffc18a82,0xffffc695,bg,bg},null,Shader.TileMode.CLAMP);
        }
        @Override protected void onDraw(Canvas canvas){
            int w=getWidth(),h=getHeight();if(w==0||h==0)return;
            brush.setStyle(Paint.Style.FILL);brush.setShader(sky);brush.setAlpha(255);canvas.drawRect(0,0,w,h,brush);brush.setShader(null);
            if(scene==2){
                canvas.drawBitmap(image,null,panorama,brush);
            }else canvas.drawBitmap(image,null,bounds,brush);
            if(instrument!=null)canvas.drawBitmap(instrument,null,target,brush);
            if(!BellService.active()||prefs.getBoolean(BellService.REDUCE,false)||!android.animation.ValueAnimator.areAnimatorsEnabled())return;
            long elapsed=BellService.elapsed();
            if(BellService.impression()!=null&&elapsed>=1860&&elapsed<16550){
                removeCallbacks(resumeWaves);postDelayed(resumeWaves,16550-elapsed);return;
            }
            brush.setColor(accent);brush.setStyle(Paint.Style.STROKE);brush.setStrokeWidth(ui.dp(1));
            float y=target.centerY();
            canvas.save();if(scene==1)canvas.scale(1,.36f,w*.5f,y);
            for(int i=0;i<3;i++){
                float f=((BellService.elapsed()+i*2000)%6000)/6000f;
                brush.setAlpha((int)(130*Math.sin(Math.PI*f)*(1-f)));
                canvas.drawCircle(w*.5f,y,bounds.width()*(.13f+.45f*f),brush);
            }
            canvas.restore();postInvalidateDelayed(40);
        }
    }
}
