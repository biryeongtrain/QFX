package qfx;
import java.util.*;
import qfx.BudgetModel.Tier;
import static qfx.Plan02.*;
public class Check02{
 static int n;
 static void check(boolean v){if(!v)throw new AssertionError("check "+(1+n));n++;}
 public static void main(String[] args){
    for(int tick=0;tick<24000;tick++){
        int rgb=word(1+tick%254,tick,tick);
        check((rgb>>>16)==1+tick%254&&(rgb&1)==(tick&1));
        check(age(rgb,tick+17)==17);
    }
    check(age(0,100)==-1 && age(0x01ffff,500)==-1);
    check(age(word(201,23999,0),24000)==1);
    var a=new ArrayList<Actor>();
    for(int i=0;i<40;i++)a.add(new Actor(i,7,true,i==10,i));
    a.add(new Actor(100,7,false,true,0));
    a.add(new Actor(101,6,true,true,0));
    var base=plan(a,7,Tier.HIGH,false,false,true,false);
    check(base.hero().equals(List.of(10L,0L))&&base.medium().size()==14&&base.simple().size()==24);
    for(int i=0;i<100;i++){
        Collections.shuffle(a,new Random(i));
        check(base.equals(plan(a,7,Tier.HIGH,false,false,true,false)));
    }
    for(Tier t:Tier.values()){
        for(int i=0;i<16;i++){
            boolean busy=(i&1)>0, guard=(i&2)>0,wet=(i&4)>0, quiet=(i&8)>0;
            var f=plan(a,7,t,busy,guard,wet,quiet);
            var ids=new HashSet<Long>();ids.addAll(f.hero());ids.addAll(f.medium());ids.addAll(f.simple());
            check(ids.size()==40&&!ids.contains(100L)&&!ids.contains(101L));
            check(f.hero().size()<=limits(t).heroes()&&f.medium().size()<=limits(t).medium());
            if(quiet)check(f.weather()==0&&f.burst()==0);
            if(guard||!wet)check(f.steps()==0);
            if(guard)check(f.slots()<=1&&f.weather()==0);
        }
    }
    var guard=new Guard();
    check(!guard.observe(41)&&guard.observe(42)&&guard.observe(37));
    for(int i=0;i<4;i++)check(guard.observe(33));
    check(!guard.observe(33));
    var ids=new HashSet<Integer>();
    for(int i=0;i<4096;i++)check(ids.add(particleId(263,i)));
    System.out.println("HIGH / 40 authorized actors / 2 filtered / "+base);
    System.out.println("PASS 0.2 assertions="+n);
 }
}

