package qfx;

import java.util.*;
import net.minecraft.world.phys.Vec3;
import static qfx.OpticalObject.*;
import static qfx.Tracks.Light;

/** Server-thread optical bench. World coordinates in blocks. All queries operate
 * on the current pose, independent of viewers, the resource pack and quality. */
public final class Optics {
    static final double EPS=1.e-5;
    public static final int MAX_OBJECTS=12,MAX_SEGMENTS=16,RESOLUTION=48;
    final Map<Integer,Solid> bodies=new LinkedHashMap<>();
    final Map<Integer,Light> lamps=new LinkedHashMap<>();
    private final Map<Integer,BeamTrace.Ray> rays=new LinkedHashMap<>();
    private final Map<Integer,Motion> motions=new LinkedHashMap<>();
    private record Motion(Pose from,Pose to,long start,int duration){}
    private final OpticalTerrain terrain;
    private long revision,worldVersion=Long.MIN_VALUE,geometry,traceVersion=-1;
    private BeamTrace paths=new BeamTrace(List.of(),false);
    private long time=Long.MIN_VALUE;
    int receiver=-1;
    Mask target;
    double progress;
    boolean solved;
    private final Thread owner=Thread.currentThread();

    public Optics(){this(OpticalTerrain.EMPTY);}
    public Optics(OpticalTerrain terrain){this.terrain=Objects.requireNonNull(terrain);}
    private void requireThread(){
        if(Thread.currentThread()!=owner)throw new IllegalStateException("optical bench accessed from another thread");
    }
    private static void id(int id){if(id<0)throw new IllegalArgumentException("negative id");}
    private void dirty(){geometry++;revision++;}
    public long revision(){
        requireThread();
        long version=terrain.revision();
        if(worldVersion!=version){worldVersion=version;dirty();}
        return revision;
    }
    /** Call this after editing a custom terrain provider that has no revision clock. */
    public void invalidate(){requireThread();dirty();}
    public OpticalObject get(int id){requireThread();return body(id).object;}
    private Solid body(int id){
        var b=bodies.get(id);
        if(b==null)throw new IllegalArgumentException("unknown optical object "+id);
        return b;
    }
    public void put(int id,OpticalObject object){
        requireThread();id(id);Objects.requireNonNull(object);
        if(!bodies.containsKey(id)&&bodies.size()>=MAX_OBJECTS)throw new IllegalStateException("optical object budget");
        if(id==receiver&&object.kind()!=Kind.PANEL)throw new IllegalArgumentException("target needs a panel");
        motions.remove(id);
        update(id,object);
    }
    private void update(int id,OpticalObject value){
        Solid old=bodies.get(id);
        if(old!=null&&old.object.equals(value))return;
        bodies.put(id,new Solid(id,value));dirty();
    }
    public void remove(int id){
        requireThread();motions.remove(id);
        if(bodies.remove(id)!=null){if(id==receiver)clearTarget();dirty();}
    }
    public void transform(int id,Pose pose){put(id,get(id).at(pose));}
    /** Smoothly interpolate full translation, shortest-axis rotations and non-uniform scale.
     * Scheduling a new movement replaces the previous movement at its current pose. */
    public void animate(int id,Pose to,long start,int duration){
        requireThread();
        if(duration<=0||start<0)throw new IllegalArgumentException("movement time");
        motions.put(id,new Motion(get(id).pose(),Objects.requireNonNull(to),start,duration));
    }
    public void stop(int id){requireThread();motions.remove(id);}
    public boolean moving(){requireThread();return !motions.isEmpty();}
    /** Advance before making gameplay decisions. The renderer also calls this once per tick. */
    public void advance(long tick){
        requireThread();
        if(tick<0||time>tick)throw new IllegalArgumentException("non-monotonic clock");
        time=tick;
        if(motions.isEmpty())return;
        var it=motions.entrySet().iterator();
        while(it.hasNext()){
            var entry=it.next();
            var m=entry.getValue();
            if(tick<m.start)continue;
            int id=entry.getKey();
            double f=Math.min(1.,(tick-m.start)/(double)m.duration);
            var pose=m.from.interpolate(m.to,f*f*(3.-2.*f));
            update(id,get(id).at(pose));
            if(f==1)it.remove();
        }
    }
    public void light(int id,Light lamp){
        requireThread();id(id);
        if(lamps.size()>=16&&!lamps.containsKey(id))throw new IllegalStateException("light budget");
        if(!Objects.requireNonNull(lamp).equals(lamps.put(id,lamp)))revision++;
    }
    public void removeLight(int id){requireThread();if(lamps.remove(id)!=null)revision++;}
    public void beam(int id,BeamTrace.Ray ray){
        requireThread();id(id);
        if(rays.size()>=MAX_SEGMENTS&&!rays.containsKey(id))throw new IllegalStateException("beam budget");
        if(!Objects.requireNonNull(ray).equals(rays.put(id,ray)))dirty();
    }
    public void removeBeam(int id){requireThread();if(rays.remove(id)!=null)dirty();}
    public BeamTrace traceBeam(BeamTrace.Ray ray){
        requireThread();return BeamTrace.solve(terrain,bodies.values(),ray,128);
    }
    /** The exact capped path list the renderer receives, including termination events. */
    public BeamTrace paths(){
        revision();
        if(traceVersion!=geometry){
            var list=new ArrayList<BeamTrace.Segment>();
            boolean truncated=false;
            for(var ray:rays.values()){
                var trace=BeamTrace.solve(terrain,bodies.values(),ray,MAX_SEGMENTS-list.size());
                list.addAll(trace.segments());truncated|=trace.truncated();
            }
            paths=new BeamTrace(list,truncated);
            traceVersion=geometry;
        }
        return paths;
    }
    public boolean beamHits(Vec3 center,double radius,int channels){
        requirePoint(center);
        if(!(radius>=0&&radius<=128)||channels==0||(channels&~0xffffff)!=0)
            throw new IllegalArgumentException("sensor radius or channel mask");
        for(var segment:paths().segments()){
            if((segment.rgb()&channels)==0)continue;
            var delta=segment.to().subtract(segment.from());
            double t=Math.clamp(center.subtract(segment.from()).dot(delta)/Math.max(1.e-12,delta.lengthSqr()),0.,1.);
            if(center.distanceToSqr(segment.from().add(delta.scale(t)))<=radius*radius)return true;
        }
        return false;
    }
    private static Vec3 origin(Light light){
        var p=light.origin();return new Vec3(p.x(),p.y(),p.z());
    }
    /** Direct, geometric visibility. Transparent prisms disperse explicit beams only. */
    public boolean visibility(Vec3 source,Vec3 sensor){
        requireThread();requirePoint(source);requirePoint(sensor);
        return visible(source,sensor,-1,terrain);
    }
    private boolean visible(Vec3 source,Vec3 sensor,int ignore,OpticalTerrain cells){
        Vec3 delta=sensor.subtract(source);
        double length=delta.length();
        if(length>256)throw new IllegalArgumentException("maximum sensor range 256 blocks");
        if(length<=EPS)return true;
        var dir=delta.scale(1./length);
        for(var b:bodies.values()){
            if(b.id==ignore||!b.object.opaque())continue;
            var hit=b.hit(source,dir,Double.POSITIVE_INFINITY);
            if(hit!=null&&(hit.inside()||hit.distance()<length-EPS))return false;
        }
        return !Double.isFinite(cells.distance(source,dir,length-EPS));
    }
    public boolean visibility(Light lamp,Vec3 sensor){return visibility(origin(lamp),sensor);}
    private static double smooth(double lo,double hi,double value){
        double t=Math.clamp((value-lo)/(hi-lo),0.,1.);
        return t*t*(3-2*t);
    }
    private static double incoming(Light lamp,Vec3 from,Vec3 sensor){
        Vec3 ray=sensor.subtract(from);double range=ray.length();
        double radius=Math.round(lamp.radius()*4)*.25;
        if(range>=radius)return 0;
        double gain=Math.clamp(Math.round(lamp.intensity()*63),1L,255L)/63.;
        gain*=1.-smooth(.15,1.,range/radius);
        if(range<EPS)return gain;
        if(lamp.shape()==Tracks.Shape.DOME)return gain*smooth(0,.25,-ray.y/range);
        if(lamp.shape()==Tracks.Shape.POINT)return gain;
        double yaw=-Math.round((lamp.yaw()%360.)*256/360.)*Math.PI/128.;
        double pitch=(Math.round((lamp.pitch()+90)*255/180.)/255.-.5)*Math.PI;
        double dot=((Math.sin(yaw)*ray.x+Math.cos(yaw)*ray.z)*Math.cos(pitch)-Math.sin(pitch)*ray.y)/range;
        return gain*switch(lamp.shape()){
            case SPOT_NARROW->smooth(.96,.985,dot);
            case SPOT->smooth(.88,.95,dot);
            default->smooth(.74,.88,dot);
        };
    }
    /** Linear direct incident energy, without display tone mapping, surface colour or flicker. */
    public Vec3 sampleColor(Vec3 sensor){
        requireThread();requirePoint(sensor);
        double r=0,g=0,b=0;
        for(var l:lamps.values()){
            var from=origin(l);
            double f=incoming(l,from,sensor)/255.;
            if(f>0&&visible(from,sensor,-1,terrain)){
                r+=f*(l.rgb()>>16);g+=f*((l.rgb()>>8)&255);b+=f*(l.rgb()&255);
            }
        }
        return new Vec3(r,g,b);
    }
    public boolean isIlluminated(Vec3 sensor){return sampleColor(sensor).lengthSqr()>1.e-8;}
    public boolean isInShadow(Vec3 sensor){
        requireThread();requirePoint(sensor);
        boolean candidate=false;
        for(var l:lamps.values()){
            var p=origin(l);
            if(l.rgb()==0||incoming(l,p,sensor)<=.0001)continue;
            candidate=true;
            if(visible(p,sensor,-1,terrain))return false;
        }
        return candidate;
    }
    /** A 48 x 48 binary image on the local +Z face. Rows start at the bottom. */
    public static final class Mask {
        private final BitSet bits;
        private Mask(BitSet bits){this.bits=bits;}
        public static Mask of(java.util.function.BiPredicate<Integer,Integer> pixel){
            var bits=new BitSet(RESOLUTION*RESOLUTION);
            for(int y=0;y<RESOLUTION;y++)for(int x=0;x<RESOLUTION;x++)
                if(pixel.test(x,y))bits.set(y*RESOLUTION+x);
            return new Mask(bits);
        }
        public int size(){return bits.cardinality();}
        public boolean get(int x,int y){return bits.get(Objects.checkIndex(y,RESOLUTION)*RESOLUTION+Objects.checkIndex(x,RESOLUTION));}
        int word(int i){
            int word=0;
            for(int j=0;j<24;j++)if(bits.get(i*24+j))word|=1<<j;
            return word;
        }
    }
    public Mask silhouette(Vec3 source,int panel){
        return scan(source,panel).step(RESOLUTION).orElseThrow();
    }
    /** A progressive probe. Changes invalidate all preceding rows. A partial
     * result is never eligible for a puzzle decision. */
    public Scan scan(Vec3 source,int panel){
        requireThread();requirePoint(source);
        return new Scan(source,panel);
    }
    public final class Scan {
        private final Vec3 source;
        private final int panel;
        private final OpticalTerrain cells;
        private long version=Long.MIN_VALUE;
        private final BitSet bits=new BitSet(RESOLUTION*RESOLUTION);
        private int row;
        private Mask result;
        private Scan(Vec3 source,int panel){
            this.source=source;this.panel=panel;
            cells=terrain==OpticalTerrain.EMPTY?terrain:new Samples(terrain,source);
        }
        public Optional<Mask> step(int rows){
            if(rows<1||rows>RESOLUTION)throw new IllegalArgumentException("sensor row budget");
            long snapshot=revision();
            Solid b=body(panel);
            if(b.object.kind()!=Kind.PANEL)throw new IllegalArgumentException("expected a receiver");
            if(version!=snapshot){
                if(cells instanceof Samples cache)Arrays.fill(cache.cache,(byte)0);
                row=0;bits.clear();result=null;version=snapshot;
            }
            if(result!=null)return Optional.of(result);
            int stop=Math.min(RESOLUTION,row+rows);
            for(;row<stop;row++)for(int x=0;x<RESOLUTION;x++){
                Vec3 point=b.facePoint((2*x+1.)/RESOLUTION-1,(2*row+1.)/RESOLUTION-1);
                if(!visible(source,point,panel,cells))bits.set(row*RESOLUTION+x);
            }
            if(row==RESOLUTION)result=new Mask((BitSet)bits.clone());
            return Optional.ofNullable(result);
        }
    }
    private static final class Samples implements OpticalTerrain {
        private final OpticalTerrain terrain;
        private final int x0,y0,z0;
        private final byte[] cache=new byte[32*32*32];
        Samples(OpticalTerrain terrain,Vec3 source){
            this.terrain=terrain;
            x0=(int)Math.floor(source.x)-16;y0=(int)Math.floor(source.y)-16;z0=(int)Math.floor(source.z)-16;
        }
        public int mask(int x,int y,int z){
            int a=x-x0,b=y-y0,c=z-z0;
            if(((a|b|c)&~31)!=0)return terrain.mask(x,y,z);
            int index=a+(b<<5)+(c<<10);
            if(cache[index]==0)cache[index]=(byte)(1+terrain.mask(x,y,z));
            return cache[index]-1;
        }
    }
    /** Intersection over union penalises both missing and excess shadow. */
    public static double shadowCoverage(Mask actual,Mask expected){
        var common=(BitSet)actual.bits.clone();
        common.and(expected.bits);
        int n=common.cardinality(),all=actual.size()+expected.size()-n;
        return all==0?0.:n/(double)all;
    }
    public static boolean matchesSilhouette(Mask actual,Mask expected,double threshold){
        if(!(threshold>0&&threshold<=1))throw new IllegalArgumentException("match threshold");
        return shadowCoverage(actual,expected)>=threshold;
    }
    public void target(int panel,Mask shape){
        requireThread();
        if(body(panel).object.kind()!=Kind.PANEL||shape.size()==0)throw new IllegalArgumentException("invalid shadow target");
        receiver=panel;target=shape;progress=0;solved=false;revision++;
    }
    public void clearTarget(){requireThread();receiver=-1;target=null;progress=0;solved=false;revision++;}
    /** Visual feedback only. The host controls the actual solution and reward. */
    public void feedback(double score,boolean complete){
        requireThread();
        if(!(score>=0&&score<=1))throw new IllegalArgumentException("score");
        if(progress!=score||solved!=complete){progress=score;solved=complete;revision++;}
    }
}
