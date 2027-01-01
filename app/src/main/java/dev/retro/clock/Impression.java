package dev.retro.clock;

import android.content.SharedPreferences;
import java.util.concurrent.ThreadLocalRandom;

/** One immutable selection per audible home-page strike, shared across rotation. */
final class Impression {
    static final String ENABLED="showCalligraphy";
    // Persisted bit positions: append new characters, never reorder existing ones.
    enum Word {
        JING("靜",318,297,
            new int[]{R.drawable.jing_0,R.drawable.jing_1,R.drawable.jing_2,R.drawable.jing_3,R.drawable.jing_4,R.drawable.jing_5},
            new int[]{R.drawable.jing_soft_0,R.drawable.jing_soft_1,R.drawable.jing_soft_2,R.drawable.jing_soft_3,R.drawable.jing_soft_4,R.drawable.jing_soft_5}),
        DING("定",320,247,
            new int[]{R.drawable.ding_0,R.drawable.ding_1,R.drawable.ding_2,R.drawable.ding_3,R.drawable.ding_4,R.drawable.ding_5},
            new int[]{R.drawable.ding_soft_0,R.drawable.ding_soft_1,R.drawable.ding_soft_2,R.drawable.ding_soft_3,R.drawable.ding_soft_4,R.drawable.ding_soft_5}),
        AN("安",326,244,
            new int[]{R.drawable.an_0,R.drawable.an_1,R.drawable.an_2,R.drawable.an_3,R.drawable.an_4,R.drawable.an_5},
            new int[]{R.drawable.an_soft_0,R.drawable.an_soft_1,R.drawable.an_soft_2,R.drawable.an_soft_3,R.drawable.an_soft_4,R.drawable.an_soft_5}),
        KONG("空",327,218,
            new int[]{R.drawable.kong_0,R.drawable.kong_1,R.drawable.kong_2,R.drawable.kong_3,R.drawable.kong_4,R.drawable.kong_5},
            new int[]{R.drawable.kong_soft_0,R.drawable.kong_soft_1,R.drawable.kong_soft_2,R.drawable.kong_soft_3,R.drawable.kong_soft_4,R.drawable.kong_soft_5});

        final String label;
        final int sealX,sealY;
        final int[] sharp,soft;
        Word(String label,int x,int y,int[] sharp,int[] soft){
            this.label=label;sealX=x;sealY=y;this.sharp=sharp;this.soft=soft;
        }
    }
    static final Word[] WORDS=Word.values();
    static final int ALL_WORDS=(1<<WORDS.length)-1;
    private static final String SELECTION="calligraphyWords",WORD_BAG="wordBag";
    static int selection(SharedPreferences prefs){
        int mask=prefs.getInt(SELECTION,ALL_WORDS)&ALL_WORDS;
        return mask==0?ALL_WORDS:mask;
    }
    static void select(SharedPreferences prefs,int mask){
        mask&=ALL_WORDS;
        if(mask==0||mask==selection(prefs))return;
        // Start a new round without losing the previous word or the style/color bags.
        prefs.edit().putInt(SELECTION,mask).remove(WORD_BAG).apply();
    }
    static final int[][][] PALETTES={
        {
            {0xffdfaf65,0xffffebbe,0xffedbc73,0xffffdea4,0xffdcac65}, // 鎏金
            {0xff8fcbbd,0xffe4fff0,0xff9fd5c8,0xffcdf0d8,0xff88bcac}, // 青玉
            {0xffefa582,0xffffe4c7,0xffffba91,0xffffd8b2,0xffe29b78}, // 暖铜
            {0xffb7cbdc,0xfffcfcff,0xffcbd9e3,0xffedefff,0xffafc6d2}, // 月银
        },
        {
            {0xff142b38,0xff102532,0xff1b3740,0xff0d2029,0xff101a22}, // 松烟
            {0xff224f52,0xff0d434b,0xff164e4d,0xff103539,0xff092e34}, // 黛青
            {0xff263869,0xff162857,0xff1b4070,0xff183358,0xff192946}, // 靛蓝
            {0xff553446,0xff492434,0xff59324c,0xff411e30,0xff3e2234}, // 紫檀
        },
        {
            {0xfffff3d4,0xfffffef3,0xffffefd6,0xffffffef,0xffffedce}, // 月白
            {0xffffda91,0xfffff4d2,0xffffe499,0xffffefba,0xffffe2a8}, // 淡金
            {0xffffdad9,0xfffff4ee,0xffffdfdc,0xffffe9e3,0xffffd7d3}, // 霞粉
            {0xffd3ebff,0xfff6fdff,0xffd8efff,0xffebf8ff,0xffcce7ff}, // 霜蓝
        },
    };
    final Word word;
    final int scene,glyph,palette;
    Impression(int scene,Word word,int glyph,int palette){
        this.word=word;
        this.scene=scene;this.glyph=glyph;this.palette=palette;
    }
    static Impression next(SharedPreferences prefs){
        int scene=Math.max(0,Math.min(PALETTES.length-1,prefs.getInt(BellService.SCENE,0)));
        SharedPreferences.Editor edit=prefs.edit();
        Word word=WORDS[take(prefs,edit,WORD_BAG,selection(prefs))];
        int shape=take(prefs,edit,"glyphBag",(1<<word.sharp.length)-1);
        int color=take(prefs,edit,"inkBag"+scene,(1<<PALETTES[scene].length)-1);
        edit.apply();return new Impression(scene,word,shape,color);
    }
    // Each set bit is a remaining choice. Exclude the last pick only on a round boundary.
    private static int take(SharedPreferences prefs,SharedPreferences.Editor edit,String key,int all){
        int remaining=prefs.getInt(key,0)&all;
        int choices=remaining;
        if(remaining==0){
            remaining=all;choices=all;
            int previous=prefs.getInt(key+"Last",-1);
            if(previous>=0&&previous<32&&Integer.bitCount(all)>1)choices&=~(1<<previous);
        }
        int skip=ThreadLocalRandom.current().nextInt(Integer.bitCount(choices));
        while(skip-->0)choices&=choices-1;
        int pick=Integer.numberOfTrailingZeros(choices);
        edit.putInt(key,remaining&~(1<<pick)).putInt(key+"Last",pick);
        return pick;
    }
}
