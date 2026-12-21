package example;

import java.util.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import qfx.*;
import static qfx.OpticalObject.*;
import static qfx.VisualApi.*;

/** A private installation in front of the starting point (-Z). No world edits or inventory changes. */
final class OpticalPuzzle {
    private static final int PANEL=0,LEFT=1,RIGHT=2,FOCUS=3,EMITTER=4,MIRROR=5,PRISM=6;
    private static final double MATCH=.94;
    private final Tracks scene;
    private final List<Viewer> viewers;
    private final Optics bench;
    private final Vec3 center,source;
    private final boolean spectrometer,demo;
    private final long start;
    private Optics.Mask target;
    private Optics.Scan scan;
    private boolean solved,sneak;
    private long lastCheck=-1,measured=-1,stable=-1,nextDemo;
    private double score;
    private int left,right,yaw;
    private long samples,cpuNs,peakNs,effectId=1;

    OpticalPuzzle(ServerPlayer player,Tracks scene,Viewer viewer,Vec3 center,long now,int life,String mode){
        this.scene=scene;this.viewers=List.of(viewer);this.center=center;
        this.source=center.add(0,1.,-3);
        start=now;nextDemo=now+20;
        spectrometer=mode.startsWith("prism");demo=mode.equals("puzzle_demo");
        bench=new Optics(OpticalTerrain.loaded(player.level()));
        if(mode.equals("prism_water")){
            var plane=point(center.add(0,0,-7));
            scene.play(new Tracks.Scope(9000,now,life,viewers),new Tracks.Surface(plane,20,true));
        }
        if(spectrometer)lab();
        else{
            // Bake the reference in empty space. A real wall can spoil a solution,
            // but cannot accidentally become part of the answer.
            var ideal=new Optics();
            assemble(ideal,-30,30);
            target=ideal.silhouette(source,PANEL);
            assemble(bench,90,120);
            bench.target(PANEL,target);
            scan=bench.scan(source,PANEL);
            bench.light(0,new Tracks.Light(point(source),0xffb66b,16,2.5));
            bench.put(EMITTER,object(Kind.EMITTER,0,1,-3,.34,.34,.34,0,45,0xffae45));
            for(int sign:new int[]{-1,1}){
                bench.put(7+sign,object(Kind.BLOCK,sign*4.04,3.95,-11.3,.32,7.9,.42,0,0,0x283b55));
                bench.put(10+sign,object(Kind.EMITTER,sign*4.04,7.97,-11.3,.45,.45,.45,0,45,0x3689bb));
            }
            reset(now);
        }
        scene.optics(new Tracks.Scope(1,now,life,viewers),bench);
        tick(player,now);
    }
    private static Point point(Vec3 v){return new Point(v.x,v.y,v.z);}
    private OpticalObject object(Kind kind,double x,double y,double z,double w,double h,double d,double yaw,double roll,int rgb){
        return new OpticalObject(kind,new Pose(center.add(x,y,z),new Vec3(w,h,d),yaw,0,roll),rgb);
    }
    private void assemble(Optics world,int l,int r){
        world.put(PANEL,object(Kind.PANEL,0,4.45,-11.6,7.5,7.5,.2,0,0,0x193452));
        world.put(LEFT,object(Kind.BLOCK,-.72,2.4,-6.5,1.21,.265,.135,0,l,0x0d6a82));
        world.put(RIGHT,object(Kind.BLOCK,.72,2.4,-6.5,1.21,.265,.135,0,r,0xa74521));
        world.put(FOCUS,object(Kind.BLOCK,0,2.27,-6.85,.54,.54,.13,0,45,0x354963));
    }
    private void lab(){
        bench.put(EMITTER,object(Kind.EMITTER,-4.6,2.15,-2.35,.48,.48,.48,0,0,0x99eaff));
        bench.put(MIRROR,object(Kind.MIRROR,-4.6,2.15,-6.8,2.35,2.55,.105,-45,0,0xb8dcf9));
        bench.put(PRISM,new OpticalObject(Kind.PRISM,new Pose(center.add(-.5,2.15,-6.725),
            new Vec3(1.72,2.38,1.49)),0x5cbeff,1.425,.096));
        bench.put(PANEL,object(Kind.PANEL,3.55,2.15,-10.55,6.6,4,.15,45,0,0x26354a));
        bench.put(8,object(Kind.BLOCK,-4.6,.42,-6.8,2.,.84,1.,-45,0,0x16283b));
        bench.put(9,object(Kind.BLOCK,-.5,.46,-6.725,2.4,.92,2.35,0,0,0x203655));
        bench.light(0,new Tracks.Light(point(center.add(-3.5,4.8,-4.5)),0x7bcbff,10,1.12));
        bench.beam(0,new BeamTrace.Ray(center.add(-4.6,2.15,-2.61),new Vec3(0,0,-1),0xffffff,23,1.04,12));
        yaw=-45;
    }
    private void reset(long tick){
        left=90;right=120;score=0;solved=false;stable=-1;lastCheck=-1;measured=-1;
        if(spectrometer){yaw=-45;bench.transform(MIRROR,bench.get(MIRROR).pose().rotate(yaw,0,0));}
        else{
            assemble(bench,left,right);
            bench.feedback(0,false);
            nextDemo=tick+20;
        }
    }
    boolean control(String action,long tick){
        if(action.equals("reset")){reset(tick);return true;}
        if(solved||bench.moving())return false;
        boolean first=action.equals("left");
        if(spectrometer){
            yaw=Math.clamp(yaw+(first?-5:5),-75,-15);
            bench.animate(MIRROR,bench.get(MIRROR).pose().rotate(yaw,0,0),tick,7);
        }else{
            int id=first?LEFT:RIGHT;
            if(first)left=(left+30)%360;else right=(right+30)%360;
            bench.animate(id,bench.get(id).pose().rotate(0,0,first?left:right),tick,8);
            stable=-1;
        }
        return true;
    }
    void tick(ServerPlayer player,long now){
        bench.advance(now);
        boolean down=player.isShiftKeyDown();
        if(down&&!sneak&&!player.isSpectator()&&!demo){
            var v=player.getLookAngle();
            double t=(center.z-6.5-player.getZ())/v.z;
            if(t>0&&t<32)control(player.getX()+t*v.x<center.x?"left":"right",now);
        }
        sneak=down;
        if(demo&&now>=nextDemo){
            long i=(now-start)/20;
            control(i%2==0?"left":"right",now);
            var jewel=bench.get(FOCUS).pose();
            boolean lift=i%2!=0;
            double size=lift?.42:.54;
            bench.animate(FOCUS,jewel.move(center.add(0,lift?2.82:2.27,-6.85))
                .resize(new Vec3(size,size,.13)).rotate(0,0,lift?135:45),now,14);
            nextDemo+=20;
        }
        if(!spectrometer&&!solved&&!bench.moving()&&measured!=bench.revision()&&lastCheck!=now){
            long began=System.nanoTime();
            lastCheck=now;stable=-1;
            var result=scan.step(8);
            if(result.isPresent()){
                score=Optics.shadowCoverage(result.get(),target);
                if(score>=MATCH)stable=now;
                bench.feedback(score,false);
                measured=bench.revision();
            }
            long elapsed=System.nanoTime()-began;
            cpuNs+=elapsed;samples++;peakNs=Math.max(peakNs,elapsed);
        }
        if(!spectrometer&&!solved&&!demo&&stable>=0&&now-stable>=8&&!bench.moving()&&measured==bench.revision()){
            solved=true;
            bench.feedback(score,true);
            scene.wave(++effectId,now,point(center.add(0,.025,-6.5)),6,viewers);
            scene.impact(++effectId,now,point(center.add(0,2.28,-6.5)),341,viewers);
        }
        if((now-start)%10==0)player.sendSystemMessage(Component.literal(hint()),true);
    }
    private String hint(){
        if(spectrometer)return "§b◇  분광실   §f"+yaw+"°   §7│  좌우를 보고 웅크리기  ·  거울 회전";
        if(solved)return "§b✦   문양 완성    §f"+Math.round(score*100)+"%";
        return "§3◆ 왼쪽   §f"+(left%180)+"°    §6오른쪽 ◆   §f"+(right%180)+"°     §7│   "+(demo?"자동 시연":"조형물을 보고 웅크리기")+"    §e"+Math.round(score*100)+"%";
    }
    String status(){
        var trace=bench.paths();
        String hits=trace.segments().stream().map(s->s.event()+"@"+s.objectId()+"#"+Integer.toHexString(s.rgb()))
            .reduce((a,b)->a+","+b).orElse("-");
        return String.format(Locale.ROOT,"QFX optical score=%.4f solved=%s moving=%s samples=%d meanUs=%.1f maxUs=%.1f segments=%d truncated=%s %s",
            score,solved,bench.moving(),samples,cpuNs/1.e3/Math.max(1,samples),peakNs/1.e3,trace.segments().size(),trace.truncated(),hits);
    }
}
