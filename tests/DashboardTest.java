package dev.retro.clock;
import java.util.*;
public class DashboardTest {
    public static void main(String[] args){
        Map<String,Object> data=new HashMap<>();data.put("day","today");
        String[] names={"reader","music","video","maps","games"};
        int[] t={86,26,54,38,2}, c={12,5,7,8,1};
        for(int i=0;i<names.length;i++){
            data.put(names[i],t[i]*60000L);data.put("count:"+names[i],(long)c[i]);
        }
        data.put("max:reader",1920000L);
        Dashboard d=new Dashboard("today",data);
        assert d.visits==33 && d.total==206*60000L && d.longest==1920000;
        assert d.ranking(true).get(1).equals("maps") && d.ranking(false).get(1).equals("video");
        assert d.average("reader")==430000 && d.percent("reader")==42;
        assert Arrays.equals(d.segments(),new long[]{5160000,3240000,2280000,1680000});
        Dashboard empty=new Dashboard("tomorrow",data);
        assert empty.apps.isEmpty() && empty.segments().length==0 && empty.average("music")==0;
        assert Dashboard.dark(0,true) && !Dashboard.dark(0,false);
        assert Dashboard.dark(2,false) && !Dashboard.dark(1,true);
        assert Dashboard.duration(5160000).equals("1 小时 26 分钟");
        assert Dashboard.duration(31000).equals("31 秒");
        System.out.println("Dashboard checks passed");
    }
}
