package qfx;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

/** Weak observers cover only the AABB of cells read by this bench. Removed benches
 * don't retain a world and unloaded data is never treated as transparent. */
final class LoadedOptics implements OpticalTerrain {
    private static final Set<LoadedOptics> watches=Collections.newSetFromMap(new WeakHashMap<>());
    private final ServerLevel level;
    private int x0=Integer.MAX_VALUE,y0=x0,z0=x0,x1=Integer.MIN_VALUE,y1=x1,z1=x1;
    private long revision;
    LoadedOptics(ServerLevel world){
        level=Objects.requireNonNull(world);checkThread();
        watches.add(this);
    }
    private void checkThread(){
        if(!level.getServer().isSameThread())throw new IllegalStateException("optical terrain needs the server thread");
    }
    static void block(ServerLevel level,BlockPos p){
        if(watches.isEmpty())return;
        for(var w:watches)if(w.level==level&&p.getX()>=w.x0&&p.getX()<=w.x1
                &&p.getZ()>=w.z0&&p.getZ()<=w.z1&&p.getY()>=w.y0&&p.getY()<=w.y1)w.revision++;
    }
    static void chunk(ServerLevel level,int x,int z){
        if(watches.isEmpty())return;
        for(var w:watches)if(w.level==level&&x>=(w.x0>>4)&&x<=(w.x1>>4)
                &&z>=(w.z0>>4)&&z<=(w.z1>>4))w.revision++;
    }
    static void clear(){watches.clear();}
    public int mask(int x,int y,int z){
        checkThread();
        if(y<level.getMinY()||y>level.getMaxY())return 3;
        x0=Math.min(x0,x);x1=Math.max(x1,x);
        y0=Math.min(y0,y);y1=Math.max(y1,y);
        z0=Math.min(z0,z);z1=Math.max(z1,z);
        var chunk=level.getChunkSource().getChunkNow(x>>4,z>>4);
        if(chunk==null)return 3;
        return ShadowField.mask(chunk.getSection(level.getSectionIndex(y)).getBlockState(x&15,y&15,z&15));
    }
    public long revision(){checkThread();return revision;}
}
