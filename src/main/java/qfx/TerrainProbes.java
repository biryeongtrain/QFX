package qfx;

import java.util.*;
import java.util.concurrent.*;
import java.io.*;
import eu.pb4.polymer.autohost.api.ResourcePackDataProvider;
import java.util.zip.*;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.*;
import net.minecraft.server.level.*;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.phys.Vec3;

/** A map author opts in at the receiving plane. The client never receives the raw block grid.
 * The active texture is private to this connection. Unloaded terrain is never generated. */
final class TerrainProbes implements AutoCloseable {
    static final int MAX_AREAS=4, SCAN_BATCH=2048;
    private final Map<UUID,Area> live=new LinkedHashMap<>();
    private final ExecutorService worker=Executors.newSingleThreadExecutor(Thread.ofPlatform().name("qfx-probe").daemon(true).factory());
    private byte[] carrier;
    private int turn;
    void template(byte[] pack)throws IOException{
        try(var zip=new ZipInputStream(new ByteArrayInputStream(pack))){
            for(ZipEntry e;(e=zip.getNextEntry())!=null;){
                if(e.getName().equals("assets/qfx/textures/item/terrain.png")){
                    carrier=zip.readAllBytes();return;
                }
            }
        }
        throw new IOException("QFX terrain carrier missing");
    }
    static void message(ServerPlayer p,String text){
        p.sendSystemMessage(Component.literal("QFX · "+text));
    }
    int request(ServerPlayer p,String mode,int radius){
        var old=live.get(p.getUUID());
        if(mode.equals("off")){detach(p,true);return 1;}
        if(mode.equals("refresh")){
            if(old==null||old.busy())return 0;
            old.start();return 1;
        }
        if(carrier==null){
            message(p,"서버에 반사 데이터가 없습니다.");return 0;
        }
        if(old==null&&live.size()>=MAX_AREAS){message(p,"현재 반사 캡처 한도에 도달했습니다.");return 0;}
        if(old!=null&&old.busy()){message(p,"기존 반사 캡처가 진행 중입니다.");return 0;}
        detach(p,true);
        var a=new Area(p,radius,mode.startsWith("water"),mode.endsWith("watch"));
        live.put(p.getUUID(),a);a.start();
        return 1;
    }
    void tick(long tick,boolean pressure){
        if(live.isEmpty())return;
        int idx=0,chosen=Math.floorMod(turn++,live.size());
        for(var it=live.values().iterator();it.hasNext();){
            Area a=it.next();
            if(a.p.level()!=a.level || !a.p.isAlive()||a.p.position().distanceToSqr(a.origin)>96*96){
                it.remove();a.clear(true);continue;
            }
            if(a.published!=null&&tick>=a.deadline)a.unpublish();
            if(idx++==chosen&&!pressure){
                if(a.grid!=null&&a.future==null)a.step();
                else if(a.watch&&!a.busy()&&tick>=a.next)a.start();
            }
        }
    }
    void detach(ServerPlayer p,boolean send){
        var current=live.get(p.getUUID());
        if(current!=null&&current.p==p){live.remove(p.getUUID());current.clear(send);}
    }
    public void close(){
        for(Area a:live.values())a.clear(true);
        live.clear();worker.shutdownNow();
    }
    private final class Area {
        final ServerPlayer p;
        final ServerLevel level;
        final Vec3 origin;
        final boolean water,watch;
        final View view;
        final int radius,y0,baseX,baseZ;
        final BlockPos.MutableBlockPos cursor=new BlockPos.MutableBlockPos();
        VoxelCapture.Grid grid;
        int cell,scans;
        long maxStep,next,deadline;
        String fingerprint,sentHash;
        volatile HostFiles.Snapshot staged;
        volatile boolean cancelled;
        HostFiles.Snapshot published;
        UUID active;
        Future<?> future;
        Area(ServerPlayer p,int radius,boolean water,boolean watch){
            this.p=p;level=p.level();this.radius=radius;this.water=water;this.watch=watch;view=new View(p);
            origin=new Vec3(p.getBlockX()+.5,Math.floor(p.getY())+(water?-.087:.042),p.getBlockZ()+.5);
            baseX=p.getBlockX()-radius;baseZ=p.getBlockZ()-radius;
            y0=(int)Math.floor(origin.y+1.5);
        }
        boolean busy(){return grid!=null||future!=null;}
        void start(){
            int n=2*radius+1;
            grid=new VoxelCapture.Grid(radius,origin.y+1.5-y0,new int[n*n*n],new byte[n*n]);
            cell=0;scans=0;maxStep=0;
        }
        long now(){return level.getServer().overworld().getGameTime();}
        void step(){
            int n=grid.side(),end=Math.min(cell+SCAN_BATCH,grid.blocks().length);
            long t=System.nanoTime();scans++;
            for(;cell<end;cell++){
                if((cell&63)==0&&System.nanoTime()-t>650_000)break;
                int x=cell%n,z=cell/n%n,y=cell/(n*n);
                cursor.set(baseX+x,y0+y-radius,baseZ+z);
                if(!level.hasChunkAt(cursor)){
                    message(p,"불러온 청크에서만 반사를 만들 수 있습니다.");
                    grid=null;next=now()+400;return;
                }
                var state=level.getBlockState(cursor);
                if(state.isAir())continue;
                if(water&&cursor.getY()==(int)Math.floor(origin.y)&&state.getFluidState().is(FluidTags.WATER))
                    grid.mask()[z*n+x]=1;
                if(!state.getFluidState().isEmpty()&&!state.isSolidRender())continue;
                int emission=state.getLightEmission();
                if(!state.isSolidRender()&&!state.canOcclude()&&emission==0)continue;
                int rgb=state.getMapColor(level,cursor).col&0xffffff;
                grid.blocks()[cell]=((emission+1)<<24)|(rgb==0?0x333641:rgb);
            }
            maxStep=Math.max(maxStep,System.nanoTime()-t);
            if(cell<grid.blocks().length)return;
            var snapshot=grid;var source=carrier;var prev=fingerprint;var oldHash=sentHash;
            grid=null;
            var server=level.getServer();
            future=worker.submit(()->{
                try{
                    var result=VoxelCapture.render(snapshot,prev,source);
                    if(result.zip()!=null&&!result.sha1().equals(oldHash)){
                        if(cancelled)return;
                        var file=HostFiles.stage(result.zip(),result.sha1());
                        staged=file;
                        if(cancelled){file.delete();return;}
                    }
                    server.execute(()->apply(result));
                }catch(Exception e){
                    server.execute(()->{
                        if(live.get(p.getUUID())==this){
                            Qfx.LOG.warn("probe failed",e);message(p,"반사 계산 실패");detach(p,true);
                        }
                    });
                }
            });
        }
        void apply(VoxelCapture.Result r){
            if(live.get(p.getUUID())!=this||!p.isAlive()||level!=p.level())return;
            future=null;next=now()+240;
            if(r.zip()==null){Qfx.LOG.info("probe unchanged {} / {} cells",fingerprint,cell);return;}
            fingerprint=r.fingerprint();
            if(active!=null&&r.sha1().equals(sentHash)){
                Qfx.LOG.info("probe visible data unchanged {} / {} cells (no reload)",r.sha1(),cell);
                return;
            }
            sentHash=r.sha1();
            Qfx.LOG.info("probe generated {} cells={} solidRays={} scanTicks={} maxScanNs={} bakeNs={} bytes={}",
                fingerprint,cell,r.hits(),scans,maxStep,r.nanos(),r.zip().length);
            if(active!=null){view.close();pop(active);unpublish();}
            // A private mid-session overlay must never be merged into the global pack.
            // Publish a fresh capability for this one transfer on the active AutoHost.
            var provider=ResourcePackDataProvider.getActive();
            var context=p.connection.getPacketContext();
            published=staged;staged=null;
            published.register();
            active=UUID.randomUUID();
            var url=provider.getFilePath(context,published.key(),r.sha1());
            // Clean up with a lease instead of listening to client resource pack responses.
            deadline=now()+600;
            p.connection.send(new ClientboundResourcePackPushPacket(active,url,r.sha1(),false,Optional.of(Component.literal("QFX • Reflection"))));
            int tint=(12<<16)|(Math.min(12,radius/2)<<8)|(water?radius:0);
            view.put("reflection","terrain",origin,tint);
            Qfx.LOG.info("probe sent {} {} {}",origin,water,fingerprint);
        }
        void unpublish(){
            if(published!=null){published.remove();published=null;}
        }
        void pop(UUID id){p.connection.send(new ClientboundResourcePackPopPacket(Optional.of(id)));}
        void clear(boolean send){
            if(send){view.close();if(active!=null)pop(active);}
            cancelled=true;
            unpublish();
            var file=staged;
            if(file!=null)file.delete();
            if(future!=null)future.cancel(true);
            grid=null;
        }
    }
}
