package qfx;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.phys.Vec3;

/** A shared 48 x 48 x 24 volume of eight-bit face material IDs. No world reads off the level thread.
 * A dirty column group can replace one 8 x 8 x 24 page, even for a change hidden from the camera.
 * No packed voxels are persisted in the resource pack. */
final class TerrainField {
    record Key(ServerLevel level,int x,int y,int z,int radius,boolean water) {
        Vec3 at(){return new Vec3(x,y+(water?-.1111:.022),z);}
    }
    static final int COUNT=36, WORDS=512, HALF=24, HEIGHT=24, HEADER=860;
    static int page(int x,int z){return (x+HALF)/8+6*((z+HALF)/8);}
    static int word(int x,int y,int z){return (y/3)*64+(z&7)*8+(x&7);}
    static void write(int[] words,int x,int y,int z,int code){
        int shift=(y%3)*8,index=word(x,y,z);
        words[index]=(words[index]&~(255<<shift))|((code&255)<<shift);
    }
    record Page(int[] pixels,List<Integer> colors) {}
    final Key key;
    final Page[] pages=new Page[COUNT];
    private final BlockPos.MutableBlockPos cursor=new BlockPos.MutableBlockPos();
    private final int[] mask=new int[24],scratch=new int[WORDS];
    private final int[] rgb=new int[64];
    final TerrainMaterials.Palette palette=new TerrainMaterials.Palette();
    private final int radius;
    private long dirty,enabled,available;
    private int patrol;
    long serial,steps,changes,maxNs;
    private boolean built;
    int references;
    List<Integer> header;
    TerrainField(Key k){
        key=k;
        radius=Math.clamp(k.radius,6,HALF);
        for(int i=0;i<COUNT;i++){
            int x=i%6*8-HALF,z=i/6*8-HALF;
            if(x<radius&&z<radius&&x+8> -radius&&z+8> -radius)enabled|=1L<<i;
        }
        dirty=enabled;
        rgb[63]=0x596472;
        publish();
    }
    void invalidate(BlockPos at){
        int x=at.getX()-key.x,z=at.getZ()-key.z,y=at.getY()-key.y;
        if(x< -radius||x>=radius||z< -radius||z>=radius||y< -1||y>=HEIGHT)return;
        dirty|=1L<<page(x,z);
    }
    boolean pending(){return dirty!=0;}
    private void publish(){
        var words=new ArrayList<Integer>(HEADER);
        int half=Math.min(12,key.radius/2);
        words.addAll(LiveSurface.encode(((key.water?90:91)<<16)|(half<<8)|key.radius,mask));
        words.add((int)available&0xffffff);words.add((int)(available>>>24));
        words.add(palette.high);
        for(int color:rgb)words.add(color&0xffffff);
        for(int word:palette.words)words.add(word);
        if(words.size()!=HEADER)throw new IllegalStateException("field layout");
        header=List.copyOf(words);serial++;
    }
    void step(boolean urgent){
        if(enabled==0 || (urgent&&dirty==0))return;
        long start=System.nanoTime();
        int id;
        if(urgent){
            id=Long.numberOfTrailingZeros(dirty);
        }else{
            do{id=patrol;patrol=(patrol+1)%COUNT;}while((enabled&(1L<<id))==0);
        }
        dirty&=~(1L<<id);
        readPage(id);
        steps++;maxNs=Math.max(maxNs,System.nanoTime()-start);
        if(!built&&dirty==0){
            built=true;
            if(Qfx.QA)Qfx.LOG.info("field READY at={} wet={} scans={} pages={} maxStepNs={}",key.at(),
            Arrays.stream(mask).map(Integer::bitCount).sum(),steps,Long.bitCount(available),maxNs);
        }
    }
    private void readPage(int id){
        var level=key.level;
        Arrays.fill(scratch,0);
        Page old=pages[id];
        if(old!=null)palette.release(old.pixels);
        int before=palette.changes;
        boolean nonempty=false,modified=false;
        int dx=id%6*8-HALF,dz=id/6*8-HALF;
        int half=Math.min(12,key.radius/2);
        var chunks=level.getChunkSource();
        for(int z=dz;z<dz+8;z++)for(int x=dx;x<dx+8;x++){
            if(x< -radius||x>=radius||z< -radius||z>=radius)continue;
            int wx=key.x+x,wz=key.z+z;
            var chunk=chunks.getChunkNow(wx>>4,wz>>4);
            if(key.water&&x>=-half&&x<half&&z>=-half&&z<half){
                int bit=1<<(x+12),row=mask[z+12];
                boolean wet=chunk!=null&&chunk.getFluidState(cursor.set(wx,key.y-1,wz)).is(FluidTags.WATER);
                int next=wet?row|bit:row&~bit;
                modified|=row!=next;mask[z+12]=next;
            }
            if(chunk==null)continue;
            for(int y=0;y<HEIGHT;y++){
                var state=chunk.getBlockState(cursor.set(wx,key.y+y,wz));
                if(state.isAir())continue;
                var descriptor=TerrainMaterials.select(state,cursor);
                if(descriptor==null&&!state.isSolidRender()&&!state.canOcclude()&&state.getLightEmission()==0)continue;
                var material=state.getMapColor(level,cursor);
                int code=material.id;
                if(code<1||code>=63)code=63;
                else if(rgb[code]==0){rgb[code]=material.col;modified=true;}
                int surface=descriptor==null?192+code:palette.intern(descriptor,code);
                if(surface<192)palette.users[surface]++;
                write(scratch,x,y,z,surface);nonempty=true;
            }
        }
        modified|=before!=palette.changes;
        if((nonempty&&(old==null||!Arrays.equals(scratch,old.pixels)))||(!nonempty&&old!=null)){
            if(nonempty){
                available|=1L<<id;
                int[] copy=scratch.clone();
                var list=new ArrayList<Integer>(WORDS);
                for(int word:copy)list.add(word);
                pages[id]=new Page(copy,List.copyOf(list));
            }else{available&=~(1L<<id);pages[id]=null;}
            changes++;serial++;
            modified|=(old==null||!nonempty);
            if(Qfx.QA&&steps>=COUNT)Qfx.LOG.info("field CHANGE page={} empty={} tick={}",id,!nonempty,level.getServer().overworld().getGameTime());
        }
        if(modified)publish();
        if(Qfx.QA&&before!=palette.changes)Qfx.LOG.info("palette slots={} fallback={} tick={}",palette.high,palette.misses,level.getServer().overworld().getGameTime());
    }
}
