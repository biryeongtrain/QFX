package qfx;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.LivingEntity;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * Occlusion only. One 16 x 12 x 16 page is a chunk footprint of half-height
 * bit columns. Flat pages cost one table entry; only mixed pages get a display.
 * No materials, entity discovery, chunk loads or reads off the level thread.
 */
final class ShadowField {
    static final int WIDTH=7, HEIGHT=9, CELLS=WIDTH*WIDTH*HEIGHT, HEADER=8, MAX_PAGES=64;
    static final int SOLID=0xffffff, INDIRECT=0x6ded00, MAGIC=0xc90000;
    static final boolean ENABLED=Boolean.parseBoolean(System.getProperty("qfx.chromaShadows","true"));
    static int index(int x,int y,int z){return (y*WIDTH+z)*WIDTH+x;}
    static int layer(int blockY){return Math.floorDiv(blockY-4,12);}
    static int bottom(int layer){return 12*layer+4;}
    static int axis(double value){return 0x800000+(int)Math.round(value*4096.);}
    static int mask(BlockState state){
        if(state.isAir())return 0;
        if(state.hasProperty(SlabBlock.TYPE))return switch(state.getValue(SlabBlock.TYPE)){
            case BOTTOM->1;case TOP->2;case DOUBLE->3;
        };
        // Closed, opaque partial blocks are conservative. Transparent glass and water transmit.
        if(state.isSolidRender()||state.is(Blocks.TINTED_GLASS)||state.is(BlockTags.WALLS))return 3;
        if(state.hasProperty(BlockStateProperties.OPEN)&&(state.is(BlockTags.DOORS)||state.is(BlockTags.TRAPDOORS)
                ||state.is(BlockTags.FENCE_GATES)))return state.getValue(BlockStateProperties.OPEN)?0:3;
        return state.canOcclude()?3:0;
    }
    record Key(ServerLevel level,int x,int y,int z){}
    record Page(int fill,int high,List<Integer> columns) {
        static Page pack(int[] data){
            int first=data[0],all=first;
            boolean flat=(first&0xffff00)!=INDIRECT;
            for(int word:data){all|=word;flat&=word==first;}
            int top=32-Integer.numberOfLeadingZeros(all);
            if(flat)return new Page(first,top,null);
            var words=new ArrayList<Integer>(256);
            for(int i:data)words.add(i);
            return new Page(0,top,List.copyOf(words));
        }
    }
    static final Page UNKNOWN=new Page(SOLID,24,null);
    static final Page AIR=new Page(0,0,null);

    // One shared cache per engine lifecycle. Invalidations need no work when there are no lights.
    static final class Cache {
        private final LinkedHashMap<Key,Page> pages=new LinkedHashMap<>(128,.75f,true);
        private final int[] scratch=new int[256];
        private int lastTick=-1,scans;
        private long spent,revision;
        private boolean evicted;
        void clear(){pages.clear();revision++;lastTick=-1;evicted=false;}
        void invalidate(ServerLevel level,BlockPos at){
            if((!pages.isEmpty() && pages.remove(new Key(level,at.getX()>>4,layer(at.getY()),at.getZ()>>4))!=null)||evicted)revision++;
        }
        void chunk(ServerLevel level,int x,int z){
            if(evicted)revision++;
            if(pages.isEmpty())return;
            for(int i=layer(level.getMinY());i<=layer(level.getMaxY());i++)
                if(pages.remove(new Key(level,x,i,z))!=null)revision++;
        }
        private Page get(Key key){
            var cached=pages.get(key);
            if(cached!=null)return cached;
            int tick=key.level.getServer().getTickCount();
            if(tick!=lastTick){lastTick=tick;spent=0;scans=0;}
            if(scans>=32||scans>=2&&spent>=900_000L)return null;
            long begin=System.nanoTime();
            Page result=scan(key);
            scans++;spent+=System.nanoTime()-begin;
            if(pages.size()>=2048){pages.pollFirstEntry();evicted=true;}
            pages.put(key,result);
            return result;
        }
        private Page scan(Key key){
            var world=key.level;
            var chunk=world.getChunkSource().getChunkNow(key.x,key.z);
            if(chunk==null)return UNKNOWN;
            int start=bottom(key.y);
            Arrays.fill(scratch,0);
            boolean any=false;
            for(int h=0;h<12;h++){
                int y=start+h;
                if(y<world.getMinY()||y>world.getMaxY())continue;
                var section=chunk.getSection(world.getSectionIndex(y));
                if(section.hasOnlyAir())continue;
                any=true;
                for(int z=0;z<16;z++)for(int x=0;x<16;x++)
                    scratch[x+z*16]|=mask(section.getBlockState(x,y&15,z))<<(2*h);
            }
            return any?Page.pack(scratch):AIR;
        }
    }
    record Area(int x,int y,int z) {
        static Area around(List<Chroma.Source> lights){
            double x0=Double.POSITIVE_INFINITY,y0=x0,z0=x0,x1=-x0,y1=x1,z1=x1;
            for(var l:lights){
                Vec3 p=l.origin().add(l.travel().scale(.5));
                double r=range(l);
                x0=Math.min(x0,p.x-r);x1=Math.max(x1,p.x+r);
                y0=Math.min(y0,p.y-r);y1=Math.max(y1,p.y+r);
                z0=Math.min(z0,p.z-r);z1=Math.max(z1,p.z+r);
            }
            return new Area(((int)Math.floor((x0+x1)*.5)>>4)-3,layer((int)Math.floor((y0+y1)*.5))-4,
                            ((int)Math.floor((z0+z1)*.5)>>4)-3);
        }
    }
    static double range(Chroma.Source lamp){
        return lamp.radius()+(lamp.shape()==Chroma.RING?4.25:.125)+lamp.travel().length()*.5;
    }
    private static double gap(double center,int lo,int size){
        return Math.max(0,Math.max(lo-center,center-(lo+size)));
    }
    private final Key[] keys=new Key[CELLS];
    private final double[] order=new double[CELLS];
    private final List<Integer> indices=new ArrayList<>();
    private final Page[] displayed=new Page[MAX_PAGES];
    private final int[] words=new int[HEADER+CELLS];
    private final View view;
    private final Cache cache;
    private Area area;
    private Vec3 anchor,seed;
    private long revision;
    private int count;
    int overlayPages(){return area==null?-1:count;}
    private boolean pending;

    ShadowField(View view,Cache cache){this.view=view;this.cache=cache;}

    void bind(Vec3 origin,List<Chroma.Source> lights){
        anchor=origin;
        area=Area.around(lights);
        var main=lights.getFirst();
        seed=main.origin().add(main.travel().scale(.5));
        Arrays.fill(keys,null);
        indices.clear();
        for(var l:lights){
            var p=l.origin().add(l.travel().scale(.5));
            double r=range(l);
            for(int y=0;y<HEIGHT;y++){
                double dy=gap(p.y,bottom(y+area.y),12);
                if(dy>r)continue;
                for(int z=0;z<WIDTH;z++){
                    double dz=gap(p.z,(z+area.z)*16,16);
                    if(dy*dy+dz*dz>r*r)continue;
                    for(int x=0;x<WIDTH;x++){
                        double dx=gap(p.x,(x+area.x)*16,16);
                        double d=dx*dx+dy*dy+dz*dz;
                        if(d>r*r)continue;
                        int i=index(x,y,z);
                        if(keys[i]==null){
                            keys[i]=new Key(view.p.level(),x+area.x,y+area.y,z+area.z);
                            indices.add(i);
                            order[i]=d;
                        }else order[i]=Math.min(order[i],d);
                    }
                }
            }
        }
        indices.sort(Comparator.comparingDouble(i->order[i]));
        pending=true;
    }
    // One convex empty region around the dominant source. Testing both endpoints
    // skips the entire DDA on open floors. Read the exact transmitted table, so
    // unknown, budgeted-out and stale pages can never enlarge this region.
    static final class EmptyBox {
        final int[] table;
        final Page[] pages;
        EmptyBox(int[] table,Page[] pages){this.table=table;this.pages=pages;}
        private int bits(int x,int layer,int z){
            int slot=table[HEADER+index(x>>4,layer,z>>4)];
            if((slot&0xffff00)!=INDIRECT)return slot;
            return pages[slot&255].columns.get((x&15)+16*(z&15));
        }
        private boolean clear(int x,int z,int lo,int end){
            for(int h=lo;h<end;){
                int y=h/24,next=Math.min(end,(y+1)*24);
                int mask=((1<<(next-h))-1)<<(h-y*24);
                if((bits(x,y,z)&mask)!=0)return false;
                h=next;
            }
            return true;
        }
        private boolean edge(int bound,int start,int end,int lo,int hi,boolean alongX){
            for(int k=start;k<end;k++)
                if(!clear(alongX?k:bound,alongX?bound:k,lo,hi))return false;
            return true;
        }
        private static int pack(int x,int y,int z){return (x<<16)|(y<<8)|z;}
        void update(int x,int y,int z){
            table[5]=table[6]=0;
            final int w=WIDTH*16;
            if(x<0||y<0||z<0||x>=w||y>=HEIGHT*24||z>=w||!clear(x,z,y,y+1))return;
            int lo=y,hi=y+1,x0=x,x1=x+1,z0=z,z1=z+1;
            while(lo>Math.max(0,y-24)&&clear(x,z,lo-1,lo))lo--;
            while(hi<Math.min(HEIGHT*24,y+24)&&clear(x,z,hi,hi+1))hi++;
            boolean west=true,east=true,north=true,south=true;
            // Bound maintenance work even for very large, fully empty fields.
            for(int n=0;n<16&&(west||east||north||south);n++){
                west=west&&x0>0&&edge(x0-1,z0,z1,lo,hi,false);
                east=east&&x1<w&&edge(x1,z0,z1,lo,hi,false);
                if(west)x0--;
                if(east)x1++;
                north=north&&z0>0&&edge(z0-1,x0,x1,lo,hi,true);
                south=south&&z1<w&&edge(z1,x0,x1,lo,hi,true);
                if(north)z0--;
                if(south)z1++;
            }
            table[5]=pack(x0,lo,z0);table[6]=pack(x1,hi,z1);
        }
    }
    private final EmptyBox emptyBox=new EmptyBox(words,displayed);
    private final ArrayList<Integer> bodies=new ArrayList<>(49);
    private void updateBodies(Set<UUID> targets){
        if(targets.isEmpty()&&bodies.isEmpty())return;
        bodies.clear();
        bodies.add(0);
        for(UUID id:targets){
            var entity=view.p.level().getEntityInAnyDimension(id);
            if(!(entity instanceof LivingEntity e)||e.level()!=view.p.level()||!e.isAlive()||e.isSpectator()
                    ||e.isInvisible()||e.isInvisibleTo(view.p)||e.distanceToSqr(view.p)>32*32)continue;
            if(e!=view.p&&(!e.broadcastToPlayer(view.p)||!PlayerLookup.tracking(e).contains(view.p)))continue;
            var bounds=e.getBoundingBox();
            var c=bounds.getCenter().subtract(anchor);
            if(bounds.getYsize()<.01||bounds.getXsize()<.01)continue;
            int width=Math.clamp(Math.round(32.*Math.max(bounds.getXsize(),bounds.getZsize())),1,255);
            int height=Math.clamp(Math.round(32.*bounds.getYsize()),1,255);
            bodies.add((width<<16)|(32768+(int)Math.round(c.x*128.)));
            bodies.add((height<<16)|(32768+(int)Math.round(c.y*128.)));
            bodies.add(32768+(int)Math.round(c.z*128.));
            if(bodies.size()==49)break;
        }
        if(bodies.size()==1){bodies.clear();view.drop("shadeBodies");return;}
        bodies.set(0,0xd51700|((bodies.size()-1)/3));
        view.put("shadeBodies","shade_bodies",anchor,bodies);
    }
    void sync(Set<UUID> targets){
        if(area!=null)updateBodies(targets);
        if(area==null || !pending && revision==cache.revision)return;
        pending=false;revision=cache.revision;
        Arrays.fill(words,SOLID);
        int n=0,top=0;
        for(int i:indices){
            Page page=cache.get(keys[i]);
            if(page==null){pending=true;top=216;continue;}
            if(page.high>0)top=Math.max(top,(i/49)*24+page.high);
            if(page.columns==null){words[HEADER+i]=page.fill;continue;}
            if(n>=MAX_PAGES){top=216;continue;}
            if(displayed[n]!=page){
                view.put("shade"+n,"occlusion/"+n,anchor,page.columns);
                displayed[n]=page;
            }
            words[HEADER+i]=INDIRECT|n++;
        }
        for(int i=n;i<count;i++){view.drop("shade"+i);displayed[i]=null;}
        count=n;
        words[0]=MAGIC|(count<<8)|top;
        words[1]=axis(anchor.x-area.x*16);
        words[2]=axis(anchor.y-bottom(area.y));
        words[3]=axis(anchor.z-area.z*16);
        words[4]=0x1738ad;
        emptyBox.update((int)Math.floor(seed.x)-area.x*16,
                (int)Math.floor(seed.y*2)-bottom(area.y)*2,(int)Math.floor(seed.z)-area.z*16);
        var header=new ArrayList<Integer>(words.length);
        for(int word:words)header.add(word);
        view.put("shadeGrid","shade_grid",anchor,header);
    }
    void clear(){
        if(area==null)return;
        if(!bodies.isEmpty()){view.drop("shadeBodies");bodies.clear();}
        view.drop("shadeGrid");
        for(int i=0;i<count;i++){view.drop("shade"+i);displayed[i]=null;}
        area=null;anchor=null;count=0;indices.clear();Arrays.fill(keys,null);
    }
}
