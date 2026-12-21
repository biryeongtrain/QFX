package qfx;

import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static qfx.Requiem.Role.*;

class MusterTest {
    final UUID one=UUID.randomUUID(),two=UUID.randomUUID(),three=UUID.randomUUID();
    final Muster<String> pool=new Muster<>(2);
    private Muster.State<String> at(long t){
        return pool.snapshot(t,v->!v.equals("away"));
    }
    @Test void selectionPersistsPastTheOldCountdownWithoutAnAutomaticLaunch(){
        pool.enter(one,"cantor",0);pool.enter(two,"guard",0);
        assertEquals(List.of("cantor","guard"),at(0).members());
        assertEquals(List.of("cantor","guard"),at(5000).members());
        assertEquals(2,pool.size());
    }
    @Test void disconnectAndReconnectKeepOnlyTheNewSeat(){
        pool.enter(one,"blade",0);pool.enter(two,"guard",0);
        assertTrue(pool.remove(one,"blade"));
        assertEquals(1,at(300).members().size());
        pool.enter(one,"cantor",339);
        assertFalse(pool.remove(one,"blade"));
        assertEquals(List.of("guard","cantor"),at(340).members());
    }
    @Test void startTakesLatestEligibleMembersAndKeepsLateArrivalsOut(){
        pool.enter(one,"blade",0);pool.enter(two,"guard",0);
        pool.enter(two,"cantor",1);pool.enter(three,"away",2);
        var start=at(2);
        assertEquals(List.of("away"),start.expired());
        assertEquals(List.of("blade","cantor"),start.members());
        pool.enter(three,"guard",3);
        assertEquals(2,start.members().size());
        assertEquals(3,at(3).members().size());
    }
    @Test void belowMinimumDoesNotConsumeTheFirstTicket(){
        pool.enter(one,"blade",0);
        assertTrue(at(0).members().size()<pool.minimum());
        pool.enter(two,"guard",1);
        assertEquals(pool.minimum(),at(1).members().size());
        assertEquals("blade",pool.get(one));
    }
    @Test void ticketsTimeOutAndCapCannotBeBypassed(){
        pool.enter(one,"guard",0);pool.enter(two,"away",0);
        assertEquals(List.of("away"),at(0).expired());
        assertEquals(List.of("guard"),at(2400).members());
        assertEquals(List.of("guard"),at(12000).expired());
        assertTrue(pool.empty());
        for(int i=0;i<30;i++)assertTrue(pool.enter(new UUID(10,i),"p",0));
        assertFalse(pool.enter(one,"p",0));
        assertTrue(pool.enter(new UUID(10,25),"guard",0));
        assertEquals(30,at(1).members().size());
        assertEquals(30,at(12000).expired().size());
    }
    @Test void publicBalanceAndWardCreditAreIndependentFromRanked(){
        for(int n=2;n<=30;n++){
            var r=new Requiem(Collections.nCopies(n,GUARD),true,4);
            assertEquals(n*2680,r.hp);
            assertEquals(n*59,r.breakMax);
            assertTrue(r.posts*r.required<=n);
            r.move=Requiem.Move.LANCE;
            var caster=r.members.getFirst();var ally=r.members.getLast();
            assertTrue(r.skill(caster,0,1));r.hurt(ally,68,true);
            assertEquals(38,caster.prevented);assertEquals(142,ally.hp);
            r.hurt(caster,68,true);assertEquals(38,caster.prevented);
        }
        assertThrows(IllegalArgumentException.class,()->new Requiem(List.of(BLADE),true,0));
        assertThrows(IllegalArgumentException.class,()->new Requiem(List.of(BLADE,GUARD),false,0));
    }
    @Test void smallTeamsNeedToCoordinateBells(){
        var r=new Requiem(List.of(BLADE,CANTOR),true,0);
        r.move=Requiem.Move.SEALS;
        r.members.getFirst().z=-13;r.members.getLast().x=13;
        for(int i=0;i<40;i++)r.advance();
        assertEquals(2,r.lit());
        var fail=new Requiem(List.of(GUARD,BLADE),true,0);
        fail.move=Requiem.Move.SEALS;
        for(int i=0;i<170;i++)fail.advance();
        assertEquals(Requiem.Result.SILENCE,fail.result);
    }
}
