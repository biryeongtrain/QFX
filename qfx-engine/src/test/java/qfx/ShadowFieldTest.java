package qfx;

import java.io.IOException;
import java.util.*;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static qfx.BudgetModel.Tier;
import static qfx.ShadowField.*;
import static qfx.Tracks.*;
import static qfx.VisualApi.Point;

class ShadowFieldTest {
    @Test void pagesCoverNegativeCoordinatesAndPackWithoutAliases(){
        for(int y=-1024;y<=1024;y++){
            int h=y-bottom(layer(y));
            assertTrue(h>=0&&h<12);
        }
        var slots=new BitSet();
        for(int y=0;y<HEIGHT;y++)for(int z=0;z<WIDTH;z++)for(int x=0;x<WIDTH;x++){
            int key=index(x,y,z);
            assertEquals(x+7*z+49*y,key);
            slots.set(key);
        }
        assertEquals(441,slots.cardinality());
        assertTrue(200+HEADER+CELLS<=650);
        assertEquals(17152,768+256*MAX_PAGES);
        assertEquals(0x800000-64*4096,axis(-64));
        var point=new Vec3(-16.25,-29.75,-.01);
        var area=Area.around(List.of(Chroma.Source.flash(point,1,48,1,0,5)));
        assertTrue(point.x-48>=area.x()*16&&point.x+48<(area.x()+WIDTH)*16);
        assertTrue(point.z-48>=area.z()*16&&point.z+48<(area.z()+WIDTH)*16);
        assertTrue(point.y-48>=bottom(area.y())&&point.y+48<bottom(area.y()+HEIGHT));
    }

    @Test void mixedAndReservedColumnsKeepTheirExactBits(){
        int[] cols=new int[256];
        assertEquals(AIR,Page.pack(cols));
        Arrays.fill(cols,SOLID);
        assertEquals(UNKNOWN,Page.pack(cols));
        Arrays.fill(cols,1<<13);
        var flat=Page.pack(cols);
        assertNull(flat.columns());assertEquals(14,flat.high());assertEquals(1<<13,flat.fill());
        cols[7+3*16]=1<<23;
        var partial=Page.pack(cols);
        assertEquals(24,partial.high());
        Arrays.fill(cols,INDIRECT|1);
        assertEquals(1<<23,partial.columns().get(55));
        assertEquals(INDIRECT|1,Page.pack(cols).columns().get(255));
    }

    @Test void emptyRegionStopsBeforeThinObstaclesAndMissingPages(){
        var table=new int[HEADER+CELLS];
        Arrays.fill(table,SOLID);
        var mixed=new Page[MAX_PAGES];
        var cols=new int[256];
        Arrays.fill(cols,3); // Floor
        cols[8*16+12]|=1<<3; // half a block on a single ray
        mixed[0]=Page.pack(cols);
        table[HEADER+index(2,1,3)]=INDIRECT;
        var region=new EmptyBox(table,mixed);
        region.update(40,28,56);
        assertEquals(32<<16|26<<8|48,table[5]);
        assertEquals(44<<16|48<<8|64,table[6]);
        region.update(40,24,56);
        assertEquals(0,table[6]);
        region.update(40,27,56);
        assertEquals(44,table[6]>>>16);
        table[HEADER+index(2,1,3)]=0;
        region.update(40,27,56);
        assertEquals(48,table[6]>>>16);
        table[HEADER+index(2,1,3)]=SOLID;
        region.update(40,27,56);
        assertEquals(0,table[6]);
    }

    @Test void movingLightKeepsTimeTravelAndShadowRequirementInOneRecord(){
        var start=new Point(10,5,-2);
        var lamp=new Light(start,0xff6600,9,2);
        var motion=new MovingPoint(lamp,new Point(-5.875,6.25,-3.5));
        var src=Chroma.Source.moving(motion,47999,255);
        assertEquals(new Vec3(-15.875,1.25,-1.5),src.travel());
        assertEquals(9.125+src.travel().length()*.5,range(src),1.e-9);
        var words=Chroma.encode(src.origin(),List.of(src),Tier.SHOW,true);
        assertEquals(0xc7c132,words.getFirst());
        assertEquals(7,words.get(2)>>>16);
        assertEquals(0xff0000|23999,words.get(5));
        assertEquals(0x018a74,words.getLast());
        assertFalse(src.expired(48253));assertTrue(src.expired(48254));
        assertThrows(IllegalArgumentException.class,()->new MovingPoint(lamp,new Point(26,5,-2)));
        assertThrows(IllegalArgumentException.class,()->new MovingPoint(new Light(start,1,3,1,Shape.SPOT,0,0),start));
    }

    @Test void requireMatchingAuthoringArchive()throws IOException{
        try(var file=Objects.requireNonNull(getClass().getResourceAsStream("/qfx-engine.zip"))){
            Packs.requireShadowAssets(file.readAllBytes());
        }
        assertThrows(IOException.class,()->Packs.requireShadowAssets(new byte[0]));
    }
}
