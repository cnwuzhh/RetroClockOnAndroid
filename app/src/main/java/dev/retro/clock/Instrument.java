package dev.retro.clock;

/** Storage IDs are not list indices. ID 3 (retired gong) falls back to the bowl. */
enum Instrument {
    BOWL(0,"颂钵",38,R.raw.bowl,R.drawable.instrument_bowl,R.drawable.mini_bowl,R.drawable.bowl,
            .490f,.565f,.353f),
    TEMPLE(1,"寺钟",48,R.raw.temple,R.drawable.instrument_temple,R.drawable.mini_temple,R.drawable.line_temple,
            .500f,.500f,.282f),
    CHIME(2,"铜磬",34,R.raw.chime,R.drawable.instrument_chime,R.drawable.mini_chime,R.drawable.line_chime,
            .500f,.485f,.365f),
    CRYSTAL(4,"水晶钵",40,R.raw.crystal,R.drawable.instrument_crystal,R.drawable.mini_crystal,R.drawable.line_crystal,
            .500f,.500f,.335f),
    HANDPAN(5,"手碟",32,R.raw.handpan,R.drawable.instrument_handpan,R.drawable.mini_handpan,R.drawable.line_handpan,
            .500f,.454f,.388f),
    PAIR(6,"对铃",12,R.raw.pair,R.drawable.instrument_pair,R.drawable.mini_pair,R.drawable.line_pair,
            .603f,.521f,.259f),
    QIN(7,"古琴",9,R.raw.qin0,R.drawable.instrument_qin,R.drawable.mini_qin,R.drawable.line_qin,
            .500f,.500f,.324f),
    GUIDE(8,"引磬",16,R.raw.guide,R.drawable.instrument_guide,R.drawable.mini_guide,R.drawable.line_guide,
            .524f,.449f,.193f),
    CHURCH(9,"教堂钟",29,R.raw.church,R.drawable.instrument_church,R.drawable.mini_church,R.drawable.line_church,
            .500f,.512f,.292f);

    static final Instrument[] ALL=values();
    private static final int[] STRINGS={R.raw.qin0,R.raw.qin1,R.raw.qin2};
    private static int previous=-1;
    final String label;
    final int id,seconds,sound,art,mini,icon;
    // Fractions of the image square; exclude handles, cords and mallets.
    final float x,y,radius;
    Instrument(int id,String label,int seconds,int sound,int art,int mini,int icon,float x,float y,float radius){
        this.id=id;this.label=label;this.seconds=seconds;this.sound=sound;this.art=art;
        this.mini=mini;this.icon=icon;this.x=x;this.y=y;this.radius=radius;
    }
    static Instrument stored(int id){
        for(Instrument item:ALL)if(item.id==id)return item;
        return BOWL;
    }
    static Instrument get(int index){return index>=0&&index<ALL.length?ALL[index]:BOWL;}
    int nextSound(){
        if(this!=QIN)return sound;
        int next=java.util.concurrent.ThreadLocalRandom.current().nextInt(previous<0?3:2);
        if(previous>=0&&next>=previous)next++;
        previous=next;return STRINGS[next];
    }
}
