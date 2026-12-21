package qfx;

import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

final class ProjectionTest {
    @Test void dialogueFadeUsesOnlyTheReservedHeaderByte(){
        var anchor=net.minecraft.world.phys.Vec3.ZERO;
        for(int mask=0;mask<256;mask++){
            assertEquals(0x530000|(mask<<8),ShadowSet.encode(anchor,List.of(),null,mask).getFirst());
            for(int flags : new int[]{0,32,64,128,224,255}){
                float optics=(flags+1)+mask/256f;
                assertEquals(flags,(int)optics-1);
                assertEquals(mask,(int)((optics-(int)optics)*256));
            }
        }
    }

    @Test void all55296CellsRoundTripIncludingBit23(){
        int[][] grid=new int[TerrainField.COUNT][TerrainField.WORDS];
        var used=new BitSet();
        for(int z=-24;z<24;z++)for(int x=-24;x<24;x++)for(int y=0;y<24;y++){
            int page=TerrainField.page(x,z);
            int index=page*1536+TerrainField.word(x,y,z)*3+y%3;
            assertFalse(used.get(index));
            used.set(index);
            TerrainField.write(grid[page],x,y,z,(x*7+y*29+z*17)&255);
        }
        assertEquals(48*48*24,used.cardinality());
        for(int z=0;z<48;z++)for(int x=0;x<48;x++)for(int y=0;y<24;y++){
            int page=(x>>3)+6*(z>>3);
            int packed=grid[page][(y/3)*64+(z&7)*8+(x&7)];
            assertEquals(0,packed>>>24);
            assertEquals(((x-24)*7+y*29+(z-24)*17)&255,(packed>>>((y%3)*8))&255);
        }
        TerrainField.write(grid[35],23,23,23,63);
        assertEquals(63,grid[35][511]>>>16);
        TerrainField.write(grid[35],23,23,23,0);
        assertEquals(0,grid[35][511]>>>16);
    }

    @Test void fourPosesHaveSeparateOriginsClipsAndPhases() throws Exception{
        var catalog=new RigCatalog();
        try(var zip=getClass().getResourceAsStream("/qfx-engine.zip")){catalog.load(zip.readAllBytes());}
        var anchor=new net.minecraft.world.phys.Vec3(108.5,-60.111,101.25);
        var poses=new ArrayList<ShadowSet.Pose>();
        int i=0;
        for(String id:List.of("warden","aster/hover","orbit/turn","helix/reach")){
            poses.add(new ShadowSet.Pose(anchor.add(-11.387+i*7.35,i*.655,12.25-i*7.14),Plan02.word(i==0?7:12,23998+i,i),id));i++;
        }
        var data=ShadowSet.encode(anchor,poses,catalog);
        assertEquals(17,data.size());assertEquals(0x530004,data.getFirst());
        for(i=0;i<4;i++){
            var pose=poses.get(i);int slot=1+i*4;
            assertEquals(pose.phase(),data.get(slot));
            assertEquals(catalog.shadowId(pose.clip()),data.get(slot+1)>>>16);
            var v=pose.origin().subtract(anchor);
            var xyz=new double[]{v.x,v.y,v.z};
            for(int k=0;k<3;k++)assertEquals(xyz[k],((data.get(slot+1+k)&65535)-32768)/255.,.002);
        }
        while(poses.size()<ShadowSet.MAX)poses.add(poses.getFirst());
        assertEquals(65,ShadowSet.encode(anchor,poses,catalog).size());
        poses.add(poses.getFirst());
        assertThrows(IllegalArgumentException.class,()->ShadowSet.encode(anchor,poses,catalog));
        assertEquals(List.of(0x530000),ShadowSet.encode(anchor,List.of(),catalog));
    }

    @Test void continuousPhasesSurviveRestartAndDayBoundary(){
        for(long first:new long[]{0,32,23971,24002,75328}){
            for(int n=0;n<4;n++)for(int t=0;t<360;t++){
                int word=Plan02.word(7,Math.floorMod(first-n*27,120L),0);
                assertEquals((t+n*27)%120,Plan02.age(word,first+t)%120);
            }
        }
    }
}
