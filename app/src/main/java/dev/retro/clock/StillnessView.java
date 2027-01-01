package dev.retro.clock;

import android.content.Context;
import android.graphics.*;
import android.view.View;

/** Activity-local only. No WindowManager overlay and no timer independent of the sound. */
final class StillnessView extends View {
    static final long END=18850;
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    private final RectF landscape=new RectF(),sealRect=new RectF();
    private final RectF square=new RectF(0,0,400,400);
    private Bitmap scene,sharp,soft,seal;
    private Impression choice;
    private Shader sky,veil;
    private float size;
    private final Runnable wake=this::invalidate;
    private final Runnable finish=this::clear;

    StillnessView(Context context){
        super(context);setVisibility(GONE);setContentDescription("淡停钟声");
        setOnClickListener(v->{
            if(BellService.active())BellService.toggle(v);
            else{BellService.dismissImpression();clear();}
        });
    }
    void show(Impression next,Bitmap backdrop){
        if(next==null||BellService.elapsed()>=END){clear();return;}
        if(choice!=next){
            choice=next;
            sharp=colored(next.word.sharp[next.glyph]);soft=colored(next.word.soft[next.glyph]);
            int x=next.word.sealX,y=next.word.sealY;
            sealRect.set(x,y,x+24,y+44);
            seal=BitmapFactory.decodeResource(getResources(),R.drawable.jing_seal);
        }
        setContentDescription(BellService.active()?"淡停钟声":"返回静心");
        scene=backdrop;geometry(getWidth(),getHeight());setVisibility(VISIBLE);invalidate();
        // End hit-testing even when Android skips the last frame (occlusion, throttling).
        removeCallbacks(finish);postDelayed(finish,Math.max(0,END-BellService.elapsed()));
    }
    void clear(){
        removeCallbacks(finish);removeCallbacks(wake);setVisibility(GONE);choice=null;sharp=soft=seal=scene=null;
    }
    @Override protected void onDetachedFromWindow(){clear();super.onDetachedFromWindow();}
    // Color once, not during each frame. Pre-blurred masks also work on Android 8–11.
    private Bitmap colored(int resource){
        BitmapFactory.Options options=new BitmapFactory.Options();options.inMutable=true;
        Bitmap mask=BitmapFactory.decodeResource(getResources(),resource,options);
        float w=mask.getWidth();Paint fill=new Paint(Paint.ANTI_ALIAS_FLAG);
        fill.setShader(new LinearGradient(0,w*40/1080,w*210/1080,w*1010/1080,
            Impression.PALETTES[choice.scene][choice.palette],null,Shader.TileMode.CLAMP));
        fill.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.SRC_IN));
        new Canvas(mask).drawRect(0,0,w,w,fill);return mask;
    }
    @Override protected void onSizeChanged(int w,int h,int oldW,int oldH){geometry(w,h);}
    private void geometry(int w,int h){
        if(w==0||h==0||choice==null)return;
        size=Math.min(w*.85f,h*.84f);
        int k=choice.scene;
        if(scene!=null){
            float scale=Math.max(w/(float)scene.getWidth(),h/(float)scene.getHeight());
            float width=scene.getWidth()*scale,height=scene.getHeight()*scale;
            float left=(w-width)*.5f,top=(h-height)*.15f;
            landscape.set(left,top,left+width,top+height);
        }
        if(k==0)sky=new RadialGradient(w*.5f,h*.48f,Math.max(w,h)*.68f,
            new int[]{0xff29231b,0xff101717,0xff080e11},null,Shader.TileMode.CLAMP);
        else sky=new LinearGradient(0,0,0,h,k==1?new int[]{0xfff5fafc,0xffdbeaf1,0xfff6f9f7}:
            new int[]{0xff1c293e,0xff766073,0xffdc987b,0xff1a2431},null,Shader.TileMode.CLAMP);
        veil=k==2?new LinearGradient(0,0,0,h,new int[]{0x93172233,0xd420192d,0x1c12212b},
                new float[]{0,.55f,1},Shader.TileMode.CLAMP):null;
    }
    static float ease(long from,long until,long t){
        float v=Math.max(0,Math.min(1,(t-from)/(float)(until-from)));
        return v*v*(3-2*v);
    }
    @Override protected void onDraw(Canvas c){
        if(choice==null)return;
        long ms=BellService.elapsed();
        if(ms>=END||BellService.impression()!=choice){clear();return;}
        drawMoment(c,ms);
        // No frame loop while the text and seal are motionless.
        if(ms>=8600&&ms<13000){removeCallbacks(wake);postDelayed(wake,13000-ms);}
        else postInvalidateDelayed(32);
    }
    void drawMoment(Canvas c,long ms){
        float cover=ease(1850,4450,ms)*(1-ease(16550,END,ms));
        if(cover<=0)return;
        int w=getWidth(),h=getHeight();
        int save=cover<1?c.saveLayerAlpha(0,0,w,h,Math.round(255*cover)):c.save();
        paint.setShader(sky);paint.setAlpha(255);c.drawRect(0,0,w,h,paint);paint.setShader(null);
        if(scene!=null){paint.setAlpha(214);c.drawBitmap(scene,null,landscape,paint);}
        if(veil!=null){paint.setAlpha(255);paint.setShader(veil);c.drawRect(0,0,w,h,paint);paint.setShader(null);}
        c.translate(w*.5f,h*.5f);c.scale(size/400,size/400);c.translate(-200,-200);
        float fade=ease(13000,17760,ms),opacity=ease(3300,8250,ms)*(1-fade);
        float focus=ease(3850,8250,ms)*(1-fade);
        if(opacity>0){
            paint.setAlpha(Math.round(255*opacity*(1-focus)));if(paint.getAlpha()>0)c.drawBitmap(soft,null,square,paint);
            paint.setAlpha(Math.round(255*opacity*focus));if(paint.getAlpha()>0)c.drawBitmap(sharp,null,square,paint);
            paint.setAlpha(Math.round(255*ease(7100,8600,ms)*(1-ease(13000,15600,ms))));
            c.rotate(2.58f,sealRect.left,sealRect.top);c.drawBitmap(seal,null,sealRect,paint);
        }
        c.restoreToCount(save);
    }
}
