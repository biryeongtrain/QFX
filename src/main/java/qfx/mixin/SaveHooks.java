package qfx.mixin;

import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import qfx.SaveBudget;

@Mixin(MinecraftServer.class)
abstract class SaveHooks {
    @Inject(method="autoSave",at=@At("HEAD"))
    private void qfx$start(CallbackInfo c){SaveBudget.begin((MinecraftServer)(Object)this);}
    @Inject(method="autoSave",at=@At("RETURN"))
    private void qfx$finish(CallbackInfo c){SaveBudget.finish((MinecraftServer)(Object)this);}
}
