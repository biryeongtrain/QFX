package qfx.mixin;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import qfx.VesperRaid;

@Mixin(Entity.class)
abstract class RaidTracking {
    @Inject(method="startSeenByPlayer",at=@At("TAIL"))
    private void qfx$seen(ServerPlayer viewer,CallbackInfo ci){
        if((Object)this instanceof ServerPlayer actor)VesperRaid.track(actor,viewer,true);
    }
    @Inject(method="stopSeenByPlayer",at=@At("HEAD"))
    private void qfx$unseen(ServerPlayer viewer,CallbackInfo ci){
        if((Object)this instanceof ServerPlayer actor)VesperRaid.track(actor,viewer,false);
    }
}
