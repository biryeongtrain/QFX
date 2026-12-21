package qfx;

import java.util.*;
import net.minecraft.world.phys.Vec3;
import static qfx.OpticalObject.*;

/** A finite, energy-attenuating ray tree. A channel only splits once. */
public record BeamTrace(List<Segment> segments,boolean truncated){
    public BeamTrace {segments=List.copyOf(segments);}
    public enum Event { RANGE, TERRAIN, ABSORB, REFLECT, ENTER, EXIT, TOTAL_INTERNAL_REFLECTION }
    public record Segment(Vec3 from,Vec3 to,int rgb,double power,int objectId,Event event){
        public double length(){return from.distanceTo(to);}
    }
    public record Ray(Vec3 origin,Vec3 direction,int rgb,double distance,double power,int bounces){
        public Ray {
            requirePoint(origin);requirePoint(direction);
            if(direction.lengthSqr()<1.e-8||rgb==0||(rgb&~0xffffff)!=0
                    ||!(distance>0&&distance<=128)||!(power>0&&power<=4)||bounces<0||bounces>32)
                throw new IllegalArgumentException("beam");
            direction=direction.normalize();
        }
        public Ray(Vec3 origin,Vec3 direction,int rgb,double distance){this(origin,direction,rgb,distance,1,12);}
    }
    public static Vec3 reflect(Vec3 unit,Vec3 normal){
        return unit.subtract(normal.scale(2*unit.dot(normal))).normalize();
    }
    /** n points towards the incident medium. Empty means total internal reflection. */
    public static Optional<Vec3> refract(Vec3 unit,Vec3 n,double ratio){
        if(!(ratio>0&&Double.isFinite(ratio)))throw new IllegalArgumentException("optical ratio");
        double c=Math.clamp(-unit.dot(n),0.,1.);
        double k=1-ratio*ratio*(1-c*c);
        if(k<0)return Optional.empty();
        return Optional.of(unit.scale(ratio).add(n.scale(ratio*c-Math.sqrt(k))).normalize());
    }
    static BeamTrace solve(OpticalTerrain terrain,Collection<Solid> bodies,Ray ray,int budget){
        var out=new ArrayList<Segment>();
        var queue=new ArrayDeque<Ray>();
        queue.add(ray);
        boolean truncated=false;
        while(!queue.isEmpty()){
            if(out.size()>=budget){truncated=true;break;}
            Ray r=queue.remove();
            double reach=terrain.distance(r.origin,r.direction,r.distance);
            double distance=Math.min(reach,r.distance);
            Event event=Double.isFinite(reach)?Event.TERRAIN:Event.RANGE;
            Hit hit=null;
            for(var body:bodies){
                if(body.object.kind()==Kind.EMITTER)continue;
                var h=body.hit(r.origin,r.direction,distance);
                if(h!=null&&h.distance()<distance){distance=h.distance();hit=h;}
            }
            var end=r.origin.add(r.direction.scale(distance));
            double left=r.distance-distance-Optics.EPS;
            boolean more=left>Optics.EPS&&r.power>.003;
            int objectId=-1;
            if(hit!=null){
                var solid=hit.body();
                objectId=solid.id;
                var obj=solid.object;
                if(obj.kind()==Kind.MIRROR&&Math.abs(solid.z.dot(hit.normal()))>.99999){
                    event=Event.REFLECT;
                    if(more&&r.bounces>0)next(queue,r,end,reflect(r.direction,hit.normal()),left,r.rgb,.955);
                }else if(obj.kind()==Kind.PRISM){
                    event=hit.inside()?Event.EXIT:Event.ENTER;
                    Vec3 n=hit.inside()?hit.normal().scale(-1):hit.normal();
                    boolean transmitted=false;
                    for(int i=0;i<3;i++){
                        int channel=r.rgb&(0xff<<(16-i*8));
                        if(channel==0)continue;
                        double index=obj.index()+(i-1)*obj.dispersion();
                        var dir=refract(r.direction,n,hit.inside()?index:1./index);
                        transmitted|=dir.isPresent();
                        if(more&&r.bounces>0)
                            next(queue,r,end,dir.orElseGet(()->reflect(r.direction,n)),left,channel,dir.isPresent()?.965:.995);
                    }
                    if(!transmitted)event=Event.TOTAL_INTERNAL_REFLECTION;
                }else event=Event.ABSORB;
                if(more&&r.bounces==0&&event!=Event.ABSORB)truncated=true;
            }
            out.add(new Segment(r.origin,end,r.rgb,r.power,objectId,event));
        }
        return new BeamTrace(out,truncated);
    }
    private static void next(Queue<Ray> queue,Ray parent,Vec3 end,Vec3 dir,double left,int rgb,double transmission){
        queue.add(new Ray(end.add(dir.scale(Optics.EPS)),dir,rgb,left,parent.power*transmission,parent.bounces-1));
    }
}
