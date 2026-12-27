package dev.retro.clock;

import android.content.Context;
import android.graphics.*;
import android.text.*;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.InsetDrawable;
import android.graphics.drawable.RippleDrawable;
import android.content.res.ColorStateList;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.Button;
import android.widget.ImageButton;
import android.widget.FrameLayout;
import java.time.LocalTime;
import java.util.Locale;

final class Dial extends FrameLayout {
    static final int QUICK_MINUTES=10;
    final Button avoid;
    final ImageButton bell;
    private boolean ringing,reduce;
    private Instrument item;
    private static final int GOLD=0xffffd79d;
    private final TextPaint p = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private static final int INK=0xffdeffdb;
    private static final int[] MASK={63,6,91,79,102,109,125,7,127,111};
    private final Path bar=new Path();
    String label="等待应用";
    boolean details,seconds=true;
    long elapsed,total,count,longest;
    int share;
    static final float WINDOW_ALPHA=.90f;
    static final int DEFAULT_TRANSPARENCY=55;
    int transparency=DEFAULT_TRANSPARENCY;

    // Compensate for the window alpha so the slider describes the final background.
    private int backgroundColor(){
        int alpha=Math.round((100-transparency)*255f/(100*WINDOW_ALPHA));
        return (Math.max(0,Math.min(255,alpha))<<24)|0x081715;
    }

    Dial(Context c) {
        super(c);
        setWillNotDraw(false);
        float density=getResources().getDisplayMetrics().density;
        avoid=new Button(c);
        avoid.setText("避让"+QUICK_MINUTES+"分");
        avoid.setContentDescription("暂停显示 10 分钟，继续计时");
        avoid.setAllCaps(false);avoid.setStateListAnimator(null);avoid.setMinHeight(0);avoid.setMinWidth(0);avoid.setMaxLines(1);
        avoid.setGravity(Gravity.CENTER);avoid.setTypeface(Typeface.DEFAULT);
        avoid.setTextSize(TypedValue.COMPLEX_UNIT_DIP,9.5f);avoid.setTextColor(0xcce0eee5);
        avoid.setIncludeFontPadding(false);avoid.setPadding(0,0,0,0);
        GradientDrawable chip=new GradientDrawable();chip.setColor(0x40061210);chip.setCornerRadius(7*density);
        avoid.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33ffffff),
            new InsetDrawable(chip,Math.round(3*density),Math.round(5*density),Math.round(3*density),Math.round(5*density)),null));
        FrameLayout.LayoutParams corner=new FrameLayout.LayoutParams(Math.round(54*density),Math.round(26*density),Gravity.TOP|Gravity.RIGHT);
        corner.rightMargin=Math.round(3*density);addView(avoid,corner);
        bell=new ImageButton(c);bell.setStateListAnimator(null);bell.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);

        bell.setColorFilter(GOLD);
        GradientDrawable face=new GradientDrawable();face.setColor(0x20ffdc99);face.setShape(GradientDrawable.OVAL);
        bell.setBackground(new RippleDrawable(ColorStateList.valueOf(0x66ffdd99),
            new InsetDrawable(face,Math.round(6*density)),null));
        int pad=Math.round(13*density);bell.setPadding(pad,pad,pad,pad);
        int size=Math.round(48*density);
        FrameLayout.LayoutParams button=new FrameLayout.LayoutParams(size,size,Gravity.BOTTOM|Gravity.RIGHT);
        button.rightMargin=Math.round(5*density);button.bottomMargin=Math.round(3*density);
        addView(bell,button);updateBell();
        bar.moveTo(0,0); bar.lineTo(1.6f,-1.45f); bar.lineTo(10.4f,-1.45f);
        bar.lineTo(12,0); bar.lineTo(10.4f,1.45f); bar.lineTo(1.6f,1.45f); bar.close();
        p.setTypeface(Typeface.create("sans-serif-medium",Typeface.BOLD));
    }
    private void box(Canvas c,float x,float y,float r,float b,float radius,int color){
        p.setColor(color); c.drawRoundRect(x,y,r,b,radius,radius,p);
    }
    private void text(Canvas c,String s,float x,float y,float size,int color){
        p.setTextSize(size); p.setColor(color); c.drawText(s,x,y,p);
    }
    private void digit(Canvas c,int d){
        for(int i=0;i<7;i++){
            c.save();
            switch(i){
                case 1: c.translate(13,1); c.rotate(90); break;
                case 2: c.translate(13,15); c.rotate(90); break;
                case 3: c.translate(0,28); break;
                case 4: c.translate(-1,15); c.rotate(90); break;
                case 5: c.translate(-1,1); c.rotate(90); break;
                case 6: c.translate(0,14); break;
            }
            p.setColor((MASK[d]&(1<<i))!=0?INK:0x12deffdb); c.drawPath(bar,p); c.restore();
        }
    }
    private void digits(Canvas c,long sec,float x,float y,float scale,int length){
        c.save(); c.translate(x,y); c.scale(scale,scale); c.skew(-.055f,0);
        long divisor=36000;
        for(int i=0;i<length;i++){
            digit(c,(int)(sec/divisor%10)); c.translate(21,0);
            if(i==1||i==3&&length==6){
                p.setColor(INK); c.drawCircle(1,8,1.9f,p); c.drawCircle(1,20,1.9f,p);
                c.translate(10,0); sec%=divisor; divisor/=6;
            }else divisor/=10;
        }
        c.restore();
    }
    void updateBell(){
        boolean on=BellService.active();
        android.content.SharedPreferences prefs=BellService.prefs(getContext());
        reduce=prefs.getBoolean(BellService.REDUCE,false)||!android.animation.ValueAnimator.areAnimatorsEnabled();
        bell.setVisibility(prefs.getBoolean(BellService.SHORTCUT,true)?VISIBLE:GONE);
        Instrument selected=Instrument.get(BellService.tone(getContext()));
        if(on!=ringing||selected!=item){
            item=selected;
            ringing=on;
            bell.setImageResource(on?R.drawable.silence:item.icon);
            bell.setContentDescription(on?"淡停钟声":"敲响"+item.label);
        }
        invalidate();
    }
    private void waves(Canvas canvas){
        p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1.3f);
        for(int i=0;i<2;i++){
            float f=reduce?.35f+i*.5f:((BellService.elapsed()+i*1700)%3400)/3400f;
            p.setColor(GOLD);p.setAlpha((int)(210*(1-f)));canvas.drawCircle(34,98,5+15*f,p);
        }
        p.setStyle(Paint.Style.FILL);text(canvas,"回 响 中",64,102,12,GOLD);
        if(!reduce&&isShown())postInvalidateDelayed(50);
    }
    @Override protected void onDraw(Canvas c){
        c.save();
        c.scale(getWidth()/212f,getHeight()/126f);
        box(c,0,0,212,126,14,backgroundColor());
        box(c,12,10,17,15,2.5f,0xffffaf6a);

        String visits="今日 "+count+" 次";
        p.setTextSize(10);
        float visitX=152-p.measureText(visits);
        text(c,visits,visitX,17,10,0xffffcb96);
        p.setTextSize(11);
        String name=TextUtils.ellipsize(label,p,Math.max(0,visitX-29),TextUtils.TruncateAt.END).toString();
        text(c,name,22,17,11,INK);
        digits(c,LocalTime.now().toSecondOfDay(),seconds?24:54,28,1.2f,seconds?6:4);
        box(c,13,71,199,72,0,0x50deffdb);
        if(ringing&&bell.getVisibility()==VISIBLE)waves(c);
        else if(details){
            text(c,"最长",13,92,11,INK);
            digits(c,longest/1000,57,77,.67f,6);
            text(c,"占比",13,115,11,INK);
            box(c,52,108,111,112,2,0x40deffdb);
            if(share>0)box(c,52,108,52+.59f*share,112,2,INK);
            String percent=share+"%"; p.setTextSize(13);
            text(c,percent,155-p.measureText(percent),115,13,INK);
        }else{
            text(c,"本次",13,92,11,INK);
            digits(c,elapsed/1000,57,77,.67f,6);
            text(c,"今日",13,115,11,INK);
            digits(c,total/1000,57,100,.67f,6);
        }
        c.restore();
    }
    static String duration(long ms){return String.format(Locale.ROOT,"%02d:%02d:%02d",ms/3600000,ms/60000%60,ms/1000%60);}
}
