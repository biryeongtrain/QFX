package qfx;

import java.util.List;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Reuse the exact unit cubes of the flat arena for the common player movement query.
 * Any unknown section, seam, enlarged sweep or nonstandard block falls back to vanilla. */
public final class ArenaFloor {
    private static final int SIZE=48;
    private static final VoxelShape[] cubes=new VoxelShape[SIZE*SIZE];
    private static final List<List<VoxelShape>> cache=new java.util.ArrayList<>(4*SIZE*SIZE);
    private ArenaFloor(){}
    static void prepare(){
        if(!cache.isEmpty())return;
        for(int i=0;i<cubes.length;i++)cubes[i]=Shapes.block().move(i%SIZE-24,63,i/SIZE-24);
        for(int i=0;i<cubes.length;i++){
            cache.add(List.of(cubes[i]));
            int j=Math.min(cubes.length-1,i+1),k=Math.min(cubes.length-1,i+SIZE);
            cache.add(List.of(cubes[i],cubes[j]));
            cache.add(List.of(cubes[i],cubes[k]));
            cache.add(List.of(cubes[i],cubes[j],cubes[k],cubes[Math.min(cubes.length-1,k+1)]));
        }
    }
    static List<VoxelShape> region(int x,int z,int width,int depth){
        return cache.get(((z+24)*SIZE+x+24)*4+width+2*depth);
    }
    private static boolean other(BlockState b){
        return !b.isAir()&&!b.is(Blocks.POLISHED_TUFF)&&!b.is(Blocks.POLISHED_BLACKSTONE);
    }
    public static List<VoxelShape> query(ServerLevel world,AABB box){
        if(box.minY<63.01||box.maxY>77||cache.isEmpty())return null;
        int x=Mth.floor(box.minX),z=Mth.floor(box.minZ);
        int x1=Mth.floor(Math.nextDown(box.maxX)),z1=Mth.floor(Math.nextDown(box.maxZ));
        if(x< -22||z< -22||x1>21||z1>21||x1<x||z1<z||x1-x>1||z1-z>1)return null;
        // Keep vanilla's padded search inside verified sections, including fence overhangs.
        if(((x-2)>>4)!=((x1+2)>>4)||((z-2)>>4)!=((z1+2)>>4))return null;
        var chunk=world.getChunkSource().getChunkNow(x>>4,z>>4);
        if(chunk==null||!chunk.getSection(world.getSectionIndex(64)).hasOnlyAir())return null;
        var bed=chunk.getSection(world.getSectionIndex(63));
        if(bed.maybeHas(ArenaFloor::other))return null;
        if(box.minY>=64)return List.of();
        for(int v=z;v<=z1;v++)for(int u=x;u<=x1;u++)
            if(bed.getBlockState(u&15,15,v&15).isAir())return null;
        return region(x,z,x1-x,z1-z);
    }
}
