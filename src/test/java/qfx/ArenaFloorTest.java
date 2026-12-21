package qfx;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.server.level.ChunkTrackingView;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ArenaFloorTest {
    @Test void floorCacheMatchesSingleBlocksAtIntegerAndChunkBoundaries(){
        ArenaFloor.prepare();
        for(int z=-22;z<=21;z++)for(int x=-22;x<=21;x++)
            for(int dx=0;dx<=1;dx++)for(int dz=0;dz<=1;dz++){
                var list=ArenaFloor.region(x,z,dx,dz);
                assertSame(list,ArenaFloor.region(x,z,dx,dz));
                assertEquals((dx+1)*(dz+1),list.size());
                int index=0;
                for(int v=z;v<=z+dz;v++)for(int u=x;u<=x+dx;u++)
                    assertEquals(new AABB(u,63,v,u+1,64,v+1),list.get(index++).bounds());
            }
    }
    @Test void entireArenaAndSealsRemainStreamed(){
        var view=ChunkTrackingView.of(ChunkPos.ZERO,3);
        for(int x=-24;x<24;x++)for(int z=-24;z<24;z++){
            if(Math.hypot(x+.5,z+.5)<23)assertTrue(view.contains(x>>4,z>>4));
        }
    }
}
