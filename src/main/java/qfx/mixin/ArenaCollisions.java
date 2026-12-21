package qfx.mixin;

import java.util.List;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.CollisionGetter;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import qfx.ArenaFloor;
import qfx.VesperRaid;

@Mixin(CollisionGetter.class)
interface ArenaCollisions {
    @Inject(method="getBlockCollisions",at=@At("HEAD"),cancellable=true)
    private void qfx$floor(Entity mover,AABB box,CallbackInfoReturnable<Iterable<VoxelShape>> cir){
        if(!((Object)this instanceof ServerLevel world)||!VesperRaid.emptyArena(world)||
                !(mover instanceof ServerPlayer p)||!VesperRaid.inArena(p))return;
        List<VoxelShape> cubes=ArenaFloor.query(world,box);
        if(cubes!=null)cir.setReturnValue(cubes);
    }
}
