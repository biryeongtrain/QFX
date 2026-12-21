package qfx;

import java.io.*;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityLevelChangeEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Fabric entry point. No commands, levels, saved state or automatic player effects. */
public final class Qfx implements ModInitializer {
    static final Logger LOG=LoggerFactory.getLogger("QFX");
    static final boolean QA=Boolean.getBoolean("qfx.qa");
    static final LiveSurface surfaces=new LiveSurface();
    static final ShadowField.Cache occlusion=new ShadowField.Cache();
    static final Packs packs=new Packs();
    private static volatile EffectBus current;

    // Optional first-party host. Independent consumers use effects(server).
    interface Content {
        default String archive(){return "/qfx-engine.zip";}
        default void load(byte[] data)throws IOException {}
        default boolean reserved(ServerPlayer p){return false;}
        default void beforeProjection(ServerPlayer p){}
        default boolean water(ServerPlayer p,Tracks.Zone zone){return false;}
    }
    static Content content=new Content(){};
    static boolean occupied(ServerPlayer p){return content.reserved(p);}

    /** Obtain the active server's bus on its game thread after SERVER_STARTING. */
    public static EffectBus effects(MinecraftServer server){
        var bus=effects();
        if(bus.server!=server)throw new IllegalStateException("QFX belongs to a different server");
        return bus;
    }
    public static EffectBus effects(){
        var bus=current;
        if(bus==null)throw new IllegalStateException("QFX server is not running");
        bus.checkThread();
        return bus;
    }
    public static void changed(ServerLevel level,BlockPos pos){
        var bus=current;
        if(bus!=null&&bus.server==level.getServer()&&bus.server.isSameThread()){
            surfaces.changed(level,pos);
            occlusion.invalidate(level,pos);
            LoadedOptics.block(level,pos);
        }
    }
    @Override public void onInitialize(){
        packs.register();
        ServerChunkEvents.CHUNK_LOAD.register((world,chunk,generated)->{occlusion.chunk(world,chunk.getPos().x(),chunk.getPos().z());LoadedOptics.chunk(world,chunk.getPos().x(),chunk.getPos().z());});
        ServerChunkEvents.CHUNK_UNLOAD.register((world,chunk)->{occlusion.chunk(world,chunk.getPos().x(),chunk.getPos().z());LoadedOptics.chunk(world,chunk.getPos().x(),chunk.getPos().z());});
        ServerLifecycleEvents.SERVER_STARTING.register(server->{
            packs.open();
            current=new EffectBus(server);
        });
        ServerPlayerEvents.AFTER_RESPAWN.register((previous,next,alive)->{
            var bus=current;
            if(bus!=null&&bus.server==previous.level().getServer())bus.detach(previous);
        });
        ServerEntityLevelChangeEvents.AFTER_PLAYER_CHANGE_LEVEL.register((player,from,to)->{
            var bus=current;
            if(bus!=null&&bus.server==to.getServer())bus.detach(player);
        });
        ServerPlayConnectionEvents.DISCONNECT.register((c,server)->server.execute(()->{
            var bus=current;
            if(bus!=null&&bus.server==server&&c.getPlayer().connection==c)bus.detach(c.getPlayer());
        }));
        ServerTickEvents.END_SERVER_TICK.register(server->{
            var bus=current;
            if(bus!=null&&bus.server==server)bus.tick(server.overworld().getGameTime());
        });
        ServerLifecycleEvents.SERVER_STOPPING.register(server->{
            var bus=current;
            if(bus!=null&&bus.server==server)bus.clear();
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server->{
            var bus=current;
            if(bus!=null&&bus.server==server){
                bus.shutdown();
                current=null;
                surfaces.clear();
                occlusion.clear();
                LoadedOptics.clear();
                packs.close();
            }
        });
    }
}
