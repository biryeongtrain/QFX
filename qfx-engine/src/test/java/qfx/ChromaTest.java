package qfx;

import java.util.*;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static qfx.BudgetModel.Tier;
import static qfx.VisualApi.*;
import static qfx.Tracks.*;

class ChromaTest {
    private static final Vec3 AT=new Vec3(31841.25,65.75,-27550.5);
    @Test void rejectMalformedLights(){
        var p=new Point(0,0,0);
        assertThrows(IllegalArgumentException.class,()->new Light(p,0xffffff,0,1));
        assertThrows(IllegalArgumentException.class,()->new Light(p,-1,1,1));
        assertThrows(IllegalArgumentException.class,()->new Light(p,0x1000000,1,1));
        assertThrows(IllegalArgumentException.class,()->new Light(p,0xff0011,1,Double.NaN));
        assertThrows(IllegalArgumentException.class,()->new Light(p,1,2,3,Shape.SPOT,0,91));
    }
    @Test void noAbsoluteWorldCoordinatesOrDuplicatesInHeader(){
        var source=Chroma.Source.flash(AT.add(-4.5,.5,8),0xc0ffee,9,1,24003,12);
        var encoded=Chroma.encode(AT,List.of(source),Tier.HIGH);
        assertEquals(List.of(0xc70132,0xc0ffee,0x057b80,0x3f8080,0x248800,0x0c0003,128),encoded);
        assertFalse(source.expired(24014));assertTrue(source.expired(24015));
        assertTrue(Chroma.encode(Vec3.ZERO,List.of(source),Tier.SHOW).isEmpty());
        for(Tier t:List.of(Tier.VANILLA,Tier.SAFE))assertTrue(Chroma.encode(AT,List.of(source),t).isEmpty());
        for(Tier t:List.of(Tier.HIGH,Tier.SHOW)){
            int count=t==Tier.HIGH?16:32;
            var values=Chroma.encode(AT,Collections.nCopies(35,source),t);
            assertEquals(count,(values.getFirst()>>8)&63);
            assertEquals(t==Tier.SHOW,(values.getFirst()&16384)!=0);
            assertEquals(6*count+1,values.size());
            assertTrue(values.stream().allMatch(v->v>=0&&v<=0xffffff));
        }
    }
    @Test void yawAndConeRemainStableAcrossCompaction(){
        var l=new Light(new Point(0,0,0),0xffbd39,9,.7,Shape.SPOT_NARROW,90,90);
        var s=Chroma.Source.steady(AT,l);
        var a=Chroma.encode(AT,List.of(s),Tier.HIGH);
        assertEquals(1,a.get(2)>>>16);
        assertEquals(0xc0ff,a.getLast());
        assertFalse(s.expired(1_000_000));
        assertEquals(a.subList(1,7),Chroma.encode(AT,List.of(s,s),Tier.SHOW).subList(7,13));
    }
}
