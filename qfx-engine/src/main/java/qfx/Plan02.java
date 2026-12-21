package qfx;

import java.util.*;
import static qfx.BudgetModel.Tier;

/** Per-viewer admission policy. Capacities are content-specific. */
public final class Plan02 {
    public record Limits(int heroes,int medium,int weatherQuads,int burstQuads,int reflectionSteps,int parts,int slots) {}
    public static Limits limits(Tier t) {
        return switch(t){
            case VANILLA -> new Limits(0,0,0,0,0,0,0);
            case SAFE -> new Limits(0,0,0,0,0,12,0);
            case HIGH -> new Limits(2,14,2048,512,12,24,3);
            case SHOW -> new Limits(3,13,4096,1024,22,32,4);
        };
    }
    public record Actor(long id,long generation,boolean authorized,boolean focal,double distance) {}
    public record Frame(List<Long> hero,List<Long> medium,List<Long> simple,int weather,int burst,int steps,int slots) {}
    // Static prototypes use a tint slot on the carrier. RGB = clip ID, start phase, parity.
    public static int word(int clip,long tick,int seq) {
        if(clip<1||clip>254||tick<0)throw new IllegalArgumentException("clip or tick");
        return (clip<<16)|(Math.floorMod(tick,24000)<<1)|(seq&1);
    }
    public static int age(int rgb,long tick) {
        int t=(rgb>>>1)&32767;
        if(t>=24000||(rgb>>>16)<1||(rgb>>>16)>254||tick<0)return -1;
        return Math.floorMod(Math.floorMod(tick,24000)-t,24000);
    }
    /** This hash fixes the ordered subset across emitter LOD changes. */
    public static int particleId(int seed,int index) {
        int x=seed+index*0x9e3779b9;
        x=(x^(x>>>16))*0x7feb352d; x=(x^(x>>>15))*0x846ca68b; return x^(x>>>16);
    }
    public static Frame plan(Collection<Actor> requests,long generation,Tier tier,
            boolean sceneBusy,boolean serverPressure,boolean wet,boolean reduceMotion){
        var cap=limits(tier);
        int h=cap.heroes, m=cap.medium, w=cap.weatherQuads, b=cap.burstQuads, r=wet?cap.reflectionSteps:0;
        if(sceneBusy){w/=2;b/=2;r=Math.min(8,r);}
        if(serverPressure){h=Math.min(1,h);m=Math.min(2,m);b=Math.min(128,b);w=0;r=0;}
        if(reduceMotion){b=0;w=0;}
        var eligible=requests.stream().filter(a->a.authorized&&a.generation==generation&&
            a.distance>=0&&Double.isFinite(a.distance)).sorted(
            Comparator.comparing(Actor::focal).reversed().thenComparingDouble(Actor::distance)
            .thenComparingLong(Actor::id)).toList();
        Set<Long> seen=new HashSet<>();
        List<Long> hero=new ArrayList<>(),medium=new ArrayList<>(),simple=new ArrayList<>();
        for(var a:eligible)if(seen.add(a.id)){
            if(a.distance<=12&&hero.size()<h)hero.add(a.id);
            else if(a.distance<=32&&medium.size()<m)medium.add(a.id);
            else simple.add(a.id);
        }
        return new Frame(List.copyOf(hero),List.copyOf(medium),List.copyOf(simple),w,b,r,serverPressure?Math.min(1,cap.slots):cap.slots);
    }
    public static final class Guard {
        private int bad,good;
        private boolean pressure;
        public boolean observe(double p95ms) {
            if(!Double.isFinite(p95ms)||p95ms<0)throw new IllegalArgumentException("sample");
            bad=p95ms>40?bad+1:0;good=p95ms<34?good+1:0;
            if(bad>=2)pressure=true;
            if(good>=5)pressure=false;
            return pressure;
        }
    }
}

