package dev.retro.clock;

import android.app.Activity;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.*;
import android.widget.*;

/** Shared geometry and contrast pairs for all three tabs. */
final class Ui {
    final Activity context;
    final boolean dark;
    final int bg, ink, muted, tile, line, accent;
    final int[] colors;
    Ui(Activity context,boolean dark){
        this.context=context;this.dark=dark;
        bg=dark?0xff10151e:0xffffffff;
        ink=dark?0xffe7edf7:0xff152134;
        muted=dark?0xffa0aec1:0xff5c6c80;
        tile=dark?0xff1b2330:0xfff3f6fa;
        line=dark?0xff293342:0xffe5ebf2;
        accent=dark?0xff8fbaff:0xff185acf;
        colors=dark?new int[]{0xff7caaff,0xff66d2fc,0xff5fd8bc,0xfff4c076}
                   :new int[]{0xff185ad8,0xff50a2f6,0xff41bda9,0xffe5aa53};
    }
    int dp(int n){return n<0?n:Math.round(n*context.getResources().getDisplayMetrics().density);}
    GradientDrawable round(int color,int radius){
        GradientDrawable g=new GradientDrawable();g.setColor(color);g.setCornerRadius(dp(radius));return g;
    }
    void add(LinearLayout parent,View child,int w,int h,float weight,int top){
        LinearLayout.LayoutParams l=new LinearLayout.LayoutParams(dp(w),dp(h),weight);
        l.topMargin=dp(top);parent.addView(child,l);
    }
    void put(LinearLayout p,View child,int gap){add(p,child,-1,-2,0,gap);}
    void fill(LinearLayout p,View child){add(p,child,0,-2,1,0);}
    LinearLayout stack(){LinearLayout l=new LinearLayout(context);l.setOrientation(LinearLayout.VERTICAL);return l;}
    LinearLayout row(int min){LinearLayout l=new LinearLayout(context);l.setGravity(Gravity.CENTER_VERTICAL);l.setMinimumHeight(dp(min));return l;}
    LinearLayout card(LinearLayout parent,int top){
        LinearLayout l=stack();l.setBackground(round(tile,17));l.setPadding(dp(15),dp(3),dp(15),dp(3));put(parent,l,top);return l;
    }
    TextView text(String value,int size,int color,boolean bold){
        TextView t=new TextView(context);t.setText(value);t.setTextSize(size);t.setTextColor(color);
        t.setIncludeFontPadding(false);t.setGravity(Gravity.CENTER_VERTICAL);
        if(bold)t.setTypeface(Typeface.DEFAULT_BOLD);return t;
    }
    TextView single(String s,int size,int color,boolean bold){
        TextView t=text(s,size,color,bold);t.setSingleLine(true);t.setEllipsize(TextUtils.TruncateAt.END);return t;
    }
    void divider(LinearLayout parent){View v=new View(context);v.setBackgroundColor(line);parent.addView(v,-1,1);}
    ImageView icon(int resource,int tint){
        ImageView v=new ImageView(context);v.setImageResource(resource);v.setColorFilter(tint);return v;
    }
    View stripe(long[] parts,int[] palette){
        return new View(context){
            final Paint brush=new Paint(Paint.ANTI_ALIAS_FLAG);
            @Override protected void onDraw(Canvas c){
                int w=getWidth(),h=getHeight();float gap=dp(3);
                long total=0;for(long v:parts)total+=v;
                if(total<=0){brush.setColor(line);c.drawRoundRect(0,0,w,h,dp(5),dp(5),brush);return;}
                Path clip=new Path();clip.addRoundRect(0,0,w,h,dp(5),dp(5),Path.Direction.CW);c.clipPath(clip);
                float x=0;
                for(int i=0;i<parts.length;i++){
                    float width=(w-gap*(parts.length-1))*parts[i]/total;
                    brush.setColor(palette[i]);c.drawRect(x,0,x+width,h,brush);x+=width+gap;
                }
            }
        };
    }
}
