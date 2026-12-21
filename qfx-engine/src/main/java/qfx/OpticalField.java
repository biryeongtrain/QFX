package qfx;

import java.util.*;
import net.minecraft.world.phys.Vec3;

/** Three independently dirty tables. All words are immutable copies in View. */
final class OpticalField {
    static final int FRAME=160,MASK=96,RAYS=128;
    private final View view;
    private Vec3 anchor;
    private Optics last;
    private long sent;
    private boolean mask,rays;
    OpticalField(View view){this.view=view;}
    boolean active(){return last!=null;}
    void clear(){
        if(last==null)return;
        view.drop("opFrame");view.drop("opMask");view.drop("opRays");
        last=null;lastTarget=null;anchor=null;mask=false;rays=false;
    }
    // Out-of-range objects are rejected as one scene, never wrapped into a nearby obstacle.
    static boolean fits(Optics bench,Vec3 at){
        for(var b:bench.bodies.values())if(b.center.distanceToSqr(at)>511.*511.)return false;
        for(var segment:bench.paths().segments())if(segment.from().distanceToSqr(at)>511.*511.
                ||segment.to().distanceToSqr(at)>511.*511.)return false;
        return true;
    }
    private static void vector(List<Integer> words,Vec3 relative){
        words.add(0x800000+(int)Math.round(relative.x*4096));
        words.add(0x800000+(int)Math.round(relative.y*4096));
        words.add(0x800000+(int)Math.round(relative.z*4096));
    }
    private static void axis(List<Integer> words,Vec3 v){
        int x=32768+(int)Math.round(v.x*32767),y=32768+(int)Math.round(v.y*32767),z=32768+(int)Math.round(v.z*32767);
        words.add(((x>>8)<<16)|((y>>8)<<8)|(z>>8));
        words.add(((x&255)<<16)|((y&255)<<8)|(z&255));
    }
    static List<Integer> frame(Optics optics,Vec3 origin){
        var out=new ArrayList<Integer>(FRAME);
        out.add(0xa80000|(optics.bodies.size()<<8)|optics.paths().segments().size());
        out.add(0x18fabc);out.add(0);out.add(0);
        int slot=0,target=0;
        for(var b:optics.bodies.values()){
            slot++;
            if(b.id==optics.receiver)target=slot;
            out.add(b.object.kind().ordinal());
            out.add(b.object.rgb());
            vector(out,b.center.subtract(origin));
            vector(out,b.half);
            axis(out,b.x);axis(out,b.y);
            out.add(0);
        }
        out.set(2,(target<<16)|(optics.solved?256:0)|(int)Math.round(optics.progress*255));
        return out;
    }
    static List<Integer> beams(Optics optics,Vec3 origin){
        var out=new ArrayList<Integer>(RAYS);
        for(var r:optics.paths().segments()){
            vector(out,r.from().subtract(origin));vector(out,r.to().subtract(origin));
            out.add(r.rgb());out.add((int)Math.round(r.power()*4096));
        }
        return out;
    }
    void sync(Optics bench,Vec3 at){
        if(bench==null){clear();return;}
        long revision=bench.revision();
        if(last==bench&&revision==sent&&anchor.equals(at))return;
        if(bench.target!=null){
            if(bench!=last||bench.target!=lastTarget||!mask||!at.equals(anchor)){
                var words=new ArrayList<Integer>(MASK);
                for(int i=0;i<MASK;i++)words.add(bench.target.word(i));
                view.put("opMask","optical_mask",at,words);
            }
            mask=true;
        }else if(mask){view.drop("opMask");mask=false;}
        lastTarget=bench.target;
        if(!bench.paths().segments().isEmpty()){
            view.put("opRays","optical_rays",at,beams(bench,at));rays=true;
        }else if(rays){view.drop("opRays");rays=false;}
        view.put("opFrame","optical_frame",at,frame(bench,at));
        last=bench;sent=revision;anchor=at;
    }
    private Optics.Mask lastTarget;
}
