package dev.retro.clock;

/** Persisted by position since v1.5: only append entries, never reorder. */
enum Instrument {
    BOWL("颂钵",38,R.raw.bowl,R.drawable.instrument_bowl,R.drawable.mini_bowl,R.drawable.bowl),
    TEMPLE("寺钟",48,R.raw.temple,R.drawable.instrument_temple,R.drawable.mini_temple,R.drawable.line_temple),
    CHIME("铜磬",34,R.raw.chime,R.drawable.instrument_chime,R.drawable.mini_chime,R.drawable.line_chime),
    GONG("铜锣",44,R.raw.gong,R.drawable.instrument_gong,R.drawable.mini_gong,R.drawable.line_gong),
    CRYSTAL("水晶钵",40,R.raw.crystal,R.drawable.instrument_crystal,R.drawable.mini_crystal,R.drawable.line_crystal),
    HANDPAN("手碟",32,R.raw.handpan,R.drawable.instrument_handpan,R.drawable.mini_handpan,R.drawable.line_handpan);

    static final Instrument[] ALL=values();
    final String label;
    final int seconds,sound,art,mini,icon;
    Instrument(String label,int seconds,int sound,int art,int mini,int icon){
        this.label=label;this.seconds=seconds;this.sound=sound;this.art=art;this.mini=mini;this.icon=icon;
    }
    static Instrument get(int index){return index>=0&&index<ALL.length?ALL[index]:BOWL;}
}
