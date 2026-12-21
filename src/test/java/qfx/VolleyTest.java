package qfx;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class VolleyTest {
    @Test void positionStyleAndHeadingSurviveTheTint(){
        for(int i=0;i<177;i++)for(int j=0;j<177;j++){
            double x=(i-88)*.25,z=(j-88)*.25;
            int h=(i+j*13)%32,role=j%3,combo=i%3+1;
            double angle=h*Math.PI/16;
            int color=Volley.encode(x,64+(i&1),z,Math.sin(angle),Math.cos(angle),combo,role);
            int pos=color&32767,style=(color>>16)-16;
            assertEquals(x,(pos%177-88)*.25);
            assertEquals(z,(pos/177-88)*.25);
            assertEquals(i&1,color>>15&1);
            assertEquals(role,(style>>5)%3);
            assertEquals(h,style&31);
            assertEquals(combo&1,style/96);
            assertTrue((color>>16)<254);
        }
    }
    @Test void simultaneousAttacksFitOneMesh(){
        for(int i=1;i<=30;i++)assertTrue(Volley.size(i)>=i&&Volley.size(i)<=30);
        assertThrows(IllegalArgumentException.class,()->Volley.size(31));
    }
}
