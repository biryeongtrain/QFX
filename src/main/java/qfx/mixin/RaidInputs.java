package qfx.mixin;

import net.minecraft.network.protocol.game.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import qfx.VesperRaid;

/** Route only after vanilla has moved input onto the server thread. Preserve attack animations. */
@Mixin(ServerGamePacketListenerImpl.class)
abstract class RaidInputs {
    @Shadow public ServerPlayer player;
    @Unique private static final String QFX_THREAD="Lnet/minecraft/network/protocol/PacketUtils;ensureRunningOnSameThread(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketListener;Lnet/minecraft/server/level/ServerLevel;)V";

    @Inject(method="handlePunch",at=@At(value="INVOKE",target=QFX_THREAD,shift=At.Shift.AFTER))
    private void qfx$punch(ServerboundPunchPacket packet,CallbackInfo ci){
        if(VesperRaid.inArena(player))VesperRaid.punch(player);
    }
    @Inject(method="handleAttack",at=@At(value="INVOKE",target=QFX_THREAD,shift=At.Shift.AFTER),cancellable=true)
    private void qfx$attack(ServerboundAttackPacket packet,CallbackInfo ci){
        if(!VesperRaid.inArena(player))return;
        player.resetLastActionTime();VesperRaid.punch(player);ci.cancel();
    }
    @Inject(method="handlePlayerAction",at=@At(value="INVOKE",target=QFX_THREAD,shift=At.Shift.AFTER),cancellable=true)
    private void qfx$action(ServerboundPlayerActionPacket packet,CallbackInfo ci){
        if(!VesperRaid.inArena(player))return;
        player.resetLastActionTime();
        player.connection.ackBlockChangesUpTo(packet.getSequence());
        switch(packet.getAction()){
            case START_DESTROY_BLOCK,STAB -> VesperRaid.punch(player);
            case SWAP_ITEM_WITH_OFFHAND -> VesperRaid.swap(player);
            case DROP_ITEM,DROP_ALL_ITEMS -> {
                // The client predicts a drop locally, even when the server never held this weapon.
                VesperRaid.flask(player);VesperRaid.refreshHand(player);
            }
            default -> {}
        }
        ci.cancel();
    }
    @Inject(method="handleContainerClick",at=@At(value="INVOKE",target=QFX_THREAD,shift=At.Shift.AFTER),cancellable=true)
    private void qfx$inventory(ServerboundContainerClickPacket packet,CallbackInfo ci){
        if(qfx.RoleMenu.intercept(player,packet)){ci.cancel();return;}
        if(!VesperRaid.inArena(player))return;
        player.containerMenu.sendAllDataToRemote();
        VesperRaid.refreshHand(player);
        ci.cancel();
    }
    @Inject(method="handleUseItem",at=@At(value="INVOKE",target=QFX_THREAD,shift=At.Shift.AFTER),cancellable=true)
    private void qfx$use(ServerboundUseItemPacket packet,CallbackInfo ci){
        if(!VesperRaid.inArena(player))return;
        player.connection.ackBlockChangesUpTo(packet.sequence());ci.cancel();
    }
    @Inject(method="handleUseItemOn",at=@At(value="INVOKE",target=QFX_THREAD,shift=At.Shift.AFTER),cancellable=true)
    private void qfx$useOn(ServerboundUseItemOnPacket packet,CallbackInfo ci){
        if(!VesperRaid.inArena(player))return;
        player.connection.ackBlockChangesUpTo(packet.sequence());ci.cancel();
    }
    @Inject(method="handleInteract",at=@At(value="INVOKE",target=QFX_THREAD,shift=At.Shift.AFTER),cancellable=true)
    private void qfx$interact(ServerboundInteractPacket packet,CallbackInfo ci){
        if(VesperRaid.inArena(player))ci.cancel();
    }
}
