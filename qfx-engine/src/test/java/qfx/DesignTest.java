package qfx;

import java.util.*;
import qfx.VisualApi.Point;
import qfx.SignalV1.*;
import qfx.BudgetModel.*;
import static qfx.BudgetModel.decide;

public class DesignTest {
    private static int checks;
    static void test(boolean value){ if(!value)throw new AssertionError("check "+(checks+1)); checks++; }
    static void rejected(Runnable r){
        try{r.run();}catch(IllegalArgumentException expected){checks++;return;}
        throw new AssertionError("invalid value accepted");
    }
    static Fx fx(Point p,int start){return new Fx(1,0x23,7,start,8,p,p,127,255,384,200,43,1,0);}
    static Candidate sample(long id,Rank r,int priority,double distance){
        return new Candidate(id,r,priority,distance,0,4,3,true);
    }
    public static void main(String[] args){
        var a=new Anchor(-2,-64,11);var f=fx(new Point(-31.125,-63,179.5),23999);
        var bytes=SignalV1.encode(a,Map.of(0,f,3,f));
        test(bytes.length==120&&SignalV1.colors(bytes).size()==40);
        test(SignalV1.colors(bytes).getFirst()==0x514601);
        test(SignalV1.decode(bytes,23998).isEmpty());
        test(SignalV1.decode(bytes,0).get(3).equals(f));
        test(SignalV1.decode(bytes,6).size()==2);
        test(SignalV1.decode(bytes,7).isEmpty());
        System.out.println("example_hex="+HexFormat.of().formatHex(bytes));
        bytes[16]^=4;test(SignalV1.decode(bytes,0).keySet().equals(Set.of(3)));
        bytes[0]=0;test(SignalV1.decode(bytes,0).isEmpty());
        rejected(()->SignalV1.encode(a,Map.of(4,f)));
        rejected(()->SignalV1.encode(a,Map.of(0,fx(new Point(992,-64,176),0))));
        rejected(()->new Point(Double.NaN,0,0));
        var rng=new Random(263);
        for(int i=0;i<10000;i++){
            var o=new Anchor(rng.nextInt(-1874900,1874901),rng.nextInt(-80,300),rng.nextInt(-1874900,1874901));
            var p=new Point(o.chunkX()*16.0+rng.nextDouble(-512,512),o.y()+rng.nextDouble(-200,200),
                o.chunkZ()*16.0+rng.nextDouble(-512,512));
            var entry=fx(p,i%24000);var snap=SignalV1.encode(o,Map.of(i%4,entry));
            var q=SignalV1.decode(snap,i).get(i%4).a();
            test(Math.max(Math.abs(q.x()-p.x()),Math.max(Math.abs(q.y()-p.y()),Math.abs(q.z()-p.z())))<=1.0/64);
        }
        var inputs=new ArrayList<>(List.of(sample(1,Rank.REQUIRED,1,90),sample(2,Rank.PERSONAL,2,4),
            sample(3,Rank.SHARED,3,8),sample(4,Rank.SHARED,1,15),sample(5,Rank.AMBIENT,4,3),
            sample(6,Rank.SHARED,1,44),sample(3,Rank.SHARED,3,8),
            new Candidate(7,Rank.REQUIRED,2,12,1,2,1,true),new Candidate(8,Rank.REQUIRED,2,12,1,2,3,false),
            new Candidate(9,Rank.PERSONAL,5,1,2,2,3,true)));
        for(int i=0;i<100;i++){
            Collections.shuffle(inputs,rng);
            for(Tier t:Tier.values()){
                var out=decide(inputs,3,t,false);
                test(out.mandatory().equals(List.of(1L)));
                test(out.accent().equals(switch(t){
                    case VANILLA,SAFE->List.of();case HIGH->List.of(2L,3L,4L);case SHOW->List.of(2L,3L,4L,5L);
                }));
            }
            test(decide(inputs,3,Tier.SHOW,true).accent().equals(List.of(2L)));
        }
        for(int viewers:new int[]{1,4,16,40}){
            long sent=0,baseline=0;
            for(int n=0;n<viewers;n++){
                var pace=new Pace();
                for(int i=0;i<1200;i++){
                    if(pace.allow(i,true))sent++;
                    test(!pace.allow(i,true));
                    baseline++;
                }
                test(!pace.allow(1220,false));
            }
            test(sent==601L*viewers);
            System.out.printf("synthetic viewers=%d ticks=1200 pages=%d metadata_B=%d baseline_512x20_B=%d%n",
                viewers,sent,sent*191,baseline*2080);
        }
        System.out.println("PASS assertions="+checks);
    }
}

