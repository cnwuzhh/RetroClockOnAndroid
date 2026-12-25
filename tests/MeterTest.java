package dev.retro.clock;
public class MeterTest {
    public static void main(String[] args){
        Meter m=new Meter("A",0);
        m.update("video",100,"A",100);
        m.update("video",3100,"A",3100);
        assert m.session==3000 && m.total()==3000;
        m.update("mail",4100,"A",4100);
        assert m.session==0 && m.total()==0;
        m.update("video",5100,"A",5100);
        assert m.total()==4000 && m.totals.get("mail")==1000;
        m.update(null,6100,"A",6100);
        m.update("video",99900,"A",99900);
        assert m.session==0 && m.total()==5000;
        assert m.counts.get("video")==3 && m.longest.get("video")==4000;
        assert m.sum()==6000 && m.share("video")==83;
        m.update("video",100400,"B",200);
        assert m.session==500 && m.total()==200 && m.totals.size()==1;
        assert m.counts.get("video")==1 && m.longest.get("video")==200;
        assert m.share("video")==100 && m.counts.size()==1;
        Meter r=new Meter("B",0);
        java.util.Map<String,Object> data=new java.util.HashMap<>();
        data.put("day","B");data.put("video",200L);
        r.restore(data);assert r.sum()==200 && r.counts.isEmpty();
        data.put("count:video",1L);data.put("max:video",200L);
        r.restore(data);r.update("video",20,"B",220);
        assert r.sum()==200 && r.counts.get("video")==2 && r.longest.get("video")==200;
        r.update("video",720,"B",920);
        assert r.counts.get("video")==2 && r.longest.get("video")==700;
        System.out.println("Meter checks passed");
    }
}
