package qfx;

import java.util.*;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import static qfx.VisualApi.*;
import static qfx.Tracks.*;
import static qfx.BudgetModel.Tier;

/**
 * Public, server-thread-only projection API for minigames. A caller explicitly grants an
 * audience and revokes it with Scene.detach. No discovery of hidden opponents.
 * The time base is server.overworld().getGameTime(). Clips are authored in +Z facing space.
 */
public final class EffectBus implements Tracks.Engine {
    private record Slot(Key key,long id){}
    private record SlotData(Object value,Vec3 origin,long start,Chroma.Source source) {}
    private static final class Watcher {
        final long epoch;
        int shaderOffset;
        kim.biryeong.minigamelib.cinematic.CameraViewSession session;
        final View view;
        Tier tier=Tier.HIGH;
        boolean quiet,lit,shadows=true;
        final ArrayList<Chroma.Source> lights=new ArrayList<>(32);
        private List<Chroma.Source> sentLights=List.of();
        private Vec3 sentAnchor;
        private Tier sentTier;
        private final ShadowField occlusion;
        private final OpticalField optical;
        private Slot opticalSlot;
        final LinkedHashSet<UUID> bodies=new LinkedHashSet<>();
        void submitLights(Vec3 anchor){
            if(sentTier==tier && anchor.equals(sentAnchor) && lights.equals(sentLights)){
                if(lit)occlusion.sync(bodies);
                return;
            }
            boolean shadowed=shadows&&ShadowField.ENABLED;
            lit=Chroma.submit(view,anchor,lights,tier,shadowed);
            if(lit&&shadowed){occlusion.bind(anchor,lights);occlusion.sync(bodies);}
            else occlusion.clear();
            sentLights=List.copyOf(lights);sentAnchor=anchor;sentTier=tier;
        }
        final Map<Slot,SlotData> items=new LinkedHashMap<>();
        final Map<Slot,String> shown=new HashMap<>();
        final Map<Slot,Long> stableIds=new HashMap<>();
        long sequence;
        Slot surfaceSlot;
        LiveSurface.Projection surface;
        void unbind(){
            if(surface==null)return;
            surface.dropField(true);
            surface=null;
            surfaceSlot=null;
            view.releaseShadows();
        }
        void reset(){
            if(session!=null)session.overlay().worldPages(-2,-2);
            unbind();
            optical.clear();opticalSlot=null;
            casters.clear();bodies.clear();
            occlusion.clear();
            lit=false;lights.clear();sentLights=List.of();sentAnchor=null;
            view.close();
            shown.clear();
        }
        final Set<Slot> casters=new HashSet<>();
        Watcher(ServerPlayer p,long epoch){
            view=new View(p);this.epoch=epoch;
            occlusion=new ShadowField(view,Qfx.occlusion);
            optical=new OpticalField(view);
        }
        void remove(Slot slot){
            if(slot.equals(surfaceSlot))unbind();
            if(slot.equals(opticalSlot)){
                optical.clear();opticalSlot=null;
                if(casters.isEmpty()&&surface==null)view.releaseShadows();
            }
            if(casters.remove(slot)){
                if(casters.isEmpty()&&surface==null)view.releaseShadows();
                else view.drop("lens");
            }
            items.remove(slot);stableIds.remove(slot);
            if(items.isEmpty()&&session!=null){session.overlay().worldPages(-2,-2);session=null;}
            if(lit&&items.isEmpty()){
                occlusion.clear();view.drop("chroma");view.releaseShadows();
                lit=false;sentLights=List.of();sentAnchor=null;
            }
            String n=shown.remove(slot);
            if(n!=null){view.drop(n);view.drop(n+"#shade");}
        }
    }
    private static long next;
    // Explicitly opted-in clients only. Keep an empty fast path during normal play.
    private final Map<Watcher,Long> preparing=new IdentityHashMap<>();
    /** Request the actual surface and actor shaders in a lobby before combat.
     * Does not wait for a client acknowledgement. Never preempts an active scene. */
    public boolean prepare(ServerPlayer player){
        checkPlayer(player);
        if(pressure||player.hasDisconnected())return false;
        viewer(player,Role.OBSERVER);
        Watcher w=players.get(player.getUUID());
        if(!w.items.isEmpty()||preparing.containsKey(w)||Chroma.limit(w.tier)==0)return false;
        long t=now();
        preparing.put(w,t);
        w.view.prime("live","cast");
        w.view.put("prepare","prime",player.getEyePosition(),0);
        return true;
    }
    private static void releaseWarmup(Watcher w){
        w.view.drop("prepare");
        w.view.releaseShadows();
    }
    private void expireWarmups(long tick){
        for(var iter=preparing.entrySet().iterator();iter.hasNext();){
            var e=iter.next();
            Watcher w=e.getKey();
            long elapsed=tick-e.getValue();
            if(elapsed<0||elapsed>=16||Chroma.limit(w.tier)==0){
                releaseWarmup(w);
                iter.remove();
            }
        }
    }
    final MinecraftServer server;
    private final Plan02.Guard guard=new Plan02.Guard();
    private boolean pressure;
    private final Director timeline=new Director(new Director.Output(){
        public boolean valid(Key k,Viewer v){return EffectBus.this.valid(k,v);}
        public void start(Key k,Viewer v,long id,Object o,long start,int left){begin(k,v,id,o,start,left);}
        public void end(Key k,Viewer v,long id,End cause){
            Watcher w=players.get(v.id());
            if(w!=null&&w.epoch==v.connectionEpoch())w.remove(new Slot(k,id));
        }
    },this::checkThread);
    private final Map<UUID,Watcher> players=new HashMap<>();
    private final Map<Key,Vec3> origins=new HashMap<>();
    private final Map<Key,Tracks> stages=new HashMap<>();
    private boolean closed;
    EffectBus(MinecraftServer server){this.server=server;}
    void checkThread(){
        if(!server.isSameThread()||closed)throw new IllegalStateException("QFX requires the active server thread");
    }
    private void checkPlayer(ServerPlayer player){
        checkThread();
        if(player.level().getServer()!=server||player.connection==null||player.hasDisconnected()
                ||player.connection.getPlayer()!=player||player.isRemoved())
            throw new IllegalArgumentException("QFX requires a live player on this server");
    }
    /** Use this clock for all event starts. */
    public long now(){checkThread();return server.overworld().getGameTime();}
    /** Keys use rig/clip. The warden procedural clip is also available as warden/port:slash. */
    public Set<String> clips(){checkThread();return Qfx.packs.rigs.names();}
    public boolean hasClip(String rig,String clip){
        checkThread();
        return ("warden".equals(rig)&&"port:slash".equals(clip))||Qfx.packs.rigs.find(rig,clip)!=null;
    }
    /** Only the supplied viewer's projected nodes and outgoing display/post packets. */
    public record Stats(int activeTracks,int nodes,long packets,boolean pressure) {}
    public Stats stats(ServerPlayer p){
        checkPlayer(p);
        var w=players.get(p.getUUID());
        return w==null||w.view.p!=p ? new Stats(0,0,0,pressure)
            : new Stats(w.items.size(),w.view.count(),w.view.packets,pressure);
    }
    /** Explicitly request the current AutoHost offer. Never triggered by an effect. */
    public void requestPack(ServerPlayer player){checkPlayer(player);Qfx.packs.offer(player);}
    /** @deprecated Only reports a live connection. Visuals are always dispatched. */
    @Deprecated
    public boolean ready(ServerPlayer player){return player.connection!=null&&!player.hasDisconnected();}
    public Viewer viewer(ServerPlayer player,Role role){
        checkPlayer(player);
        Watcher w=players.get(player.getUUID());
        if(w==null||w.view.p!=player){
            if(w!=null)detach(w.view.p);
            w=new Watcher(player,++next);players.put(player.getUUID(),w);
        }
        return new Viewer(player.getUUID(),w.epoch,role);
    }
    public void quality(ServerPlayer p,Tier tier,boolean reducedMotion){
        var v=viewer(p,Role.OBSERVER);
        Watcher w=players.get(v.id());w.tier=Objects.requireNonNull(tier);w.quiet=reducedMotion;
    }
    /** Per connection. Disable terrain transmission and local-light shadows together. */
    public void chromaShadows(ServerPlayer p,boolean enabled){
        var v=viewer(p,Role.OBSERVER);
        var w=players.get(v.id());
        if(w.shadows==enabled)return;
        w.shadows=enabled;
        if(!enabled){
            w.occlusion.clear();
            if(w.lit&&w.sentAnchor!=null)Chroma.submit(w.view,w.sentAnchor,w.sentLights,w.sentTier);
        }
        w.sentAnchor=null;
    }
    public Tracks open(Key key){return open(key,new Point(0,0,0));}
    public Tracks open(Key key,Point actorAnchor){
        checkThread();Objects.requireNonNull(key);
        Vec3 origin=pos(actorAnchor);
        if(stages.containsKey(key)&&stages.get(key).active()&&!origin.equals(origins.get(key)))
            throw new IllegalArgumentException("A scene's actor anchor is immutable");
        origins.put(key,origin);
        var stage=timeline.open(key);stages.put(key,stage);return stage;
    }
    private static Vec3 pos(Point a){return new Vec3(a.x(),a.y(),a.z());}
    private boolean valid(Key key,Viewer v){
        var w=players.get(v.id());
        return w!=null&&w.epoch==v.connectionEpoch()&&w.view.p.isAlive()&&!w.view.p.hasDisconnected()
            &&w.view.p.connection.getPlayer()==w.view.p&&w.view.p.level().dimension().identifier().toString().equals(key.dimension());
    }
    private void begin(Key k,Viewer v,long id,Object obj,long start,int remaining){
        Watcher w=players.get(v.id());
        var p=w.view.p;
        Vec3 at=origins.get(k);
        Chroma.Source lamp=null;
        if(obj instanceof Cue c){
            if(!c.recipe().equals("qfx:stone_impact"))return;
            at=pos(c.origin());
            // A confirmed hit can still be read without the optional item renderer.
            p.level().sendParticles(p,ParticleTypes.CRIT,true,false,at.x,at.y,at.z,9,.13,.11,.13,.1);
            if(c.duration()-remaining>2)return;
            lamp=Chroma.Source.flash(at.add(0,1.16,0),0x69dfff,8,1.5,start,15);
        }else if(obj instanceof Light light){
            at=pos(light.origin());lamp=Chroma.Source.steady(at,light);
        }else if(obj instanceof MovingPoint motion){
            at=pos(motion.light().origin());
            lamp=Chroma.Source.moving(motion,start,remaining+(int)(now()-start));
        }else if(obj instanceof Optical){
            // Its origin is the scene anchor. The host owns and can query the bench.
        }else if(obj instanceof EntityCaster){
            // The entity may move, hide or unload before the next projection.
            at=Vec3.ZERO;
        }else if(obj instanceof Particles t){
            if(!"rain".equals(t.emitter().recipe()))return;
            at=pos(t.emitter().origin());
        }else if(obj instanceof Wave wave){
            at=pos(wave.origin());lamp=Chroma.Source.ring(at,0x67eaff,wave.radius(),start);
        }else if(obj instanceof Surface field){
            at=pos(field.origin());
        }else if(obj instanceof Motion m){
            if(!hasClip(m.action().actor().rig(),m.action().clip()))return;
            if(m.origin()!=null)at=pos(m.origin());
        }else return;
        if(!preparing.isEmpty()&&preparing.remove(w)!=null)releaseWarmup(w);
        Slot slot=new Slot(k,id);
        w.items.put(slot,new SlotData(obj,at,start,lamp));
        w.stableIds.computeIfAbsent(slot,x->++w.sequence);
    }
    void detach(ServerPlayer p){
        Watcher w=players.get(p.getUUID());
        if(w==null||p!=w.view.p)return;
        preparing.remove(w);
        timeline.detach(p.getUUID(),w.epoch);players.remove(p.getUUID());w.reset();
    }
    public void stop(Key key){
        checkThread();
        Tracks s=stages.remove(key);
        if(s!=null)s.close();
        origins.remove(key);
    }
    void clear(){
        preparing.clear();
        timeline.close();
        for(var w:players.values())w.reset();
        players.clear();stages.clear();origins.clear();
    }
    void shutdown(){clear();closed=true;}
    void tick(long now){
        if(server.getTickCount()%20==0){
            long[] last=server.getTickTimesNanos();
            long[] sample=new long[20];
            for(int i=0;i<20;i++)sample[i]=last[Math.floorMod(server.getTickCount()-1-i,last.length)];
            Arrays.sort(sample);
            pressure=guard.observe(sample[18]/1e6);
        }
        if(!preparing.isEmpty())expireWarmups(now);
        Qfx.surfaces.tick(now,pressure);
        if(stages.isEmpty())return;
        timeline.tick(now);
        stages.entrySet().removeIf(e->{if(e.getValue().active())return false;origins.remove(e.getKey());return true;});
        for(var w:players.values())if(!w.items.isEmpty())project(w,now,pressure);
    }
    private void project(Watcher w,long tick,boolean pressure){
        var p=w.view.p;
        var session=kim.biryeong.minigamelib.cinematic.CameraViews.get(p);
        if(w.session!=session){ w.reset(); w.session=session; }
        if(session!=null && session.level()!=p.level()){
            if(w.lit||w.optical.active()||!w.shown.isEmpty()||w.surface!=null)w.reset();
            return;
        }
        var eye=session==null?p.position():session.position();
        int offset=kim.biryeong.minigamelib.camera.api.CameraEffects.clockOffset(p,tick);
        if(w.shaderOffset!=offset){w.sentTier=null;w.shaderOffset=offset;}
        Tier tier=w.tier;
        if(tier==Tier.VANILLA||tier==Tier.SAFE){if(w.lit||w.optical.active()||!w.shown.isEmpty()||w.surface!=null)w.reset();return;}
        var candidates=new ArrayList<Plan02.Actor>();
        w.items.forEach((key,data)->{
            if(data.value instanceof Motion)candidates.add(new Plan02.Actor(w.stableIds.get(key),w.epoch,true,false,eye.distanceTo(data.origin)));
        });
        var plan=Plan02.plan(candidates,w.epoch,tier,candidates.size()>6,pressure,true,w.quiet);
        int free=plan.burst(),rain=plan.weather();
        // Reserve a ring before choosing the 512-quad impact variant, independent of submission order.
        boolean ring=!w.quiet&&free>=128&&w.items.values().stream()
            .anyMatch(it->it.value instanceof Wave&&eye.distanceToSqr(it.origin)<1024);
        if(ring)free-=128;
        boolean camera=!pressure;
        boolean cast=camera&&(!plan.hero().isEmpty()||!plan.medium().isEmpty());
        w.lights.clear();
        int cap=camera&&Chroma.ENABLED?Chroma.limit(tier):0;
        Slot surface=null,opticalSlot=null;
        Optics bench=null;
        Vec3 opticalOrigin=null;
        int secondary=ShadowSet.MAX-plan.hero().size();
        var poses=new ArrayList<ShadowSet.Pose>(ShadowSet.MAX);
        boolean hadShadows=!w.casters.isEmpty();
        w.casters.clear();
        w.bodies.clear();
        for(var entry:w.items.entrySet()){
            Slot k=entry.getKey();SlotData it=entry.getValue();
            if(it.value instanceof Optical track){
                if(camera&&bench==null&&eye.distanceToSqr(it.origin)<=64*64){
                    bench=track.bench();
                    bench.advance(tick);
                    opticalSlot=k;opticalOrigin=it.origin;
                    for(var lamp:bench.lamps.values()){
                        if(w.lights.size()>=cap)break;
                        w.lights.add(Chroma.Source.steady(pos(lamp.origin()),lamp));
                    }
                }
                continue;
            }
            if(it.value instanceof EntityCaster e){w.bodies.add(e.entity());continue;}
            if(w.lights.size()<cap && it.source!=null && (!w.quiet || it.value instanceof Light)
                    && !it.source.expired(tick) && eye.distanceToSqr(it.origin)<=64*64)
                w.lights.add(it.source);
            if(it.value instanceof Light || it.value instanceof MovingPoint)continue;
            long stable=w.stableIds.get(k);
            int word=Plan02.word(7,it.start+offset,(int)stable);
            String asset=null;
            boolean shadow=false;
            if(it.value instanceof Surface field){
                // One camera header per viewer. The earliest active surface wins.
                if(camera&&surface==null&&eye.distanceToSqr(it.origin)<=64*64){
                    surface=k;
                    if(!k.equals(w.surfaceSlot)){
                        w.unbind();
                        var at=net.minecraft.core.BlockPos.containing(it.origin);
                        var key=new TerrainField.Key(p.level(),at.getX(),at.getY(),at.getZ(),field.radius(),field.water());
                        w.surface=Qfx.surfaces.new Projection(w.view,key);
                        w.surfaceSlot=k;
                    }
                    w.surface.sync();
                }
                continue;
            }
            if(it.value instanceof Motion m){
                var clip=Qfx.packs.rigs.find(m.action().actor().rig(),m.action().clip());
                if(clip!=null){
                    if(plan.hero().contains(stable)||(plan.medium().contains(stable)&&clip.triangles()<=2048)){
                        asset=clip.model();word=Plan02.word(12,it.start+offset,(int)stable);
                        shadow=!pressure&&plan.hero().contains(stable);
                    }
                }else
                if(plan.hero().contains(stable))asset="actor/v2";
                else if(plan.medium().contains(stable))asset="actor/lod";
            }else if(it.value instanceof Wave wave&&(ring||free>=128)&&eye.distanceToSqr(it.origin)<1024){
                asset="wave";word=wave.word(it.start+offset);
                if(ring)ring=false;else free-=128;
            }else if(it.value instanceof Cue c && free>=128&&tick-it.start<24&&eye.distanceToSqr(it.origin)<1024){
                int n=free>=512?512:128;free-=n;
                asset="impact_"+n;word=Plan02.word(11,it.start+offset,c.seed());
            }else if(it.value instanceof Particles t && rain>=512&&eye.distanceToSqr(it.origin)<1024){
                int n=Integer.highestOneBit(Math.min(rain,t.emitter().tierCap()));
                if(n>=512){asset="rain_"+n;rain-=n;word=t.emitter().seed()&65535;}
            }
            if(asset==null){
                String old=w.shown.remove(k);if(old!=null){w.view.drop(old);w.view.drop(old+"#shade");}
            }else{
                String node=w.shown.computeIfAbsent(k,o->"fx"+stable);
                w.view.put(node,asset,it.origin,word);
                if(cast&&it.value instanceof Motion&&poses.size()<ShadowSet.MAX&&
                        (plan.hero().contains(stable)||secondary-- > 0)){
                    String id=asset.startsWith("rig/")?asset.substring(4):"warden";
                    poses.add(new ShadowSet.Pose(it.origin,word,id));
                    w.casters.add(k);shadow=false;
                }
                if(shadow)w.view.put(node+"#shade",asset,it.origin,word+(1<<16));
                else w.view.drop(node+"#shade");
            }
        }
        if(surface==null)w.unbind();
        boolean wasLit=w.lit||w.optical.active();
        Vec3 anchor=w.surface!=null?w.surface.field.key.at():!poses.isEmpty()?poses.getFirst().origin():
            opticalOrigin!=null?opticalOrigin:w.lights.isEmpty()?Vec3.ZERO:w.lights.getFirst().origin();
        w.submitLights(anchor);
        if(bench!=null&&!OpticalField.fits(bench,anchor)){bench=null;opticalSlot=null;}
        w.opticalSlot=opticalSlot;
        w.optical.sync(bench,anchor);
        if(w.surface!=null || !poses.isEmpty() || w.lit || bench!=null){
            String chain=w.surface!=null?"live":"cast";
            w.view.grade(bench==null?chain:"optical_"+chain);
            w.view.shadows(anchor,poses,session==null?0:session.overlay().composition());
        }else if(hadShadows || wasLit)w.view.releaseShadows();
        if(session!=null){
            boolean lens=w.surface!=null||!poses.isEmpty()||w.lit||bench!=null;
            int bottom=w.surface!=null?Math.min(128,w.surface.field.palette.high):lens?-1:-2;
            int top=bench!=null?64:w.lit?w.occlusion.overlayPages():-2;
            session.overlay().worldPages(bottom,top);
        }
    }
}
