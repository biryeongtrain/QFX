package qfx;

import java.util.*;
import org.junit.jupiter.api.Test;
import static qfx.Requiem.*;
import static qfx.Requiem.Role.*;
import static org.junit.jupiter.api.Assertions.*;

class RequiemTest {
    private Requiem make(int n){return new Requiem(Collections.nCopies(n,BLADE),false,6);}
    private void walk(Requiem r,int ticks){for(int j=0;j<ticks;j++)r.advance();}
    @Test void occupancyAndRoles(){
        assertThrows(IllegalArgumentException.class,()->make(19));
        assertThrows(IllegalArgumentException.class,()->make(31));
        assertThrows(IllegalArgumentException.class,()->new Requiem(List.of(),true,42));
        for(int n=20;n<=30;n++){
            var r=make(n);assertEquals(n*3450,r.hp);
            for(int i=0;i<4;i++){
                int k=i;long count=r.members.stream().filter(m->m.team==k).count();
                assertTrue(count>=5&&count<=8&&count>=r.required);
            }
        }
    }
    @Test void onePlayerCannotStartEitherRaid(){
        for(boolean open:new boolean[]{true,false})
            assertThrows(IllegalArgumentException.class,()->new Requiem(List.of(GUARD),open,4));
    }
    @Test void hitTests(){
        var r=make(20);
        r.move=Move.RETURN;
        assertTrue(r.dangerous(0,13.9,28));assertFalse(r.dangerous(0,14.1,28));
        assertTrue(r.dangerous(0,-10,46));assertFalse(r.dangerous(0,10,46));
        assertTrue(r.dangerous(0,10,64));
        r.direction=32;r.move=Move.LANCE;
        assertTrue(r.dangerous(18,2.59,38));assertFalse(r.dangerous(-18,1,38));
        assertFalse(r.dangerous(8,2.61,38));
        r.move=Move.WHEEL;r.direction=0;
        assertTrue(r.dangerous(0,12,40));assertFalse(r.dangerous(0,12,60));
        assertEquals(4,java.util.stream.IntStream.rangeClosed(1,124).filter(i->i==r.move.nextHit(i)).count());
        r.move=Move.METEOR;r.marks.add(new Point(-5,8));assertTrue(r.dangerous(-4,5,62));assertFalse(r.dangerous(0,0,62));
        r.move=Move.GAP;assertFalse(r.dangerous(9,0,44));assertTrue(r.dangerous(17,0,44));assertTrue(r.dangerous(7,0,44));
    }
    @Test void movingFrontHitsOnceAndCanBeDodged(){
        var r=make(20);var near=r.members.get(0);var far=r.members.get(1);
        r.move=Move.CORE;r.path=new int[16][121][6];
        for(var sample:r.path[3])sample[5]=8*2048;
        near.z=8;far.z=-3;
        walk(r,51);
        assertEquals(42,near.hp);assertEquals(110,far.hp);
        near.z=-3;walk(r,10);assertEquals(110,far.hp);
        r.roll(far);walk(r,8);assertEquals(1,far.evades);
        assertEquals(42,near.hp);assertEquals(110,far.hp);
        r=make(20);r.move=Move.RIM;
        near=r.members.get(0);far=r.members.get(1);near.z=9;far.z=21;
        walk(r,56);assertEquals(57,far.hp);assertEquals(110,near.hp);
        walk(r,14);assertEquals(57,near.hp);assertEquals(57,far.hp);
    }
    @Test void agency(){
        var r=new Requiem(List.of(BLADE,GUARD,CANTOR),true,3);var b=r.members.getFirst();var g=r.members.get(1);var c=r.members.get(2);
        assertEquals(0,r.strike(b,0,1));
        r.move=Move.SWEEP;b.z=7;g.z=7;c.z=7;
        assertEquals(0,r.strike(b,0,1));assertEquals(16,r.strike(b,0,-1));assertEquals(0,r.strike(b,0,-1));
        assertTrue(r.roll(b));assertFalse(r.roll(b));r.hurt(b,90,true);assertEquals(1,b.evades);
        walk(r,9);assertTrue(r.skill(g,0,-1));r.hurt(b,80,true);assertEquals(95,b.hp);
        assertTrue(r.skill(c,0,-1));assertEquals(110,b.hp);assertFalse(r.sip(b));
        r.hurt(b,130,false);assertTrue(r.sip(b));assertEquals(2,b.flasks);assertFalse(r.sip(b));
        r.hurt(g,500,false);assertFalse(r.skill(g,0,1));b.z=-7;
        walk(r,27);assertFalse(g.alive());walk(r,1);assertTrue(g.alive());assertEquals(0,r.sand);
    }
    @Test void lossPaths(){
        var r=make(25);r.move=Move.SEALS;walk(r,170);assertEquals(Result.SILENCE,r.result);
        r=make(30);r.move=Move.KNELL;r.shields=5;walk(r,116);assertEquals(Result.SILENCE,r.result);
        r=make(20);r.members.forEach(f->f.hp=0);r.advance();assertEquals(Result.WIPE,r.result);
        r=make(20);r.tick=ENRAGE-1;r.advance();assertEquals(Result.RAGE,r.result);
    }
    @Test void victoryAtAllSizesWithoutStateShortcuts(){
        for(int n:new int[]{2,3,20,25,30}){
            var r=new Requiem(Collections.nCopies(n,BLADE),n<20,717);
            EnumSet<Move> moves=EnumSet.noneOf(Move.class);
            while(r.fighting()&&r.tick<ENRAGE){
                moves.add(r.move);
                for(Fighter f:r.members){
                    Point target=r.move==Move.SEALS?POSTS[f.team]:new Point(r.bossX,r.bossZ+5.5);
                    f.x=target.x();f.z=target.z();
                    int left=r.move.nextHit(r.age)-r.age;
                    if(left==1&&r.dangerous(f.x,f.z,r.age+1))assertTrue(r.roll(f));
                    if(f.hp<64)r.sip(f);
                    // Save endurance for a dodge and step out of alternate clock-hand strikes.
                    if(r.move==Move.WHEEL){f.x=r.rootX+5;f.z=r.rootZ+6;}
                    double a=Math.atan2(r.bossX-f.x,r.bossZ-f.z);
                    if(f.stamina>=49)r.skill(f,Math.sin(a),Math.cos(a));
                    if(f.stamina>=40)r.strike(f,Math.sin(a),Math.cos(a));
                }
                r.advance();
            }
            assertEquals(Result.VICTORY,r.result,"n="+n);
            assertTrue(moves.containsAll(EnumSet.of(Move.SEALS,Move.RISE,Move.BROKEN,Move.KNELL)));
            assertEquals(r.posts,r.lit());assertEquals(0,r.hp);assertEquals(3,r.phase);
        }
    }
}
