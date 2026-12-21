package qfx.mixin;
import net.minecraft.server.players.PlayerList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import qfx.SaveBudget;

@Mixin(PlayerList.class)
abstract class PlayerSaveHooks {
    @Inject(method="saveAll",at=@At("HEAD"),cancellable=true)
    private void qfx$save(CallbackInfo ci){
        if(SaveBudget.players((PlayerList)(Object)this))ci.cancel();
    }
    @Inject(method="saveAll",at=@At("RETURN"))
    private void qfx$done(CallbackInfo ci){SaveBudget.written();}
}
