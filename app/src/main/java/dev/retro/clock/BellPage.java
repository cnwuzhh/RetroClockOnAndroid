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
    private final HorizontalScrollView strip;
    private final LinearLayout selector;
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
        strip=new HorizontalScrollView(host);strip.setHorizontalScrollBarEnabled(false);
        strip.setHorizontalFadingEdgeEnabled(true);strip.setFadingEdgeLength(ui.dp(26));
        strip.setLayoutDirection(LAYOUT_DIRECTION_LTR);strip.setOverScrollMode(OVER_SCROLL_NEVER);
        selector=ui.row(compact?48:74);strip.addView(selector,-2,-1);
        strip.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{
            int pad=Math.max(0,(r-l-ui.dp(62))/2);
            if(selector.getPaddingLeft()!=pad){selector.setPadding(pad,0,pad,0);strip.post(()->center(false));}
        });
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
            ui.add(selector,key,62,compact?48:74,0,0);
        }
        if(compact)hint.setVisibility(GONE);
        ui.add(this,strip,-1,compact?48:74,0,compact?4:17);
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
    private void center(boolean smooth){
        View selected=keys[BellService.tone(host)];
        int x=selected.getLeft()+(selected.getWidth()-strip.getWidth())/2;
        if(smooth)strip.smoothScrollTo(x,0);else strip.scrollTo(x,0);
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
            .setTitle("静心设置").setMultiChoiceItems(new String[]{"悬浮钟快捷敲击","敲击时轻震（跟随系统）","减少动效（含书法）","显示书法"},chosen,
                (d,i,on)->{prefs.edit().putBoolean(keys[i],on).apply();art.invalidate();})
            .setNegativeButton("选字",(dialog,which)->chooseWords())
            .setNeutralButton("图片来源",(dialog,which)->credits())
            .setPositiveButton("完成",null).show();
    }
    private void chooseWords(){
        String[] names=new String[Impression.WORDS.length];
        boolean[] checked=new boolean[names.length];
        int selected=Impression.selection(prefs);
        for(int i=0;i<names.length;i++){
            names[i]=Impression.WORDS[i].label;
            checked[i]=(selected&(1<<i))!=0;
        }
        new AlertDialog.Builder(host,ui.dark?android.R.style.Theme_Material_Dialog_Alert:android.R.style.Theme_Material_Light_Dialog_Alert)
            .setTitle("选字 · 单选固定，多选轮换")
            .setMultiChoiceItems(names,checked,(dialog,i,on)->{
                checked[i]=on;
                ((AlertDialog)dialog).getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(wordMask(checked)!=0);
            })
            .setNegativeButton("取消",null)
            .setPositiveButton("完成",(dialog,which)->Impression.select(prefs,wordMask(checked))).show();
    }
    private static int wordMask(boolean[] checked){
        int mask=0;
        for(int i=0;i<checked.length;i++)if(checked[i])mask|=1<<i;
        return mask;
    }
    private void credits(){
        StringBuilder text=new StringBuilder();
        try(java.io.BufferedReader reader=new java.io.BufferedReader(new java.io.InputStreamReader(
                getResources().openRawResource(R.raw.photo_credits),java.nio.charset.StandardCharsets.UTF_8))){
            for(String line;(line=reader.readLine())!=null;)text.append(line).append('\n');
        }catch(java.io.IOException e){return;}
        TextView info=ui.text(text.toString().replaceAll("(?m)^#+ ","").replace("](","\n").replace("[","").replace(") — ","\n").replace(")\n","\n"),14,ui.ink,false);
        info.setTextIsSelectable(true);int pad=ui.dp(20);info.setPadding(pad,pad,pad,pad);
        ScrollView body=new ScrollView(host);body.addView(info);
        new AlertDialog.Builder(host,ui.dark?android.R.style.Theme_Material_Dialog_Alert:android.R.style.Theme_Material_Light_Dialog_Alert)
                .setTitle("图片来源与许可").setView(body).setPositiveButton("关闭",null).show();
    }
    private void update(){
        boolean playing=BellService.active();
        Instrument item=Instrument.get(BellService.tone(host));
        title.setText(playing?"回响中":item==Instrument.QIN?"轻拨琴弦":"轻触敲响");
        hint.setText(item.label+"  ·  "+item.seconds+" 秒"+(playing?"  ·  再触淡停":""));
        art.setContentDescription(playing?"淡停钟声":"敲响"+item.label);
        boolean moved=art.getTag()!=item;
        art.select(item);
        if(moved&&strip.isLaidOut())center(true);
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
        private final Paint brush=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
        private final RectF target=new RectF(),panorama=new RectF();
        private final float[] strength={.30f,.25f,.19f,.124f,.06f};
        private Bitmap instrument;
        private Shader sky;
        private Instrument selected;
        private float downX,downY;
        private boolean moved;
        SoundView(){
            super(host);
            image=scene==2?BitmapFactory.decodeResource(getResources(),R.drawable.scene_hills_wide):null;
        }
        void select(Instrument item){
            if(selected!=item){
                selected=item;instrument=BitmapFactory.decodeResource(getResources(),item.art);
                setTag(item);geometry(getWidth(),getHeight());
            }
            invalidate();
        }
        private void step(int direction){
            int count=Instrument.ALL.length;
            BellService.choose(host,Instrument.get((selected.ordinal()+count+direction)%count));
        }
        @Override public boolean onTouchEvent(MotionEvent event){
            float x=event.getX(),y=event.getY();
            switch(event.getActionMasked()){
                case MotionEvent.ACTION_DOWN: downX=x;downY=y;moved=false;return true;
                case MotionEvent.ACTION_MOVE:
                    if(Math.hypot(x-downX,y-downY)>ViewConfiguration.get(host).getScaledTouchSlop())moved=true;
                    return true;
                case MotionEvent.ACTION_UP:
                    float dx=x-downX;
                    if(Math.abs(dx)>ui.dp(40)&&Math.abs(dx)>Math.abs(y-downY))step(dx<0?1:-1);
                    else if(!moved&&Math.hypot(dx,y-downY)<=ui.dp(12)){
                        if(!BellService.active()&&(x<ui.dp(40)||x>getWidth()-ui.dp(40)))step(x<getWidth()/2f?-1:1);
                        else performClick();
                    }
                    return true;
                default:return true;
            }
        }
        @Override public boolean performClick(){return super.performClick();}
        @Override protected void onSizeChanged(int w,int h,int oldW,int oldH){geometry(w,h);}
        private void geometry(int w,int h){
            if(w<=0||h<=0||selected==null)return;
            float cy=h*(scene==2?.56f:.5f);
            float size=Math.min(Math.min(w*(selected==Instrument.QIN?.91f:.84f),2*Math.min(cy,h-cy)*.91f),ui.dp(420));
            if(scene==2)size*=.87f;
            target.set((w-size)/2,cy-size/2,(w+size)/2,cy+size/2);
            if(scene==2){
                float scale=Math.max(w/(float)image.getWidth(),h/(float)image.getHeight());
                float x=(w-image.getWidth()*scale)/2,y=(h-image.getHeight()*scale)*.4f;
                panorama.set(x,y,w-x,y+image.getHeight()*scale);
                sky=new LinearGradient(0,0,0,h,new int[]{0xff43546a,0xffc18a82,0xffffc695,bg,bg},null,Shader.TileMode.CLAMP);
            }else sky=new RadialGradient(cx(),cy(),Math.max(1,size*.76f),scene==1?0xffbaddf5:0xff3b3020,bg,Shader.TileMode.CLAMP);
        }
        private float cx(){return target.left+target.width()*selected.x;}
        private float cy(){return target.top+target.height()*selected.y;}
        private void circle(Canvas c,float radius,float width,int color,float opacity){
            brush.setStyle(Paint.Style.STROKE);brush.setColor(color);brush.setAlpha(Math.round(255*opacity));
            brush.setStrokeWidth(width*getResources().getDisplayMetrics().density);
            c.drawCircle(cx(),cy(),radius*target.width(),brush);
        }
        private float ease(long a,long b,long t){return StillnessView.ease(a,b,t);}
        private void waves(Canvas c,long ms){
            for(int n=0;n<2;n++){
                long age=ms-1050*n;
                if(age<=0||age>=4650)continue;
                float u=age/4650f;
                float radius=selected.radius*2/3+.475f*(1.26f*u-.26f*u*u);
                float alpha=(n==0?.54f:.37f)*ease(0,320,age)*(1-ease(550,4530,age))*(1-ease(3300,4750,ms));
                int tint=scene==1?0xff286593:scene==2?0xfffff1cc:0xffffe0a4;
                circle(c,radius,16,tint,alpha*.032f);circle(c,radius,8,tint,alpha*.085f);
                circle(c,radius,1.6f-.68f*u,tint,alpha*(.50f+.34f*ease(150,1000,age)));
            }
        }
        @Override protected void onDraw(Canvas c){
            if(instrument==null||target.isEmpty())return;
            boolean moving=BellService.sounding()&&!prefs.getBoolean(BellService.REDUCE,false)&&android.animation.ValueAnimator.areAnimatorsEnabled();
            long ms=moving?BellService.elapsed():0;
            drawStage(c,ms);
            if(moving&&ms<4750)postInvalidateDelayed(25);
        }
        void drawStage(Canvas c,long ms){
            brush.setStyle(Paint.Style.FILL);brush.setShader(sky);brush.setAlpha(255);c.drawRect(0,0,getWidth(),getHeight(),brush);brush.setShader(null);
            if(image!=null)c.drawBitmap(image,null,panorama,brush);
            float bed=1-.84f*ease(100,1270,ms)*(1-ease(3400,4750,ms));
            for(int n=0;n<5;n++){
                float radius=selected.radius+.017f+.052f*n+.002f*n*n,alpha=strength[n]*bed;
                if(scene==1)circle(c,radius,3.5f,Color.WHITE,alpha*2.1f);
                circle(c,radius,scene==1?1.2f:.94f,scene==1?0xff4e91b5:scene==2?0xffffe5ac:0xffedbd77,alpha*(scene==2?.76f:1));
            }
            brush.setStyle(Paint.Style.FILL);brush.setAlpha(255);c.drawBitmap(instrument,null,target,brush);
            if(ms>0&&ms<4750)waves(c,ms);
            if(ms>=330&&ms<4450&&BellService.impression()!=null)return;
            float y=getHeight()/2f;
            for(int sign=-1;sign<=1;sign+=2){
                float x=sign<0?ui.dp(16):getWidth()-ui.dp(16),d=ui.dp(7);
                brush.setColor(soft);brush.setAlpha(Math.round(145*(ms>=4450||BellService.impression()==null?1:1-ease(0,330,ms))));brush.setStrokeWidth(ui.dp(1));
                c.drawLine(x,y,x-sign*d,y-d,brush);c.drawLine(x,y,x-sign*d,y+d,brush);
            }
        }
    }
}
