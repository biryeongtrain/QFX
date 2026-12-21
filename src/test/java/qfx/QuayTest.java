package qfx;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

class QuayTest {
    @Test void wedge(){assertTrue(Quay.hazard(1.55,2.1));assertFalse(Quay.hazard(0,-1));assertFalse(Quay.hazard(3,1));assertFalse(Quay.hazard(0,4.1));}
    @Test void telegraphCoverage(){
        int n=0,base=0;
        for(int i=0;i<120;i++){
            if(Quay.warnAt(i,true))n+=Quay.ACCENTS.length;
            if(Quay.warnAt(i,false))base+=Quay.FULL_ARC.length+Quay.SIDES.length;
        }
        assertEquals(28,n);assertEquals(217,base);
        assertEquals(Quay.ACCENTS[0],Quay.FULL_ARC[0]);
        assertEquals(Quay.ACCENTS[6],Quay.FULL_ARC[16]);
        assertTrue(Quay.warnAt(48,true));assertFalse(Quay.warnAt(68,true));
    }
}
