package qfx;
import static org.junit.jupiter.api.Assertions.*;
import java.io.*;
import java.util.*;
import java.util.zip.*;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

class ProbeTest {
    private VoxelCapture.Grid setup(){
        return new VoxelCapture.Grid(3,.5,new int[343],new byte[49]);
    }
    @Test void sixFacesAndRadialEncoding(){
        var g=setup();
        for(int i=0;i<6;i++){
            int[] xyz={3,3,3};xyz[i/2]+=i%2==0?2:-2;
            g.blocks()[g.index(xyz[0],xyz[1],xyz[2])]=0x10a10000+i;
        }
        for(int face=0;face<6;face++){
            int p=VoxelCapture.face(g,face,0,0);
            assertEquals(9,p>>>24);
            assertEquals(face,p&255);
        }
        g.blocks()[g.index(4,3,3)]=0x1000ff00;
        assertEquals(0x0300ff00,VoxelCapture.face(g,0,0,0));
        assertEquals(0,VoxelCapture.face(g,1,.95,.95));
    }
    @Test void cacheKeyIncludesHeightAndWater() throws Exception {
        var g=setup();
        String k=VoxelCapture.fingerprint(g);
        assertNull(VoxelCapture.render(g,k,null).zip());
        assertNotEquals(k,VoxelCapture.fingerprint(new VoxelCapture.Grid(3,.15,g.blocks(),g.mask())));
        g.mask()[1]=1;
        assertNotEquals(k,VoxelCapture.fingerprint(g));
        assertThrows(IllegalArgumentException.class,()->new VoxelCapture.Grid(33,.5,new int[1],new byte[1]));
    }
    @Test void hiddenBlockDoesNotChangePackedTexture() throws Exception {
        var g=setup();g.blocks()[g.index(4,3,3)]=0x10ffaa30;
        byte[] template=null;
        try(var zip=new ZipInputStream(getClass().getResourceAsStream("/qfx.zip"))){
            for(ZipEntry e;(e=zip.getNextEntry())!=null;)
                if(e.getName().endsWith("/terrain.png")){template=zip.readAllBytes();break;}
        }
        assertNotNull(template);
        var a=VoxelCapture.render(g,"",template);
        g.blocks()[g.index(5,3,3)]=0x1000aaff;
        var b=VoxelCapture.render(g,"",template);
        assertNotEquals(a.fingerprint(),b.fingerprint());
        assertEquals(a.sha1(),b.sha1());
        g.blocks()[g.index(4,3,3)]=0x1000ff00;
        var c=VoxelCapture.render(g,"",template);
        assertNotEquals(c.sha1(),b.sha1());
        assertTrue(c.hits()>0);
    }
    @Test void bothRigFormatsAreRegistered()throws Exception{
        var catalog=new RigCatalog();
        try(var in=getClass().getResourceAsStream("/qfx.zip")){catalog.load(in.readAllBytes());}
        assertNull(catalog.find("missing","bad"));
        assertEquals(9,catalog.find("aster","hover").bones());
        assertEquals(3000,catalog.find("aster","surge").millis());
        assertEquals(5,catalog.find("orbit","turn").bones());
    }
}
