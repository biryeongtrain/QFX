package qfx;

import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import net.minecraft.world.phys.Vec3;
import static org.junit.jupiter.api.Assertions.*;
import static qfx.OpticalObject.*;
import static qfx.VisualApi.Point;
import static qfx.Tracks.*;
import static qfx.BeamTrace.*;

class OpticsTest {
    private static final Vec3 O=Vec3.ZERO,X=new Vec3(1,0,0),Z=new Vec3(0,0,1);
    private static OpticalObject box(Kind kind,Vec3 p,double w,double h,double d){
        return new OpticalObject(kind,new Pose(p,new Vec3(w,h,d)),0xc89c63);
    }
    @Test void halfBlocksNegativePositionsAndGrazing(){
        OpticalTerrain terrain=(x,y,z)->x==-2&&y==-1?1:0;
        var bench=new Optics(terrain);
        assertTrue(bench.visibility(new Vec3(-4,-.49,0),new Vec3(0,-.49,0)));
        assertFalse(bench.visibility(new Vec3(-4,-.51,0),new Vec3(0,-.51,0)));
        assertEquals(1.5,terrain.distance(new Vec3(-1.5,1,0),new Vec3(0,-1,0),8),1.e-6);
        var hit=bench.traceBeam(new Ray(new Vec3(0,-.9,0),X.scale(-1),0xffffff,6));
        assertEquals(Event.TERRAIN,hit.segments().getFirst().event());
        assertEquals(-1.,hit.segments().getFirst().to().x,1.e-7);
    }
    @Test void spotsMixAndOccludePerLight(){
        var b=new Optics();
        b.light(1,new Light(new Point(0,0,-2),0xff0000,10,1,Shape.SPOT,0,0));
        b.light(2,new Light(new Point(2,0,0),0x00ff00,10,1));
        assertTrue(b.isIlluminated(O));
        assertEquals(b.sampleColor(O).y,b.sampleColor(O).x,.00001);
        b.put(1,box(Kind.BLOCK,Z.scale(-1),.5,2,.2));
        assertEquals(0,b.sampleColor(O).x,0.);
        assertTrue(b.isIlluminated(O));assertFalse(b.isInShadow(O));
        b.removeLight(2);
        assertTrue(b.isInShadow(O));assertFalse(b.isIlluminated(O));
        assertFalse(b.isInShadow(Z.scale(-3)));
        assertFalse(b.isIlluminated(Z.scale(-3)));
        b.remove(1);assertTrue(b.isIlluminated(O));
    }
    @Test void rotatedFiniteMirrorAndTerrainChooseNearest(){
        var bench=new Optics((x,y,z)->x==3?3:0);
        var mirror=box(Kind.MIRROR,O,2,2,.1);
        bench.put(7,mirror.at(mirror.pose().rotate(-45,0,0)));
        var r=bench.traceBeam(new Ray(Z.scale(4),Z.scale(-2),0xffffff,12));
        assertEquals(2,r.segments().size());
        assertEquals(Event.REFLECT,r.segments().get(0).event());
        var hit=r.segments().get(1);
        assertEquals(Event.TERRAIN,hit.event());assertEquals(3.,hit.to().x,1.e-6);
        assertEquals(hit.from().z,hit.to().z,1.e-6);
        assertEquals(Event.RANGE,bench.traceBeam(new Ray(new Vec3(-4,0,4),Z.scale(-1),1,9)).segments().getFirst().event());
        bench.put(8,box(Kind.BLOCK,Z.scale(2),.5,.5,.1));
        assertEquals(8,bench.traceBeam(new Ray(Z.scale(4),Z.scale(-1),1,9)).segments().getFirst().objectId());
    }
    @Test void prismUsesTwoInterfacesAndConservesChannels(){
        var b=new Optics();
        b.put(0,new OpticalObject(Kind.PRISM,new Pose(O,new Vec3(1.72,2.38,1.49)),0x88ffff,1.425,.096));
        b.beam(0,new Ray(X.scale(-3),X,0xffffff,10));
        var trace=b.paths();
        assertSame(trace,b.paths());assertFalse(trace.truncated());
        assertEquals(7,trace.segments().size());
        var all=trace.segments();
        assertEquals(Event.ENTER,all.getFirst().event());
        var outs=all.stream().filter(s->s.event()==Event.RANGE).toList();
        assertEquals(List.of(0xff0000,0xff00,0xff),outs.stream().map(Segment::rgb).toList());
        assertTrue(outs.get(0).to().z>outs.get(1).to().z&&outs.get(1).to().z>outs.get(2).to().z);
        assertTrue(b.beamHits(outs.get(0).to(),.04,0xff0000));
        assertFalse(b.beamHits(outs.get(0).to(),.04,0xff));
        var strong=new OpticalObject(Kind.PRISM,b.get(0).pose(),1,1.49,.119);
        b.put(0,strong);
        assertTrue(b.paths().segments().stream().anyMatch(s->s.event()==Event.TOTAL_INTERNAL_REFLECTION));
        assertTrue(BeamTrace.refract(new Vec3(.8,0,-.6),Z,1.55).isEmpty());
    }
    @Test void mirrorCycleAndGlobalPacketBudgetAreBounded(){
        var b=new Optics();
        for(int i=0;i<2;i++)b.put(i,box(Kind.MIRROR,Z.scale(i==0?1:-1),5,5,.1));
        b.beam(0,new Ray(O,Z,0xffffff,128,1,32));
        assertEquals(Optics.MAX_SEGMENTS,b.paths().segments().size());
        assertTrue(b.paths().truncated());
        assertEquals(OpticalField.RAYS,OpticalField.beams(b,O).size());
        assertTrue(b.paths().segments().stream().allMatch(s->s.length()>.8&&s.event()==Event.REFLECT));
        b.removeBeam(0);assertTrue(b.paths().segments().isEmpty());
    }
    @Test void transformMotionReplacesAndStopsAtCurrentPose(){
        var b=new Optics();
        var item=box(Kind.BLOCK,Z,1,2,1);
        var a=item.pose().rotate(0,0,350);
        b.put(0,item.at(a));
        var end=new Pose(Z.scale(3),new Vec3(2,4,2),90,45,10);
        b.animate(0,end,23995,10);
        b.advance(24000);
        var p=b.get(0).pose();
        assertEquals(360,p.roll());assertEquals(45,p.yaw());assertEquals(22.5,p.pitch());
        assertEquals(2,p.center().z);assertEquals(3,p.size().y);
        b.stop(0);b.advance(24010);assertEquals(p,b.get(0).pose());
        b.animate(0,end,24010,10);b.advance(24020);
        assertEquals(end,b.get(0).pose());assertFalse(b.moving());
        long revision=b.revision();
        b.advance(24021);assertEquals(revision,b.revision());
        assertThrows(IllegalArgumentException.class,()->b.advance(1));
    }
    @Test void shadowsUseIntersectionOverUnionAndDynamicWorld(){
        var rev=new AtomicInteger();
        var b=new Optics(new OpticalTerrain(){
            public int mask(int x,int y,int z){return rev.get()>0&&z==2?3:0;}
            public long revision(){return rev.get();}
        });
        b.put(0,box(Kind.PANEL,O,5,5,.1));
        var item=box(Kind.BLOCK,Z.scale(3),1.25,.25,.1);
        b.put(1,item);
        Vec3 source=Z.scale(6);
        var target=b.silhouette(source,0);
        assertTrue(target.size()>0);b.target(0,target);
        assertTrue(Optics.matchesSilhouette(target,target,.99));
        b.transform(1,item.pose().rotate(0,0,90));
        assertFalse(Optics.matchesSilhouette(b.silhouette(source,0),target,.5));
        b.beam(1,new Ray(source,Z.scale(-1),0xffffff,12));
        b.remove(1);assertEquals(0,b.silhouette(source,0).size());
        assertEquals(0,b.paths().segments().getFirst().objectId());
        rev.incrementAndGet();
        assertFalse(Optics.matchesSilhouette(b.silhouette(source,0),target,.9));
        assertEquals(Event.TERRAIN,b.paths().segments().getFirst().event());
    }
    @Test void progressiveScanRestartsOnTerrainAndPoseChanges(){
        var version=new AtomicInteger();
        var reads=new AtomicInteger();
        var bench=new Optics(new OpticalTerrain(){
            public long revision(){return version.get();}
            public int mask(int x,int y,int z){
                reads.incrementAndGet();
                return version.get()>0&&z==2?3:0;
            }
        });
        bench.put(0,box(Kind.PANEL,O,5,5,.1));
        Vec3 source=Z.scale(6);
        var scan=bench.scan(source,0);
        assertTrue(scan.step(40).isEmpty());
        version.incrementAndGet();
        assertTrue(scan.step(8).isEmpty());
        var full=scan.step(40).orElseThrow();assertEquals(2304,full.size());
        assertTrue(reads.get()<512);
        version.set(0);
        assertTrue(scan.step(40).isEmpty());
        bench.put(1,box(Kind.BLOCK,Z.scale(3),1,.5,.1));
        assertTrue(scan.step(8).isEmpty());
        var finalScan=scan.step(40).orElseThrow();
        assertEquals(1.,Optics.shadowCoverage(finalScan,bench.silhouette(source,0)));
        assertEquals(2304,full.size());
        assertThrows(IllegalArgumentException.class,()->scan.step(0));
        assertFalse(bench.visibility(Z.scale(3),Z.scale(3.01)));
    }
    @Test void opticalTrackIsLeasedAndReleasedLikeOtherTracks(){
        var bench=new Optics();
        var events=new ArrayList<Object>();
        var bus=new Director(new Director.Output(){
            public boolean valid(VisualApi.Key k,VisualApi.Viewer v){return true;}
            public void start(VisualApi.Key k,VisualApi.Viewer v,long id,Object x,long tick,int left){events.add(x);}
            public void end(VisualApi.Key k,VisualApi.Viewer v,long id,VisualApi.End cause){events.add(cause);}
        });
        var view=new VisualApi.Viewer(UUID.randomUUID(),1,VisualApi.Role.TARGET);
        var stage=bus.open(new VisualApi.Key(UUID.randomUUID(),1,"overworld"));
        stage.optics(new Scope(1,10,50,List.of(view,view)),bench);
        bus.tick(9);assertTrue(events.isEmpty());
        bus.tick(10);bus.tick(20);stage.close();bus.close();
        assertEquals(List.of(new Optical(bench),VisualApi.End.CANCELLED),events);
    }
    @Test void frameIsBoundedAndInvalidInputsRejected(){
        var b=new Optics();
        for(int i=0;i<Optics.MAX_OBJECTS;i++)b.put(i,box(Kind.BLOCK,new Vec3(-6+i,0,0),1,1,1));
        assertThrows(IllegalStateException.class,()->b.put(12,b.get(0)));
        var words=OpticalField.frame(b,O);
        assertEquals(OpticalField.FRAME,words.size());
        assertTrue(words.stream().allMatch(i->i>=0&&i<=0xffffff));
        assertEquals(0xa80c00,words.getFirst());
        assertThrows(IllegalArgumentException.class,()->new Ray(O,O,1,2));
        assertThrows(IllegalArgumentException.class,()->new Pose(X,new Vec3(-1,1,1)));
        assertThrows(IllegalArgumentException.class,()->b.target(0,Optics.Mask.of((x,y)->true)));
        assertThrows(IllegalArgumentException.class,()->new OpticalObject(Kind.PRISM,b.get(0).pose(),1,1,.5));
    }
}
