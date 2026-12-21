package qfx;

import java.util.*;
import net.minecraft.world.phys.Vec3;

/** One camera header, sixteen independently phased poses. RGB is transmitted losslessly. */
final class ShadowSet {
    static final int MAX=16;
    record Pose(Vec3 origin,int phase,String clip) {}
    private static int axis(double delta){
        if(!Double.isFinite(delta)||Math.abs(delta)>=128)throw new IllegalArgumentException("shadow offset");
        return 32768+(int)Math.round(delta*255.);
    }
    static List<Integer> encode(Vec3 anchor,List<Pose> poses,RigCatalog catalog){
        return encode(anchor,poses,catalog,0);
    }
    static List<Integer> encode(Vec3 anchor,List<Pose> poses,RigCatalog catalog,int composition){
        if(composition<0 || composition>255)throw new IllegalArgumentException("overlay composition");
        if(poses.size()>MAX)throw new IllegalArgumentException("shadow count");
        var data=new ArrayList<Integer>(1+4*poses.size());
        data.add((0x53<<16)|(composition<<8)|poses.size());
        for(Pose pose:poses){
            Vec3 delta=pose.origin.subtract(anchor);
            int id=catalog.shadowId(pose.clip);
            if(id==255)throw new IllegalArgumentException("shadow clip "+pose.clip);
            data.add(pose.phase&0xffffff);
            data.add(id<<16|axis(delta.x));
            data.add(axis(delta.y));
            data.add(axis(delta.z));
        }
        return data;
    }
}
