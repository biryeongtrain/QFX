package kim.biryeong.minigamelib.mixin;

import eu.pb4.mapcanvas.api.utils.VirtualDisplay;
import it.unimi.dsi.fastutil.ints.IntList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** Map Canvas 0.9.1 clears its ID list in destroy() before Netty necessarily encodes it. */
@Mixin(VirtualDisplay.class)
abstract class MapRemovalMixin {
    @ModifyArg(method = "removePlayer", index = 0, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/network/protocol/game/ClientboundRemoveEntitiesPacket;<init>(Lit/unimi/dsi/fastutil/ints/IntList;)V"))
    private IntList qfx$snapshotMapIds(IntList ids) {
        return IntList.of(ids.toIntArray());
    }
}
