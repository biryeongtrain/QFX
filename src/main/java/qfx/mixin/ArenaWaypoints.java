package qfx.mixin;

import com.google.common.collect.Table;
import java.util.Set;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.waypoints.ServerWaypointManager;
import net.minecraft.world.waypoints.WaypointTransmitter;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import qfx.VesperRaid;

/** During combat the participants are registered in the arena manager. Iterate its
 * membership sets, not the connection table being mutated by vanilla. The vanilla
 * connection methods still decide visibility, disconnects, ranges and packet contents. */
@Mixin(ServerWaypointManager.class)
abstract class ArenaWaypoints {
    @Shadow @Final private Set<WaypointTransmitter> waypoints;
    @Shadow @Final private Set<ServerPlayer> players;
    @Shadow @Final private Table<ServerPlayer,WaypointTransmitter,WaypointTransmitter.Connection> connections;
    @Shadow private void updateConnection(ServerPlayer p,WaypointTransmitter t,WaypointTransmitter.Connection c){throw new AssertionError();}
    @Shadow private void createConnection(ServerPlayer p,WaypointTransmitter t){throw new AssertionError();}

    @Unique private boolean qfx$active(ServerPlayer p){
        return VesperRaid.emptyArena(p.level())&&VesperRaid.inArena(p)&&p.level().getWaypointManager()==(Object)this;
    }
    @Unique private void qfx$update(ServerPlayer p,WaypointTransmitter t){
        if(p==t)return;
        var c=connections.get(p,t);
        if(c==null)createConnection(p,t);
        else updateConnection(p,t,c);
    }
    @Inject(method="updateWaypoint(Lnet/minecraft/world/waypoints/WaypointTransmitter;)V",at=@At("HEAD"),cancellable=true)
    private void qfx$broadcast(WaypointTransmitter t,CallbackInfo ci){
        if(!(t instanceof ServerPlayer p)||!qfx$active(p)||!waypoints.contains(t))return;
        for(var receiver:players)qfx$update(receiver,t);
        ci.cancel();
    }
    @Inject(method="updatePlayer",at=@At("HEAD"),cancellable=true)
    private void qfx$receive(ServerPlayer p,CallbackInfo ci){
        if(!qfx$active(p)||!players.contains(p))return;
        for(var t:waypoints)qfx$update(p,t);
        ci.cancel();
    }
}
