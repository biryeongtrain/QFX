package qfx;

import java.util.*;
import qfx.VisualApi.*;

/** An instance-owned scene. IDs are shared by all track kinds until the scene closes. */
public interface Tracks extends Scene {
    record Scope(long id,long start,int duration,List<Viewer> audience) {
        public Scope {
            if(id<0 || start<0 || duration<1)throw new IllegalArgumentException("scope");
            // Roles describe the same connection. Preserve first role, do not double-send.
            record Connection(UUID id,long epoch) {}
            var unique=new LinkedHashMap<Connection,Viewer>();
            for(Viewer v:audience)unique.putIfAbsent(new Connection(v.id(),v.connectionEpoch()),v);
            audience=List.copyOf(unique.values());
        }
    }
    record Actor(long id,long generation,String rig,String appearance) {
        public Actor { Objects.requireNonNull(rig); }
    }
    record Action(Actor actor,String clip,String socket,long contactTick) {
        public Action { Objects.requireNonNull(actor); Objects.requireNonNull(clip); }
    }
    record Zone(String id,String bakeHash,Point origin,String weather,int blendTicks) {
        public Zone { Objects.requireNonNull(origin); }
    }
    record Emitter(String id,String recipe,Point origin,Point axis,int seed,int tierCap) {
        public Emitter { Objects.requireNonNull(origin); }
    }
    sealed interface Track permits Motion,World,Particles,Wave,Surface,Light,MovingPoint,EntityCaster,Optical {}
    /** The one-argument form uses the scene anchor, otherwise the specified world position. */
    record Motion(Action action,Point origin) implements Track {
        public Motion { Objects.requireNonNull(action); }
        public Motion(Action action){this(action,null);}
    }
    /** Retained for 0.18 API compatibility. Use Surface for a live reflection. */
    record World(Zone zone) implements Track { public World { Objects.requireNonNull(zone); } }
    record Particles(Emitter emitter) implements Track { public Particles { Objects.requireNonNull(emitter); } }
    /** Expands linearly for 16 ticks. Radius in blocks, rounded to the nearest eighth. */
    record Wave(Point origin,double radius) implements Track {
        public static final int TICKS=16;
        public Wave {
            Objects.requireNonNull(origin);
            if(!Double.isFinite(radius)||radius<.125||radius>24)throw new IllegalArgumentException("wave radius");
        }
        int word(long start){return Plan02.word((int)Math.round(radius*8),start,0);}
    }
    /** Minecraft yaw/pitch in degrees. The colour is 0xRRGGBB, intensity in (0, 4]. */
    enum Shape { POINT, SPOT_NARROW, SPOT, SPOT_WIDE, DOME }
    record Light(Point origin, int rgb, double radius, double intensity,
                 Shape shape, double yaw, double pitch) implements Track {
        public Light {
            Objects.requireNonNull(origin);
            Objects.requireNonNull(shape);
            if((rgb & ~0xffffff)!=0 || !(radius>=.25 && radius<=48) || !(intensity>0 && intensity<=4)
                    || !Double.isFinite(yaw) || !(pitch>=-90 && pitch<=90))
                throw new IllegalArgumentException("light colour, radius, intensity or facing");
        }
        public Light(Point origin, int rgb, double radius, double intensity) {
            this(origin,rgb,radius,intensity,Shape.POINT,0,0);
        }
    }
    default Handle light(Scope scope,Light lamp){return play(scope,lamp);}
    /** A GPU-interpolated segment, timed by the scope. Displacement is in eighths of a block. */
    record MovingPoint(Light light,Point to) implements Track {
        public MovingPoint {
            Objects.requireNonNull(light);Objects.requireNonNull(to);
            var p=light.origin();
            if(light.shape()!=Shape.POINT||Math.max(Math.abs(p.x()-to.x()),Math.max(Math.abs(p.y()-to.y()),
                    Math.abs(p.z()-to.z())))>15.875)throw new IllegalArgumentException("point light displacement");
        }
    }
    default Handle moveLight(Scope scope,Light lamp,Point to){return play(scope,new MovingPoint(lamp,to));}
    /** Explicit authorisation to project a tracked living entity as a capsule.
     * QFX motion rigs already cast with their skinned surfaces. */
    record EntityCaster(UUID entity) implements Track {
        public EntityCaster { Objects.requireNonNull(entity); }
    }
    default Handle caster(Scope scope,UUID entity){return play(scope,new EntityCaster(entity));}
    /** Project one optical bench per viewer. The first eligible track owns the receiver. */
    record Optical(Optics bench) implements Track {
        public Optical { Objects.requireNonNull(bench); }
    }
    default Handle optics(Scope scope,Optics bench){return play(scope,new Optical(bench));}
    /** Origin floors to the block just above the plane. Water mode reads the layer below it. */
    record Surface(Point origin,int radius,boolean water) implements Track {
        public Surface {
            Objects.requireNonNull(origin);
            if(radius<6||radius>24)throw new IllegalArgumentException("surface radius");
        }
    }
    Handle play(Scope scope,Track track);
    default Handle motion(Scope s,Point at,String rig,String clip){
        Actor actor=new Actor(s.id(),key().generation(),rig,"");
        return play(s,new Motion(new Action(actor,clip,"",s.start()),Objects.requireNonNull(at)));
    }
    default Handle rain(Scope s,Point at,int seed,int maxQuads){
        if(maxQuads<512||maxQuads>4096)throw new IllegalArgumentException("rain budget");
        return play(s,new Particles(new Emitter("rain","rain",at,new Point(0,-1,0),seed,maxQuads)));
    }
    default Handle impact(long id,long tick,Point at,int seed,List<Viewer> audience){
        return emit(new Cue(id,"qfx:stone_impact",tick,24,at,at,new Point(0,1,0),seed,audience));
    }
    default Handle wave(long id,long tick,Point at,double radius,List<Viewer> audience){
        return play(new Scope(id,tick,Wave.TICKS,audience),new Wave(at,radius));
    }
    /** Revoke only the matching scene generation. */
    void revoke(long generation);
    interface Engine extends VisualApi {
        @Override Tracks open(Key key);
    }
}
