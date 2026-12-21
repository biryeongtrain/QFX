package qfx;

import java.util.*;
import static java.lang.Math.*;

/** A deterministic, server-authoritative encounter. Units are blocks, game ticks and raid HP. */
final class Requiem {
    enum Role {
        BLADE("칼날",110,9.3,16,10,148), GUARD("수문",155,10,14,12,204), CANTOR("성가",98,18,12,12,184);
        final String label;
        final int life,damage,cadence,skillTicks;
        final double reach;
        Role(String label,int life,double reach,int damage,int cadence,int skillTicks){
            this.label=label;this.life=life;this.damage=damage;this.cadence=cadence;this.skillTicks=skillTicks;this.reach=reach;
        }
    }
    // Wire order is shared with the baked skeleton, danger field and encounter tests.
    enum Move {
        PURSUIT(16,0,"추격"),
        SWEEP(74,42,"초승달  ·  등 뒤로"),
        LANCE(62,30,"종침 돌진  ·  옆으로"),
        CORE(86,51,"도약 낙종  ·  바깥으로"),
        RIM(88,54,"해무리  ·  중앙으로"),
        STAR(92,58,"여섯 갈래  ·  틈으로"),
        SEALS(200,170,"네 종의 봉인"),
        BROKEN(100,0,"균열  ·  피해 2배"),
        RISE(104,65,"일식  ·  두 번째 서약"),
        RETURN(88,28,"삼연참  ·  앞 뒤 앞"),
        WHEEL(124,40,"시계탑  ·  네 번 회전"),
        METEOR(94,62,"유성  ·  원에서 이탈"),
        KNELL(140,116,"절명종  ·  집중 공격"),
        DEATH(150,44,"마지막 여운"),
        INTRO(108,70,"잠든 종지기"),
        GAP(76,44,"두 겹의 재  ·  중간 고리");
        final int length,beat;
        final String label;
        Move(int length,int beat,String name){this.length=length;this.beat=beat;label=name;}
        int nextHit(int age){
            if(this==RETURN&&age>28)return age<=46?46:64;
            if(this==WHEEL&&age>40)return min(100,40+20*((age-21)/20));
            return beat;
        }
    }
    private static final Move[][] PATTERNS={
        {Move.SWEEP,Move.LANCE,Move.CORE,Move.RETURN,Move.RIM,Move.STAR,Move.METEOR},
        {Move.RETURN,Move.METEOR,Move.GAP,Move.LANCE,Move.WHEEL,Move.CORE,Move.STAR,Move.RIM},
        {Move.WHEEL,Move.RETURN,Move.STAR,Move.GAP,Move.METEOR,Move.LANCE,Move.CORE,Move.RIM}};
    static final int[] TRAVEL={0,9,12,14,14,14,0,0,0,7,9,7,0,0,0,12};
    static final int SIP_TICKS=66;
    static final int ENRAGE=20*360;
    static final String[] BELLS={"북","동","남","서"};
    static final Point[] POSTS={new Point(0,-13),new Point(13,0),new Point(0,13),new Point(-13,0)};
    record Point(double x,double z){
        boolean inside(double u,double v,double r){return (u-x)*(u-x)+(v-z)*(v-z)<=r*r;}
    }
    static final class Fighter {
        final Role role;
        final int team;
        double x,z,vx,vz;
        void track(double px,double pz){
            vx=.62*vx+.38*clamp(px-x,-.28,.28);
            vz=.62*vz+.38*clamp(pz-z,-.28,.28);
            x=px;z=pz;
        }
        int hp,stamina=100,flasks=3,dodgeUntil,rollReady,swingReady,skillReady,sipReady,wardUntil;
        int combo,damage,evades,drinks,revives,healing,guarded,rescue,lastHit=-100,contribution;
        int lastFront=-1,previousWave=-1;
        double previousDistance;
        boolean gone;
        Fighter wardSource;
        int prevented;
        Fighter(Role role,int team){
            this.role=role;this.team=team;hp=role.life;
        }
        boolean alive(){return !gone&&hp>0;}
        boolean nearby(Fighter f,double r){return hypot(x-f.x,z-f.z)<=r;}
        int heal(int n){int gain=min(n,role.life-hp);hp+=gain;return gain;}
    }
    enum Result { FIGHTING, VICTORY, WIPE, SILENCE, RAGE }
    Move move=Move.INTRO;
    Result result=Result.FIGHTING;
    final List<Fighter> members;
    final int size,maxHp,required,posts,breakMax;
    final boolean open;
    final int[] charge=new int[4],standing=new int[4];
    final List<Point> marks=new ArrayList<>();
    private final Random rng;
    int hp,phase=1,age,tick,direction,shields,step,serial=1,sand,failures;
    int lastThunder=-1,stuns,lastSeal=-1;
    private Fighter anchor,focus;
    private Move intent;
    private int strides;
    int[][][] path;
    double bossX,bossZ,bossY=2.68,tipX,tipY,tipZ;
    double rootX,rootZ,zoneX,zoneZ;
    Flight flight=Flight.HOME;
    int source=-1,sourceAge,sourceFrame;
    int target(){return focus==null?-1:members.indexOf(focus);}
    private double bone(int clip,double frame,int axis){
        return sample(path,clip,frame,axis);
    }
    static double sample(int[][][] path,int clip,double frame,int axis){
        int i=min(119,(int)frame);
        int[][] samples=path[clip];
        return (samples[i][axis]*(i+1-frame)+samples[i+1][axis]*(frame-i))/2048.;
    }
    static final int RUN_CYCLE=16; // Additional pose bank. Wire move IDs stay 0..15.
    private int poseIndex(Move clip){
        return clip==Move.PURSUIT&&flight.runningStart()?RUN_CYCLE:clip.ordinal();
    }
    private double joint(int axis){
        double value=bone(poseIndex(move),120.*age/move.length,axis);
        if(flight.runningStart()&&move!=Move.PURSUIT&&source<0&&age<8){
            double blend=Flight.ease(age,0,8);
            return value*blend+(1.-blend)*bone(Move.PURSUIT.ordinal(),120,axis);
        }
        if(source<0||age>=6)return value;
        double w=Flight.ease(age,0,6);
        return value*w+(1-w)*bone(poseIndex(CLIPS[source]),120.*sourceAge/CLIPS[source].length,axis);
    }
    private static final Move[] CLIPS=Move.values();
    private void follow(){
        rootX=flight.x()+flight.dx(move,age);
        rootZ=flight.z()+flight.dz(move,age);
        if(path==null){bossX=rootX;bossZ=rootZ;return;}
        double angle=flight.yaw(move,age),c=cos(angle),s=sin(angle);
        double x=joint(0),z=joint(2);
        bossX=rootX+x*c+z*s;bossZ=rootZ+z*c-x*s;bossY=joint(1);
        x=joint(3);z=joint(5);
        tipX=rootX+x*c+z*s;tipZ=rootZ+z*c-x*s;tipY=joint(4);
    }
    // Fixed after the tell. Global rituals, seals and individually marked meteors use arena space.
    static Point origin(Move move,Flight flight,int beat,int[][][] path){
        if(move==Move.RIM||move==Move.GAP||move==Move.KNELL||move==Move.METEOR)return new Point(0,0);
        int at=move==Move.LANCE?0:beat;
        double px=flight.x()+flight.dx(move,at),pz=flight.z()+flight.dz(move,at);
        if(move==Move.CORE&&path!=null){
            double f=120.*beat/move.length,a=flight.to()*Flight.ANGLE;
            double x=sample(path,3,f,3),z=sample(path,3,f,5);
            px+=x*cos(a)+z*sin(a);pz+=z*cos(a)-x*sin(a);
        }
        return new Point(px,pz);
    }
    private void zone(int beat){
        Point p=origin(move,flight,beat,path);
        zoneX=p.x();zoneZ=p.z();
    }
    private int threatUntil;
    Requiem(List<Role> party,boolean open,long seed){
        size=party.size();
        if(size>30||size<(open?2:20))throw new IllegalArgumentException("party size");
        this.open=open;
        maxHp=hp=(open?2680:3450)*size;
        breakMax=(open?59:81)*size;
        posts=min(4,size);
        required=max(1,(int)ceil(size*.125));
        sand=max(1,(size+3)/4);
        rng=new Random(seed);
        List<Fighter> people=new ArrayList<>(size);
        for(int i=0;i<size;i++)people.add(new Fighter(party.get(i),i%4));
        members=List.copyOf(people);
    }
    boolean fighting(){return result==Result.FIGHTING;}
    boolean vulnerable(){return fighting()&&move!=Move.INTRO&&move!=Move.RISE&&move!=Move.SEALS;}
    int live(){int n=0;for(var f:members)if(f.alive())n++;return n;}
    boolean roll(Fighter f){
        if(!f.alive()||!fighting()||tick<f.rollReady||f.stamina<30)return false;
        f.stamina-=30;f.dodgeUntil=tick+9;f.rollReady=tick+16;return true;
    }
    boolean sip(Fighter f){
        if(!f.alive()||!fighting()||f.flasks<=0||tick<f.sipReady||f.hp==f.role.life)return false;
        f.hp+=min(f.role.life-f.hp,62);f.flasks--;f.drinks++;f.sipReady=tick+SIP_TICKS;return true;
    }
    boolean aim(Fighter f,double lookX,double lookZ){
        double x=bossX-f.x,z=bossZ-f.z,r=hypot(x,z);
        return r<=f.role.reach&&(r<2.4||x*lookX+z*lookZ>.56*r);
    }
    int strike(Fighter f,double lookX,double lookZ){
        if(!vulnerable()||!f.alive()||f.stamina<9||tick<f.swingReady||!aim(f,lookX,lookZ))return 0;
        f.stamina-=9;f.combo=tick-f.lastHit>27?1:f.combo%3+1;
        f.swingReady=tick+f.role.cadence;f.lastHit=tick;
        return damage(f,f.role.damage+(f.combo==3?9:0));
    }
    boolean skill(Fighter f,double dx,double dz){
        if(!f.alive()||!fighting()||tick<f.skillReady||move==Move.INTRO||f.stamina<18)return false;
        switch(f.role){
            case BLADE -> {
                if(!vulnerable()||!aim(f,dx,dz))return false;
                damage(f,80);
            }
            case GUARD -> {
                for(var g:members)if(g.alive()&&f.nearby(g,6.5)){
                    g.wardUntil=tick+53;g.wardSource=f;
                }
                anchor=f;threatUntil=tick+130;
            }
            case CANTOR -> {
                for(var g:members)if(g.alive()&&f.nearby(g,8))f.healing+=g.heal(35);
            }
        }
        f.skillReady=tick+f.role.skillTicks;
        f.stamina-=18;
        return true;
    }
    private int damage(Fighter f,int n){
        if(move==Move.KNELL){
            n=min(n,shields);shields-=n;
            if(shields<=0){stuns++;enter(Move.BROKEN);}
        }else{
            if(move==Move.BROKEN)n*=2;
            int stop=phase==1?maxHp*65/100:phase==2?maxHp*32/100:0;
            n=min(n,hp-stop);hp-=n;
            if(hp==0){result=Result.VICTORY;enter(Move.DEATH);}
            else if(hp==stop)enter(phase==1?Move.SEALS:Move.KNELL);
        }
        f.damage+=n;
        return n;
    }
    private int scaled(int n){return open?(3*n+3)/4:n;}
    void hurt(Fighter f,int n,boolean avoidable){
        if(!f.alive()||!fighting())return;
        if(avoidable&&tick<f.dodgeUntil){f.evades++;return;}
        int base=scaled(n);
        if(avoidable&&tick<f.wardUntil){
            n=(n+3)/4;f.guarded++;
            if(f.wardSource!=null&&f.wardSource!=f)f.wardSource.prevented+=base-scaled(n);
        }
        n=scaled(n);
        f.hp=max(0,f.hp-n);
        if(f.hp==0)f.rescue=0;
    }

    // Position is measured in the same rotated bind plane as vDanger. Damage is once per beat.
    boolean dangerous(double x,double z,int at){
        x-=zoneX;z-=zoneZ;
        double r=hypot(x,z);
        double a=atan2(x,z)-direction*Flight.ANGLE;
        return switch(move){
            case SWEEP,RETURN -> r<=14&&cos(a-(move==Move.RETURN&&at==46?PI:0))>=cos(1.21);
            case LANCE -> abs(r*sin(a))<=2.6&&r*cos(a)>=-1e-7&&r*cos(a)<=21.40001;
            case CORE -> r<=11.5;
            case RIM -> r>=8.5;
            case GAP -> r<=8||r>=14;
            case STAR,WHEEL -> {
                int n=move==Move.STAR?3:2;
                if(move==Move.WHEEL)a-=(at-40)/20*(PI/8.);
                yield r<=21.4&&r*abs(sin(a-rint(a*n/PI)*PI/n))<=1.85;
            }
            case METEOR -> {
                boolean hit=false;for(var mark:marks)if(mark.inside(x,z,3.65)){hit=true;break;}yield hit;
            }
            default -> false;
        };
    }
    // The shader and the CPU use identical normalized flight distance and falloff.
    int waveBeat(){
        if(move==Move.RETURN&&age>=46)return age>=64?64:46;
        if(move==Move.WHEEL&&age>=40)return min(100,40+(age-40)/20*20);
        return move.beat;
    }
    static double progress(int age,int length){
        double u=clamp((double)age/length,0,1);
        return u*(1.44-.44*u);
    }
    double waveDistance(double x,double z){
        x-=zoneX;z-=zoneZ;
        double r=hypot(x,z);
        return switch(move){
            case SWEEP,RETURN -> r/14.;
            case LANCE -> (x*sin(direction*Flight.ANGLE)+z*cos(direction*Flight.ANGLE))/21.4;
            case CORE -> r/11.5;
            case RIM -> (21.4-r)/12.9;
            case GAP -> r<11?r/8.:(21.4-r)/7.4;
            case METEOR -> {
                double d=Double.POSITIVE_INFINITY;
                for(var mark:marks)d=min(d,hypot(x-mark.x,z-mark.z));
                yield d/3.65;
            }
            default -> r/21.4;
        };
    }
    private void wave(){
        int beat=waveBeat(),duration=TRAVEL[move.ordinal()],elapsed=age-beat;
        if(elapsed<0||elapsed>duration)return;
        if(elapsed==0){
            lastThunder=tick;
            zone(beat);
        }
        int damage=switch(move){
            case WHEEL->32;
            case METEOR,CORE,GAP->68;
            case RETURN->36;
            case LANCE->47;
            default->53;
        };
        int key=tick-elapsed;
        double head=progress(elapsed,duration),prior=progress(elapsed-1,duration);
        for(var f:members)if(f.alive()&&f.lastFront!=key){
            double d=waveDistance(f.x,f.z);
            boolean crossed=elapsed==0||d>=prior-.00001||(f.previousWave==key&&f.previousDistance>prior);
            f.previousWave=key;f.previousDistance=d;
            if(crossed&&d<=head+.00001&&dangerous(f.x,f.z,beat)){
                f.lastFront=key;
                hurt(f,damage+5*(phase-1),true);
            }
        }
    }
    private void bells(){
        Arrays.fill(standing,0);
        for(var f:members)if(f.alive())for(int i=0;i<posts;i++){
            if(POSTS[i].inside(f.x,f.z,3)){
                standing[i]++;if(charge[i]<40)f.contribution++;break;
            }
        }
        for(int i=0;i<posts;i++)if(charge[i]<40){
            charge[i]=standing[i]>=required?charge[i]+1:max(0,charge[i]-1);
            if(charge[i]==40)lastSeal=tick;
        }
        if(age==170){
            int dark=posts-lit();
            lastThunder=tick;
            if(dark==0){for(var f:members)if(f.alive()){f.heal(32);f.flasks=min(3,f.flasks+1);}return;}
            failures++;
            for(var f:members)hurt(f,58*dark,false);
            if(dark>=2)result=Result.SILENCE;
        }
    }
    int lit(){int n=0;for(int i=0;i<posts;i++)if(charge[i]>=40)n++;return n;}
    private void rescue(){
        for(var f:members)if(!f.gone&&f.hp==0&&sand>0){
            Fighter aid=null;
            for(var g:members)if(g.alive()&&g.nearby(f,2.5)){aid=g;break;}
            if(aid==null){f.rescue=0;continue;}
            if(++f.rescue>=(aid.role==Role.CANTOR?28:52)){
                f.hp=f.role.life*3/5;f.rescue=0;f.dodgeUntil=tick+44;aid.revives++;sand--;
            }
        }
    }
    void advance(){
        if(!fighting())return;
        age++;tick++;follow();
        if(tick>=ENRAGE){result=Result.RAGE;return;}
        for(var f:members)if(f.alive()&&f.stamina<100)f.stamina++;
        if(move==Move.SEALS&&age<=170)bells();
        else if(move==Move.KNELL&&age==116&&shields>0)result=Result.SILENCE;
        else if(TRAVEL[move.ordinal()]>0)wave();
        else if(age==move.beat&&age>0)lastThunder=tick;
        if(!fighting())return;
        if(live()==0){result=Result.WIPE;return;}
        if(sand>0)rescue();
        if(age>=move.length){
            if(move==Move.SEALS){phase=2;step=0;enter(Move.RISE);}
            else if(move==Move.PURSUIT)pursue(intent);
            else if(move==Move.RISE&&lit()==posts){stuns++;enter(Move.BROKEN);}
            else {
                Move[] deck=PATTERNS[phase-1];
                if(step>0&&step%deck.length==0&&phase==3){enter(Move.KNELL);step++;}
                else pursue(deck[step++%deck.length]);
            }
        }
    }
    private Fighter select(Move next){
        if(anchor!=null&&anchor.alive()&&threatUntil>tick)return anchor;
        Fighter chosen=null;
        double best=-Double.MAX_VALUE;
        boolean dive=next==Move.LANCE||next==Move.CORE||next==Move.STAR;
        for(var f:members)if(f.alive()){
            double range=hypot(f.x-rootX,f.z-rootZ);
            double score=(dive?range:.47*range)+rng.nextDouble()*5;
            // Alternate flanks unless a guard actively holds threat.
            if(f==focus)score-=6;
            if(dive){
                double opposite=-(rootX*f.x+rootZ*f.z);
                score+=clamp(opposite*.035,-3.,5.);
            }
            if(score>best){chosen=f;best=score;}
        }
        return chosen;
    }
    private void pursue(Move next){
        if(intent==null){focus=select(next);strides=0;intent=next;}
        if(focus==null||!focus.alive()||(anchor!=null&&anchor.alive()&&threatUntil>tick))focus=select(intent);
        if(focus==null){result=Result.WIPE;return;}
        double range=hypot(focus.x-rootX,focus.z-rootZ);
        double stop=switch(intent){
            case LANCE -> 19;
            case CORE -> 24;
            case SWEEP,RETURN -> 6;
            case RIM,GAP,METEOR -> 8;
            default -> 10;
        };
        // Sample the live player again between strides. Never steer an attack after its tell.
        if(range>stop+1&&strides<4){
            strides++;enter(Move.PURSUIT);return;
        }
        Move attack=intent;intent=null;
        if(anchor==focus)anchor=null; // A guard draws the next committed attack once.
        enter(attack);
    }
    private void enter(Move next){
        boolean cut=next==Move.SEALS||next==Move.KNELL||next==Move.BROKEN||next==Move.DEATH;
        int heading=(int)round(flight.yaw(move,age)/Flight.ANGLE)&127;
        source=cut&&(move==Move.PURSUIT||age<move.length-1)?move.ordinal():-1;
        sourceAge=age;sourceFrame=flight.cutFrame(move,age);
        if(cut||next==Move.RISE){intent=null;focus=null;}
        double distance=0;
        direction=heading;
        if(focus!=null){
            double lead=switch(next){case CORE->11;case LANCE->8;case PURSUIT->5;default->0;};
            double dx=focus.x+lead*focus.vx-rootX,dz=focus.z+lead*focus.vz-rootZ;
            double range=hypot(dx,dz);
            if(range>.2)direction=(int)round(atan2(dx,dz)/Flight.ANGLE)&127;
            distance=switch(next){
                case PURSUIT -> min(7.5,range-4);
                case LANCE -> min(14.,max(8.,range+1.5));
                case CORE -> min(22.,range-6.3);
                case STAR -> min(7.,range-3.5);
                case SWEEP -> min(3.,range-3.5);
                case RETURN -> min(8.,max(4.,range+1.5));
                default -> 0;
            };
        }
        boolean running=move==Move.PURSUIT&&(!cut||flight.runningStart());
        flight=Flight.plan(rootX,rootZ,heading,direction,distance,running);
        age=0;serial++;move=next;marks.clear();follow();zone(move.beat);
        if(move==Move.SEALS){Arrays.fill(charge,0);return;}
        if(move==Move.KNELL){
            if(phase!=3){phase=3;step=0;}
            shields=breakMax;return;
        }
        if(move==Move.METEOR){
            List<Fighter> list=new ArrayList<>();
            for(var f:members)if(f.alive())list.add(f);
            Collections.shuffle(list,rng);
            for(var f:list){
                boolean close=false;
                for(var p:marks)if(p.inside(f.x,f.z,4.25)){close=true;break;}
                if(!close)marks.add(new Point(f.x,f.z));
                if(marks.size()>=(size+4)/5)break;
            }
        }
    }
}
