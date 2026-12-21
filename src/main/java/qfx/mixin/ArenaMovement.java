package qfx.mixin;

import io.netty.channel.ChannelFutureListener;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.*;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import qfx.VesperRaid;

/** Coalesce consecutive tracker updates while the vanilla tick already defers flushing.
 * Preserve every update and its order. A listener, an unrelated packet, or the end
 * of the current flush interval closes the group. Never queue traffic off-thread. */
@Mixin(ServerCommonPacketListenerImpl.class)
abstract class ArenaMovement {
    @Shadow @Final protected MinecraftServer server;
    @Shadow @Final protected Connection connection;
    @Unique private ArrayList<Packet<? super ClientGamePacketListener>> qfx$moves;
    @Unique private boolean qfx$batch;

    @Inject(method="suspendFlushing",at=@At("RETURN"))
    private void qfx$open(CallbackInfo ci){
        if((Object)this instanceof ServerGamePacketListenerImpl game&&server.isSameThread())
            qfx$batch=VesperRaid.inArena(game.player);
    }
    @Inject(method="send(Lnet/minecraft/network/protocol/Packet;Lio/netty/channel/ChannelFutureListener;)V",at=@At("HEAD"),cancellable=true)
    private void qfx$group(Packet<?> packet,ChannelFutureListener listener,CallbackInfo ci){
        if(!qfx$batch||!server.isSameThread())return;
        if(listener==null&&packet instanceof ClientboundMoveEntityPacket movement)qfx$add(movement);
        else if(listener==null&&packet instanceof ClientboundRotateHeadPacket head)qfx$add(head);
        else if(listener==null&&packet instanceof ClientboundSetEntityMotionPacket velocity)qfx$add(velocity);
        else if(listener==null&&packet instanceof ClientboundEntityPositionSyncPacket sync)qfx$add(sync);
        else {qfx$drain();return;}
        ci.cancel();
    }
    @Unique private void qfx$add(Packet<? super ClientGamePacketListener> packet){
        if(qfx$moves==null)qfx$moves=new ArrayList<>(64);
        qfx$moves.add(packet);
        if(qfx$moves.size()==128)qfx$drain();
    }
    @Unique private void qfx$drain(){
        if(qfx$moves==null||qfx$moves.isEmpty())return;
        Packet<?> send=qfx$moves.size()==1?qfx$moves.getFirst():new ClientboundBundlePacket(List.copyOf(qfx$moves));
        qfx$moves.clear();
        connection.send(send,null,false);
    }
    @Inject(method="resumeFlushing",at=@At("HEAD"))
    private void qfx$close(CallbackInfo ci){
        if(!qfx$batch)return;
        qfx$batch=false;
        qfx$drain();
    }
}
