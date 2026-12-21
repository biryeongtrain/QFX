package qfx.engine.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import qfx.Qfx;

@Mixin(ServerLevel.class)
abstract class SurfaceChanges {
    @Inject(method="sendBlockUpdated", at=@At("HEAD"))
    private void qfx$changed(BlockPos at,BlockState before,BlockState after,int flags,CallbackInfo ci){
        if(before!=after)Qfx.changed((ServerLevel)(Object)this,at);
    }
}
