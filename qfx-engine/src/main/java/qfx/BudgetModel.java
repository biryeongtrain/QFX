package qfx;

import java.util.*;

/** Offline oracle for visibility, priority and admission. No allocation or wall-time claims. */
public final class BudgetModel {
    public enum Tier { VANILLA, SAFE, HIGH, SHOW }
    public enum Rank { REQUIRED, PERSONAL, SHARED, AMBIENT }
    public record Candidate(long id, Rank rank, int urgency, double distance,
                            int age, int life, long generation, boolean authorized) {}
    public record Plan(List<Long> mandatory,List<Long> accent,int substitutions){}
    public static Plan decide(Collection<Candidate> input,long generation,Tier tier,boolean pressure){
        var ordered=input.stream().filter(c->c.authorized && generation==c.generation
                && c.age>=0 && c.age<c.life && Double.isFinite(c.distance) && c.distance>=0)
            .sorted(Comparator.comparing(Candidate::rank)
            .thenComparing(Comparator.comparingInt(Candidate::urgency).reversed())
            .thenComparingDouble(Candidate::distance).thenComparingLong(Candidate::id)).toList();
        var seen=new HashSet<Long>();var mandatory=new ArrayList<Long>();var extra=new ArrayList<Long>();
        int dropped=0;
        int limit=switch(tier){case VANILLA,SAFE->0;case HIGH->3;case SHOW->4;};
        if(pressure)limit=Math.min(1,limit);
        for(var c:ordered){
            if(!seen.add(c.id))continue;
            if(c.rank==Rank.REQUIRED){mandatory.add(c.id);continue;}
            if(extra.size()>=limit || c.distance>32 ||
                (c.rank==Rank.AMBIENT && (pressure||tier!=Tier.SHOW||c.distance>12)) ||
                (pressure && c.rank!=Rank.PERSONAL)){dropped++;continue;}
            extra.add(c.id);
        }
        return new Plan(List.copyOf(mandatory),List.copyOf(extra),dropped);
    }
    /** At most one page/tick. Burst of two, refill 0.5/tick, change-only. */
    public static final class Pace {
        private int units=4;
        private long tick=-1, sent=-1;
        public boolean allow(long now, boolean dirty) {
            if(now<0||now<tick)throw new IllegalArgumentException("time");
            if(tick>=0)units=Math.min(4,units+(int)Math.min(4,now-tick));
            tick=now;
            if(!dirty||units<2||sent==now)return false;
            units-=2;sent=now;return true;
        }
    }
}

