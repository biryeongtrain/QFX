package qfx.mixin;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.NaturalSpawner;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import qfx.VesperRaid;
import java.util.List;

/** Leave weather, inhabited time, block ticks, other dimensions and custom biomes alone. */
@Mixin(NaturalSpawner.class)
abstract class ArenaSpawning {
    @Inject(method="spawnForChunk",at=@At("HEAD"),cancellable=true)
    private static void qfx$void(ServerLevel level,LevelChunk chunk,NaturalSpawner.SpawnState state,
                                 List<MobCategory> categories,CallbackInfo ci){
        if(VesperRaid.emptyArena(level))ci.cancel();
    }
}
