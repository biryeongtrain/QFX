package qfx.mixin;

import net.minecraft.server.level.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.level.storage.*;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;
import qfx.*;

@Mixin(ServerPlayer.class)
abstract class RaidPlayer implements Pilgrim {
    @Unique private Ledger qfx$ledger=new Ledger();
    @Override public Ledger qfx$vesper(){return qfx$ledger;}

    @Inject(method="addAdditionalSaveData",at=@At("TAIL"))
    private void qfx$write(ValueOutput output,CallbackInfo ci){qfx$ledger.save(output);}
    @Inject(method="readAdditionalSaveData",at=@At("TAIL"))
    private void qfx$read(ValueInput input,CallbackInfo ci){qfx$ledger.load(input);}
    @Inject(method="restoreFrom(Lnet/minecraft/server/level/ServerPlayer;Z)V",at=@At("TAIL"))
    private void qfx$copy(ServerPlayer previous,boolean alive,CallbackInfo ci){qfx$ledger=Pilgrim.of(previous);}
    @Inject(method="hurtServer",at=@At("HEAD"),cancellable=true)
    private void qfx$damage(ServerLevel level,DamageSource source,float amount,CallbackInfoReturnable<Boolean> cir){
        if(VesperRaid.inArena((ServerPlayer)(Object)this))cir.setReturnValue(false);
    }
}
