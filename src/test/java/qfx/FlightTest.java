package qfx;

import java.io.IOException;
import java.util.*;
import org.junit.jupiter.api.*;
import static org.junit.jupiter.api.Assertions.*;
import static qfx.Requiem.*;
import static qfx.Requiem.Move.*;
import static qfx.Requiem.Role.*;
import static java.lang.Math.*;

class FlightTest {
    private static int[][][] path;
    @BeforeAll static void rig() throws IOException {
        var catalog=new RaidAssets();
        try(var stream=FlightTest.class.getResourceAsStream("/qfx.zip")){
            catalog.load(Objects.requireNonNull(stream).readAllBytes());
        }
        path=catalog.path();
    }
    private static Requiem spawn(){
        var r=new Requiem(List.of(GUARD,BLADE,CANTOR),true,52);
        r.path=path;
        r.members.get(0).z=19;r.members.get(1).x=18;r.members.get(2).z=-18;
        return r;
    }
    private static void until(Requiem r,Move move){
        for(int i=0;i<900&&r.move!=move&&r.fighting();i++){
            for(var f:r.members)f.hp=f.role.life;
            r.advance();
        }
        assertEquals(move,r.move);
    }
    @Test void chromaContactsUseTheActualFlightAndAllRepeatedBeats(){
        assertArrayEquals(new int[]{28,46,64},VesperLights.beats(RETURN));
        assertArrayEquals(new int[]{40,60,80,100},VesperLights.beats(WHEEL));
        var r=spawn();
        int hits=0;
        for(int i=0;i<1850;i++){
            for(var f:r.members)f.hp=f.role.life;
            r.advance();
            if(r.lastThunder!=r.tick||TRAVEL[r.move.ordinal()]==0)continue;
            assertTrue(Arrays.stream(VesperLights.beats(r.move)).anyMatch(t->t==r.age));
            var center=Requiem.origin(r.move,r.flight,r.age,path);
            assertEquals(r.zoneX,center.x(),1e-6);
            assertEquals(r.zoneZ,center.z(),1e-6);
            var tip=VesperLights.bell(r.move,r.flight,r.age,path);
            assertEquals(r.tipX,tip.x,1e-6);
            assertEquals(r.tipZ,tip.z,1e-6);
            if(r.move==CORE){
                assertEquals(tip.x,r.zoneX,1e-6);
                assertEquals(tip.z,r.zoneZ,1e-6);
            }
            hits++;
        }
        assertTrue(hits>=6);
    }
    @Test void stridesAimAgainThenAttacksLock(){
        var r=spawn();until(r,PURSUIT);
        var f=r.members.get(r.target());
        var first=r.flight;
        f.x=12;f.z=13;
        for(int i=0;i<16;i++)r.advance();
        assertTrue(hypot(r.rootX,r.rootZ)>7);
        assertNotEquals(first.to(),r.direction);
        until(r,SWEEP);
        var locked=r.flight;double x=r.zoneX,z=r.zoneZ;
        f.x=-15;f.z=-12;
        for(int i=0;i<45;i++)r.advance();
        assertEquals(locked,r.flight);
        assertEquals(x,r.zoneX);assertEquals(z,r.zoneZ);
        assertEquals(x,r.rootX);assertEquals(z,r.rootZ);
    }
    @Test void guardCanPullAndDownedTargetsAreReleased(){
        var r=spawn();until(r,PURSUIT);
        var tank=r.members.get(0);
        assertTrue(r.skill(tank,0,1));
        for(int i=0;i<16;i++)r.advance();
        assertEquals(0,r.target());
        tank.gone=true;
        int s=r.serial;
        while(s==r.serial&&r.fighting())r.advance();
        assertTrue(r.target()>0);
    }
    @Test void castOriginsAndImpactsFollowTheBakedWeapon(){
        var r=spawn();until(r,LANCE);
        assertTrue(r.flight.units()>=32);
        double sx=r.rootX,sz=r.rootZ;
        for(int i=0;i<42;i++)r.advance();
        assertTrue(hypot(r.rootX-sx,r.rootZ-sz)>7.99);
        assertTrue(r.dangerous(r.rootX,r.rootZ,30));assertEquals(sx,r.zoneX);
        until(r,CORE);double peak=0;
        for(int i=0;i<51;i++){r.advance();peak=max(peak,r.bossY);}
        assertTrue(peak>8);
        assertEquals(r.tipX,r.zoneX,.0001);assertEquals(r.tipZ,r.zoneZ,.0001);
        assertTrue(r.dangerous(r.tipX,r.tipZ,51));
        assertFalse(r.dangerous(r.tipX+11.51,r.tipZ,51));
        until(r,RETURN);
        int hits=0;
        for(int i=1;i<88;i++){
            r.advance();
            if(r.tick!=r.lastThunder)continue;
            hits++;
            assertTrue(r.dangerous(r.tipX,r.tipZ,i));
            assertEquals(r.rootX,r.zoneX);assertEquals(r.rootZ,r.zoneZ);
            assertEquals(i,r.move.nextHit(i));
        }
        assertEquals(3,hits);
    }
    @Test void phaseCutDoesNotResetTheFlightOrThePose(){
        var r=spawn();until(r,CORE);
        for(int i=0;i<37;i++)r.advance();
        var f=r.members.get(1);
        f.x=r.bossX;f.z=r.bossZ;
        double x=r.bossX,z=r.bossZ,y=r.bossY;
        r.hp=r.maxHp*65/100+1;
        assertEquals(1,r.strike(f,0,1));
        assertEquals(SEALS,r.move);assertEquals(CORE.ordinal(),r.source);
        assertEquals(x,r.bossX,.02);assertEquals(z,r.bossZ,.02);assertEquals(y,r.bossY,.001);
    }
    @Test void pursuitFacesTheTravelBeforeTheHeelPlantsAndDoesNotStopAtMidStride(){
        for(int delta=-64;delta<64;delta++){
            var f=Flight.plan(0,0,126,(126+delta)&127,7.5);
            assertEquals(126*Flight.ANGLE,f.yaw(PURSUIT,0),1.e-9);
            assertEquals((126+delta)*Flight.ANGLE,f.yaw(PURSUIT,5.2),1.e-9);
            assertEquals(f.yaw(PURSUIT,5.2),f.yaw(PURSUIT,16),1.e-9);
        }
        assertEquals(0,Flight.fraction(PURSUIT,1.8));
        assertEquals(1,Flight.fraction(PURSUIT,16));
        double prior=0;
        for(int i=19;i<=160;i++){
            double current=Flight.fraction(PURSUIT,i/10.);
            assertTrue(current>prior);
            if(i==80)assertTrue(7.5*(current-prior)>.06);
            prior=current;
        }
    }

    @Test void pivotLoadsOneHeelAndReleasesBeforeTheNextContact(){
        for(int heading=0;heading<128;heading++){
            var f=Flight.plan(0,0,0,heading,7.5);
            for(double t=0;t<=1.95;t+=.05){
                double a=f.yaw(PURSUIT,t),d=7.5*Flight.fraction(PURSUIT,t);
                assertEquals(-.75,f.dx(PURSUIT,t)-.75*cos(a)+(.13-d)*sin(a),1.e-8);
                assertEquals(.13,f.dz(PURSUIT,t)+.75*sin(a)+(.13-d)*cos(a),1.e-8);
            }
            for(double r=15.5;r<=18.5;r+=.25){
                var edge=Flight.plan(r,0,0,heading,7.5);
                for(double t=0;t<=16;t+=.2)
                    assertTrue(hypot(edge.x()+edge.dx(PURSUIT,t),edge.z()+edge.dz(PURSUIT,t))<=18.501);
            }
        }
    }

    @Test void interruptedStrideRetainsTheGaitAndExactAge(){
        for(int units=0;units<=30;units++)for(int age=0;age<=16;age++){
            var f=Flight.plan(0,0,27,19,units*.25);
            int tag=Flight.HOME.tag(PURSUIT.ordinal(),f.cutFrame(PURSUIT,age));
            assertEquals(units,tag>>5);
            assertEquals(age,(tag&31)-1);
            assertTrue(tag<1024);
            assertEquals(age,f.cutFrame(LANCE,age));
        }
    }

    @Test void wireRoundTripAcrossArenaAndDayWrap(){
        Random rnd=new Random(321);
        for(int i=0;i<15000;i++){
            double a=rnd.nextDouble()*2*PI,d=rnd.nextDouble()*Flight.LIMIT;
            Flight route=Flight.plan(d*cos(a),d*sin(a),rnd.nextInt(128),rnd.nextInt(128),rnd.nextDouble()*35);
            int tag=route.tag(-1,0),tint=route.tint(CORE,true,23993,-1);
            assertEquals(route.from(),tag>>3);
            assertEquals(route.to(),(tint>>13)&127);
            assertEquals(route.units(),((tag&7)<<4)|((tint>>8)&15));
            assertEquals(13,floorMod(6-(tint&255),240));
            assertTrue(hypot(route.x()+route.dx(CORE,51),route.z()+route.dz(CORE,51))<=18.512);
            assertTrue(abs(route.yaw(10)-route.yaw(0))<=PI+1e-8);
        }
    }

    @Test void displacedLanceDamagesOnlyWhenItsFrontCrosses(){
        var r=spawn();
        r.move=LANCE;r.direction=32;r.flight=Flight.plan(-10,11,32,32,14);
        var guard=r.members.get(0);var dodge=r.members.get(1);var safe=r.members.get(2);
        guard.x=-2;guard.z=11;
        dodge.x=-2;dodge.z=12;
        safe.x=1;safe.z=0; // In the old world-centred lane but not this one.
        for(int i=0;i<33;i++)r.advance();
        assertEquals(GUARD.life,guard.hp);
        assertTrue(r.roll(dodge));
        for(int i=0;i<14;i++)r.advance();
        assertEquals(GUARD.life-36,guard.hp); // Public raid, 47 damage scaled to 75% and rounded up.
        assertEquals(BLADE.life,dodge.hp);assertEquals(1,dodge.evades);
        assertEquals(CANTOR.life,safe.hp);
    }
    @Test void eachComboFrontHasItsOwnOriginAndDodge(){
        var r=spawn();r.move=RETURN;r.flight=Flight.plan(-5,-8,0,0,8);
        var f=r.members.get(0);f.x=-5;
        var safe=r.members.get(2);safe.x=12;safe.z=0;
        for(int i=1;i<=80;i++){
            f.z=i<=35?-1:i<=53?-6:5;
            if(i==46)assertTrue(r.roll(f));
            r.advance();
        }
        assertEquals(1,f.evades);assertEquals(GUARD.life-54,f.hp);
        assertEquals(CANTOR.life,safe.hp);
    }
    @Test void runningStartKeepsVelocityAndTheTwoBanksJoinAtTheSamePose(){
        var start=Flight.plan(0,0,0,0,7.5);
        var next=Flight.plan(0,7.5,0,0,7.5,true);
        double eps=1.e-5;
        assertEquals(next.dz(PURSUIT,eps)/eps,
            (start.dz(PURSUIT,16)-start.dz(PURSUIT,16-eps))/eps,1.e-5);
        assertEquals(.46875,next.dz(PURSUIT,1),1.e-8);
        assertArrayEquals(path[0][120],path[Requiem.RUN_CYCLE][0]);
        assertArrayEquals(path[0][120],path[Requiem.RUN_CYCLE][120]);
        assertArrayEquals(path[1][0],path[0][0]);
        assertTrue(path[0][120][1]<path[0][0][1]-750);
    }

    @Test void doubleSprintIntoSweepAndMidCycleCutKeepTheLivePose(){
        for(boolean interrupt:new boolean[]{false,true}){
            var r=new Requiem(List.of(BLADE,BLADE),true,8);
            r.path=path;r.members.forEach(f->f.z=20.75);
            until(r,PURSUIT);
            assertFalse(r.flight.runningStart());
            for(int i=0;i<16;i++)r.advance();
            assertEquals(PURSUIT,r.move);
            assertTrue(r.flight.runningStart());
            assertEquals(7.5,r.rootZ,1.e-9);
            if(interrupt){
                for(int i=0;i<5;i++)r.advance();
                var f=r.members.getFirst();f.x=r.bossX;f.z=r.bossZ;
                r.hp=r.maxHp*65/100+1;
                double y=r.bossY,tip=r.tipZ;
                assertEquals(1,r.strike(f,0,1));
                assertEquals(SEALS,r.move);
                assertEquals(y,r.bossY,1.e-6);
                assertEquals(tip,r.tipZ,.02);
                assertTrue(r.flight.tag(r.source,r.sourceFrame)<0);
            }else{
                for(int i=0;i<16;i++)r.advance();
                assertEquals(SWEEP,r.move);
                assertEquals(15,r.rootZ,1.e-9);
                assertEquals(path[0][120][1]/2048.,r.bossY,.001);
                assertTrue(r.flight.runningStart());
            }
        }
    }

    @Test void signedTagRetainsHeadingsAndStrikeDistances(){
        for(int h=0;h<128;h++)for(int units=0;units<=88;units++){
            var f=new Flight(0,0,h,(h+54)&127,units,true);
            int tag=~f.tag(-1,0),tint=f.tint(CORE,true,5432,-1);
            assertEquals(h,tag>>3);
            assertEquals(units,((tag&7)<<4)|((tint>>8)&15));
            assertTrue(tag>=0&&tag<=1023);
        }
    }

    @Test void yawWrapAndProjectionStayContinuousAtClipChanges(){
        var route=Flight.plan(-10,0,126,2,10);
        assertEquals(2*PI,route.yaw(5),1e-9);
        var r=spawn();
        for(int i=0;i<1600;i++){
            for(var f:r.members)f.hp=f.role.life;
            int cue=r.serial;
            var f=r.flight;
            // Compare at the same time. A linked sprint is already moving on
            // its last tick, so a one-tick displacement is not a pose gap.
            double x=f.x()+f.dx(r.move,r.age+1),z=f.z()+f.dz(r.move,r.age+1);
            r.advance();
            assertTrue(hypot(r.rootX,r.rootZ)<=18.512);
            if(r.serial!=cue)assertTrue(hypot(r.rootX-x,r.rootZ-z)<.012,r.move.toString());
        }
    }
}
