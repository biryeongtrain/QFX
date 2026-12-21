package qfx;

import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static qfx.VisualApi.*;
import static qfx.Tracks.*;

class SceneApiTest implements Director.Output {
    final UUID instance=UUID.randomUUID();
    final Viewer target=new Viewer(UUID.randomUUID(),11,Role.TARGET);
    final Viewer ally=new Viewer(UUID.randomUUID(),13,Role.ALLY);
    final Point at=new Point(1.25,64,-3.5);
    final List<Viewer> group=List.of(target,ally);
    final Key base=new Key(instance,1,"minecraft:overworld");
    final Director bus=new Director(this);
    record Delivery(Key key, Viewer to,long id,Object data,int left){}
    final List<Delivery> events=new ArrayList<>();
    final List<Viewer> removed=new ArrayList<>();
    public boolean valid(Key k,Viewer v){return v.connectionEpoch()>10;}
    public void start(Key k,Viewer v,long id,Object content,long tick,int left){
        events.add(new Delivery(k,v,id,content,left));
    }
    public void end(Key k,Viewer v,long id,End cause){removed.add(v);}

    @Test void lightSharesTheClockAudienceAndCancellationOfItsAttack(){
        var scene=bus.open(base);
        var scope=new Scope(70,23998,7,List.of(target,ally,target));
        var lamp=new Light(at,0xff8134,8,1.2);
        var a=scene.light(scope,lamp);
        assertSame(a,scene.light(scope,lamp));
        bus.tick(23997);assertTrue(events.isEmpty());
        bus.tick(23998);assertEquals(2,events.size());assertEquals(lamp,events.getFirst().data);
        scene.detach(target.id(),target.connectionEpoch());assertEquals(List.of(target),removed);
        bus.tick(24005);assertEquals(group,removed);assertFalse(a.active());
        scene.close();assertEquals(0,bus.sceneCount());
    }

    @Test void casterAndMovingPointRespectAudienceAndExpireWithoutRepeatedStarts(){
        var scene=bus.open(base);
        var lamp=new Light(at,0xff8134,8,1.2);
        var to=new Point(2,65,-1);
        assertThrows(IllegalArgumentException.class,()->scene.moveLight(new Scope(1,20,256,group),lamp,to));
        var sweep=scene.moveLight(new Scope(1,20,60,group),lamp,to);
        var body=scene.caster(new Scope(2,21,80,List.of(target,target)),ally.id());
        bus.tick(20);bus.tick(21);bus.tick(55);
        assertEquals(List.of(target,ally,target),events.stream().map(Delivery::to).toList());
        assertEquals(new MovingPoint(lamp,to),events.getFirst().data());
        assertEquals(new EntityCaster(ally.id()),events.getLast().data());
        bus.tick(80);assertFalse(sweep.active());assertTrue(body.active());
        assertEquals(2,removed.size());assertEquals(Set.copyOf(group),Set.copyOf(removed));
        body.close();assertFalse(body.active());
        bus.tick(102);assertEquals(3,removed.size());assertEquals(target,removed.getLast());
        assertEquals(3,events.size());
    }

    @Test void simultaneousImpactsDoNotDependOnAdmissionOrRoleOrder(){
        var scene=bus.open(base);
        var list=new ArrayList<>(List.of(target,new Viewer(target.id(),11,Role.ALLY),ally));
        var first=scene.impact(10,45,at,263,list);
        var wave=scene.wave(11,45,at,6.625,list);
        list.clear();
        assertSame(first,scene.impact(10,46,at,1,List.of(ally)));
        bus.tick(45);bus.tick(46);
        assertEquals(4,events.size());
        assertEquals(List.of(target,ally,target,ally),events.stream().map(Delivery::to).toList());
        Wave ring=assertInstanceOf(Wave.class,events.get(2).data);
        assertEquals(53,ring.word(23997)>>>16);
        assertEquals(7,Plan02.age(ring.word(23997),4));
        bus.tick(61);assertFalse(wave.active());assertTrue(first.active());
        bus.tick(69);assertFalse(first.active());assertEquals(4,removed.size());
    }
    @Test void reusingTheIdInAnotherRunAndCancellingTheOldOne(){
        var old=bus.open(base);
        var fresh=bus.open(new Key(instance,2,base.dimension()));
        var a=old.rain(new Scope(2,1,24,group),at,3,2048);
        var b=fresh.play(new Scope(2,1,24,List.of(ally)),new Surface(at,24,true));
        old.detach(ally.id(),ally.connectionEpoch());
        bus.tick(1);
        assertEquals(2,events.size());
        assertInstanceOf(Particles.class,events.get(0).data);
        assertInstanceOf(Surface.class,events.get(1).data);
        old.revoke(1);old.close();assertFalse(a.active());assertTrue(b.active());
        assertEquals(List.of(target),removed);
        bus.close();assertEquals(group,removed);
    }
    @Test void independentActorOriginsAndStaleGenerations(){
        var s=bus.open(base);
        var second=new Point(4,64,6);
        s.motion(new Scope(1,0,80,group),at,"helix","reach");
        s.motion(new Scope(2,0,80,group),second,"aster","hover");
        bus.tick(2);
        assertEquals(at,((Motion)events.get(0).data).origin());
        assertEquals(second,((Motion)events.get(2).data).origin());
        assertThrows(IllegalArgumentException.class,()->s.play(new Scope(3,1,2,group),
                new Motion(new Action(new Actor(3,0,"aster",""),"hover","",0))));
        assertThrows(IllegalArgumentException.class,()->s.wave(5,15,at,Double.NaN,group));
        assertThrows(IllegalArgumentException.class,()->new Surface(at,25,true));
        assertThrows(IllegalArgumentException.class,()->s.rain(new Scope(6,2,2,group),at,22,511));
    }
    @Test void rejectOffThreadMutationsBeforeChangingState(){
        var allowed=new AtomicBoolean(true);
        var guarded=new Director(this,()->{if(!allowed.get())throw new IllegalStateException();});
        var s=guarded.open(base);
        var h=s.wave(1,1,at,8,group);
        allowed.set(false);
        assertThrows(IllegalStateException.class,h::close);
        assertThrows(IllegalStateException.class,s::close);
        assertThrows(IllegalStateException.class,()->s.detach(ally.id(),13));
        allowed.set(true);
        guarded.tick(1);assertEquals(2,events.size());
        guarded.close();assertFalse(h.active());
    }
    @Test void standaloneArchiveHasNoGameContent()throws Exception{
        var publicPaths=new HashSet<String>();
        try(var zip=getClass().getResourceAsStream("/qfx-engine.zip")){
            int count=Packs.merge(Objects.requireNonNull(zip),(name,bytes)->{
                if(name.endsWith(".fsh")||name.endsWith(".vsh")){
                    var shader=new String(bytes,java.nio.charset.StandardCharsets.UTF_8);
                    assertFalse(shader.contains("ECLIPSE")||shader.contains("vVertex(")||shader.contains("vSurface("),name);
                }
                return publicPaths.add(name);
            });
            assertEquals(publicPaths.size(),count);
        }
        assertTrue(publicPaths.containsAll(List.of("assets/qfx/items/wave.json","assets/qfx/items/rig/helix/reach.json",
                "assets/qfx/post_effect/live.json","assets/qfx/post_effect/cast.json","assets/qfx/items/rain_2048.json")));
        assertFalse(publicPaths.stream().anyMatch(k->k.contains("eclipse")||k.contains("vesper")
                ||k.contains("/font/")||k.contains("/sounds/")||k.contains("/gui/")||k.startsWith("qfx-")));
        assertNull(getClass().getResource("/qfx.zip"));
        assertNull(getClass().getResource("/qfx/QfxDemo.class"));
        assertNull(getClass().getResource("/qfx/VesperRaid.class"));
        assertNull(getClass().getResource("/data/qfx/dimension/meridian.json"));
    }
}
