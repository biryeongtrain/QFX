package qfx;

import java.util.*;
import net.minecraft.world.phys.Vec3;
import static qfx.BudgetModel.Tier;

/** One compact, connection-scoped light list. All clocks advance on the GPU.
 * The first row remains reserved for the receiver camera, shadows and terrain. */
final class Chroma {
    static final int FLASH=5, RING=6, MOVING=7, FRONT=16;
    static final boolean ENABLED=Boolean.parseBoolean(System.getProperty("qfx.chroma","true"));
    static final int STRIDE=6;
    static int limit(Tier tier) {
        return switch(tier){ case HIGH->16; case SHOW->32; default->0; };
    }
    record Source(Vec3 origin,int rgb,int shape,double radius,double strength,long start,int life,
                  double heading,double pitch,int beat) {
        static Source steady(Vec3 pos, Tracks.Light l){
            return new Source(pos,l.rgb(),l.shape().ordinal(),l.radius(),l.intensity(),0,0,-l.yaw(),l.pitch(),0);
        }
        static Source flash(Vec3 pos,int rgb,double radius,double strength,long start,int life){
            return new Source(pos,rgb,FLASH,radius,strength,start,life,0,0,0);
        }
        static Source ring(Vec3 pos,int rgb,double radius,long start){
            return new Source(pos,rgb,RING,radius,1.15,start,Tracks.Wave.TICKS,0,0,0);
        }
        static Source moving(Tracks.MovingPoint motion,long start,int life){
            var l=motion.light();var p=l.origin();var q=motion.to();
            int delta=((128+(int)Math.round((q.x()-p.x())*8))<<16)
                    |((128+(int)Math.round((q.y()-p.y())*8))<<8)|(128+(int)Math.round((q.z()-p.z())*8));
            return new Source(new Vec3(p.x(),p.y(),p.z()),l.rgb(),MOVING,l.radius(),l.intensity(),start,life,0,0,delta);
        }
        Vec3 travel(){
            return shape!=MOVING?Vec3.ZERO:new Vec3((beat>>16)-128,((beat>>8)&255)-128,(beat&255)-128).scale(.125);
        }
        boolean expired(long now){return life>0 && now-start>=life;}
    }
    private static int axis(double x){return 32768+(int)Math.round(x*256);}
    static List<Integer> encode(Vec3 anchor,List<Source> lamps,Tier tier) {
        return encode(anchor,lamps,tier,false);
    }
    static List<Integer> encode(Vec3 anchor,List<Source> lamps,Tier tier,boolean shadows) {
        return encode(anchor,lamps,tier,shadows,0);
    }
    private static List<Integer> encode(Vec3 anchor,List<Source> lamps,Tier tier,boolean shadows,int offset) {
        int cap=limit(tier);
        if(cap==0 || lamps.isEmpty())return List.of();
        var out=new ArrayList<Integer>(1+STRIDE*Math.min(lamps.size(),cap));
        out.add(0);
        int n=0;
        for(Source lamp:lamps){
            var p=lamp.origin().subtract(anchor);
            if(Math.max(Math.abs(p.x),Math.max(Math.abs(p.y),Math.abs(p.z)))>=127.99)continue;
            int gain=Math.clamp(Math.round(lamp.strength()*63),1,255);
            int radius=Math.clamp(Math.round(lamp.radius()*4),1,255);
            int yaw=(int)Math.round((lamp.heading()%360)*256/360)&255;
            int pitch=(int)Math.round((lamp.pitch()+90)*255/180);
            out.add(lamp.rgb() & 0xffffff);
            out.add((lamp.shape()<<16)|axis(p.x));
            out.add((gain<<16)|axis(p.y));
            out.add((radius<<16)|axis(p.z));
            out.add((lamp.life()<<16)|Math.floorMod(lamp.start()+offset,24000));
            out.add(lamp.shape()==MOVING?lamp.beat():(lamp.beat()<<16)|(yaw<<8)|pitch);
            if(++n==cap)break;
        }
        if(n==0)return List.of();
        out.set(0,0xc70032|((n|(tier==Tier.SHOW?64:0)|(shadows?128:0))<<8));
        return List.copyOf(out);
    }
    static boolean submit(View view,Vec3 anchor,List<Source> lamps,Tier tier){
        return submit(view,anchor,lamps,tier,false);
    }
    static boolean submit(View view,Vec3 anchor,List<Source> lamps,Tier tier,boolean shadows){
        var data=ENABLED?encode(anchor,lamps,tier,shadows,
            kim.biryeong.minigamelib.camera.api.CameraEffects.clockOffset(view.p,view.p.level().getGameTime())):List.<Integer>of();
        if(data.isEmpty()){view.drop("chroma");return false;}
        int n=(data.size()-1)/STRIDE;
        view.put("chroma","chroma_"+(n<=4?4:n<=16?16:32),anchor,data);
        return true;
    }
    private Chroma(){}
}
