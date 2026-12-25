package dev.retro.clock;

import java.util.HashMap;
import java.util.Map;

final class Meter {
    final Map<String,Long> totals=new HashMap<>();
    final Map<String,Long> counts=new HashMap<>(), longest=new HashMap<>();
    private long todaySession;
    String app, day;
    void restore(Map<String,?> values){
        if(!day.equals(values.get("day"))) return;
        values.forEach((k,v)->{
            if(!(v instanceof Long)) return;
            if(k.startsWith("count:")) counts.put(k.substring(6),(Long)v);
            else if(k.startsWith("max:")) longest.put(k.substring(4),(Long)v);
            else totals.put(k,(Long)v);
        });
    }
    long sum(){long result=0; for(long t:totals.values()) result+=t; return result;}
    int share(String key){long all=sum();return all==0?0:Math.round(100f*totals.getOrDefault(key,0L)/all);}
    long session, last;
    Meter(String day,long now){this.day=day;last=now;}
    long total(){return app==null?0:totals.getOrDefault(app,0L);}
    void update(String next,long now,String date,long sinceMidnight){
        long delta=Math.max(0,now-last); last=now;
        if(app!=null) session+=delta;
        if(!date.equals(day)){
            day=date; totals.clear(); counts.clear(); longest.clear(); todaySession=0;
            if(app!=null) counts.put(app,1L);
            delta=Math.min(delta,sinceMidnight);
        }
        if(app!=null){
            totals.put(app,total()+delta);
            todaySession+=delta;
            longest.put(app,Math.max(longest.getOrDefault(app,0L),todaySession));
        }
        if(!java.util.Objects.equals(app,next)){
            session=todaySession=0;
            if(next!=null) counts.put(next,counts.getOrDefault(next,0L)+1);
        }
        app=next;
    }
}
