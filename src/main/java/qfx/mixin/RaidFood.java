package qfx.mixin;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.food.FoodData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import qfx.VesperRaid;

@Mixin(FoodData.class)
abstract class RaidFood {
    @Inject(method="tick",at=@At("HEAD"),cancellable=true)
    private void qfx$tick(ServerPlayer player,CallbackInfo ci){
        if(VesperRaid.inArena(player))ci.cancel();
    }
}
