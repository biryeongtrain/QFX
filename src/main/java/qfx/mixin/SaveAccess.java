package qfx.mixin;

import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(MinecraftServer.class)
public interface SaveAccess {
    @Accessor("ticksUntilAutosave") int qfx$remaining();
    @Accessor("ticksUntilAutosave") void qfx$remaining(int ticks);
}
