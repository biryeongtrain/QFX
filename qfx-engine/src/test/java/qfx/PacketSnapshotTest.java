package qfx;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PacketSnapshotTest {
    @Test void delayedEncoderCanFinishWhileShadowScratchIsReused(){
        var bodies=new ArrayList<>(List.of(0xd51701,1,2,3));
        var sent=View.snapshot(bodies).colors();
        var encoder=sent.iterator();
        assertEquals(0xd51701,encoder.next());
        bodies.clear();
        bodies.addAll(List.of(0xd51701,4,5,6));
        assertEquals(1,encoder.next());
        assertEquals(List.of(0xd51701,1,2,3),sent);
        assertNotEquals(sent,View.snapshot(bodies).colors());
        assertThrows(UnsupportedOperationException.class,()->sent.set(0,0));
    }
}
