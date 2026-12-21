package qfx;

import java.util.*;
import net.minecraft.world.phys.Vec3;
import static qfx.Requiem.Move;
import static qfx.EclipseStage.O;
import static qfx.Chroma.Source;

/** One shared list for the whole party. Event clocks, never server frame animation. */
final class VesperLights {
    private final ArrayList<Source> boss=new ArrayList<>(12);
    private final Source[] players=new Source[3];
    private static final int[] PALETTE={0xffab47,0x55baff,0x57ffc5};
    private static final BudgetModel.Tier TIER=Boolean.getBoolean("qfx.vesperShow")?
        BudgetModel.Tier.SHOW:BudgetModel.Tier.HIGH;
    private boolean dirty;
    private long next=Long.MAX_VALUE;
    static Vec3 bell(Move move,Flight f,int beat,int[][][] path){
        double t=120.*beat/move.length,angle=f.yaw(move,beat);
        double x=Requiem.sample(path,move.ordinal(),t,3),z=Requiem.sample(path,move.ordinal(),t,5);
        return O.add(f.x()+f.dx(move,beat)+x*Math.cos(angle)+z*Math.sin(angle),
                Math.max(1.06,Requiem.sample(path,move.ordinal(),t,4)),
                f.z()+f.dz(move,beat)+z*Math.cos(angle)-x*Math.sin(angle));
    }
    static int[] beats(Move move){
        return switch(move){
            case RETURN -> new int[]{28,46,64};
            case WHEEL -> new int[]{40,60,80,100};
            default -> new int[]{move.beat};
        };
    }
    void cue(Move move,Flight f,boolean burning,long start,List<Vec3> marks,int[][][] path){
        boss.clear();dirty=true;
        int travel=Requiem.TRAVEL[move.ordinal()];
        int fire=burning?0xff4420:0xff7429;
        if(travel>0){
            for(int beat:beats(move)){
                long when=start+beat;
                var p=Requiem.origin(move,f,beat,path);
                if(move==Move.METEOR){
                    for(Vec3 at:marks)wave(at,move,f,beat,when,travel,fire);
                    for(Vec3 at:marks)boss.add(Source.flash(at.add(0,1.18,0),0xffad48,6,1.45,when,13));
                }else{
                    wave(O.add(p.x(),0,p.z()),move,f,beat,when,travel,fire);
                    boss.add(Source.flash(bell(move,f,beat,path),burning?0xff5923:0xff942d,
                        move==Move.CORE?12:8,move==Move.CORE?1.72:1.36,when,move==Move.CORE?19:13));
                    // The rising weapon lights the wind-up, then transfers energy at contact.
                    boss.add(Source.flash(bell(move,f,beat-4,path),0xff5621,5,.57,when-4,6));
                }
            }
        }else if(move==Move.BROKEN||move==Move.KNELL||move==Move.DEATH||move==Move.RISE||move==Move.INTRO){
            boss.add(Source.flash(O.add(f.x(),2.,f.z()),move==Move.BROKEN?0x70ddff:fire,11,1.36,start+move.beat,23));
        }
    }
    private void wave(Vec3 at,Move m,Flight f,int beat,long onset,int travel,int color){
        double radius=switch(m){
            case CORE->11.5;case METEOR->3.65;case SWEEP,RETURN->14.;default->21.4;
        };
        boss.add(new Source(at.add(0,.84,0),color,Chroma.FRONT+m.ordinal(),radius,1.38,
            onset,travel+4,f.to()*360./128.,0,beat));
    }
    void hit(Vec3 at,int role,long now,boolean skill){
        if(players[role]!=null&&now-players[role].start()<3&&!skill)return;
        players[role]=Source.flash(at,PALETTE[role],skill?8:4.8,skill?1.38:.9,now,skill?14:7);
        dirty=true;
    }
    void preview(View view,long now,boolean on){
        if(on){dirty=true;update(view,now);}
        else{view.drop("chroma");view.drop("lens");}
    }
    void update(View view,long now){
        if(!Chroma.ENABLED)return;
        for(int i=0;i<players.length;i++)if(players[i]!=null&&players[i].expired(now)){
            players[i]=null;dirty=true;
        }
        if(!dirty&&now<next)return;
        next=Long.MAX_VALUE;
        var active=new ArrayList<Source>(16);
        // Send a group just ahead of a contact and retire it in a single update.
        // Future strikes never force lighting over the entire wind-up.
        for(var l:boss){
            long begin=l.start()-6, end=l.start()+l.life();
            if(now<begin)next=Math.min(next,begin);
            else if(now<end){active.add(l);next=Math.min(next,end);}
        }
        for(Source player:players)if(player!=null)active.add(player);
        if(Chroma.submit(view,O,active,TIER))view.lens(O,0,"");
        else view.drop("lens");
        dirty=false;
    }
}
