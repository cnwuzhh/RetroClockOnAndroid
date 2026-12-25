package dev.retro.clock;

import java.util.*;

/** One local-day snapshot. Changing the list sort never changes the color order. */
final class Dashboard {
    final Meter meter;
    final List<String> apps=new ArrayList<>();
    long total, visits, longest;

    Dashboard(String date,Map<String,?> saved){
        meter=new Meter(date,0);
        meter.restore(saved);
        for(Map.Entry<String,Long> entry:meter.totals.entrySet()){
            if(entry.getValue()<=0) continue;
            String key=entry.getKey();
            apps.add(key);
            total+=entry.getValue();
            visits+=count(key);
            longest=Math.max(longest,max(key));
        }
        apps.sort(Comparator.comparingLong(this::time).reversed().thenComparing(Comparator.naturalOrder()));
    }
    long time(String key){return meter.totals.getOrDefault(key,0L);}
    long max(String key){return meter.longest.getOrDefault(key,0L);}
    long count(String key){return meter.counts.getOrDefault(key,0L);}
    long average(String key){return count(key)==0?0:time(key)/count(key);}
    int percent(String key){return total==0?0:Math.round(100f*time(key)/total);}
    List<String> ranking(boolean byCount){
        List<String> sorted=new ArrayList<>(apps);
        if(byCount)sorted.sort(Comparator.comparingLong(this::count).reversed());
        return sorted;
    }
    long[] segments(){
        long[] parts=new long[Math.min(4,apps.size())];
        for(int i=0;i<apps.size();i++)parts[Math.min(3,i)]+=time(apps.get(i));
        return parts;
    }
    static boolean dark(int choice,boolean systemDark){return choice==0?systemDark:choice==2;}
    static String duration(long ms){
        if(ms<1000)return ms>0?"不足 1 秒":"0 分钟";
        if(ms<60000)return ms/1000+" 秒";
        long minutes=ms/60000;
        return (minutes>=60?minutes/60+" 小时 ":"")+minutes%60+" 分钟";
    }
}
