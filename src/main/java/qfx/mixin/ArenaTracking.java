package qfx.mixin;

import net.minecraft.server.level.*;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.ChunkPos;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import qfx.VesperRaid;

/** The entire physical court fits inside chunks [-2,1]. Its skyline is a scene at (0,0).
 * Keep the same chunk subscriptions across court crossings. Vanilla still updates simulation,
 * player positions and entity tracking. Only the unmodified void arena takes this path. */
@Mixin(ChunkMap.class)
abstract class ArenaTracking {
    @Shadow @Final private ServerLevel level;
    @Shadow private void applyChunkTrackingView(ServerPlayer p,ChunkTrackingView v){throw new AssertionError();}
    @Shadow private int getPlayerViewDistance(ServerPlayer p){throw new AssertionError();}
    @Unique private static final ChunkTrackingView QFX_COURT=ChunkTrackingView.of(ChunkPos.ZERO,3);
    // The distance manager keys its tickets by chunk. Map both edges of each
    // add/remove to the same anchor, even if a disconnect has already closed the raid.
    // Do not change the actual player section, packets or entity tracking position.
    @Unique private SectionPos qfx$ticket(SectionPos section){
        if(section.x() < -2 || section.x() > 1 || section.z() < -2 || section.z() > 1 ||
                !VesperRaid.defaultCourt(level))return section;
        return SectionPos.of(0,section.y(),0);
    }
    @ModifyArg(method={"updatePlayerStatus","move"},at=@At(value="INVOKE",
            target="Lnet/minecraft/server/level/ChunkMap$DistanceManager;addPlayer(Lnet/minecraft/core/SectionPos;Lnet/minecraft/server/level/ServerPlayer;)V"),index=0,require=2)
    private SectionPos qfx$anchorAdd(SectionPos section){return qfx$ticket(section);}
    @ModifyArg(method={"updatePlayerStatus","move"},at=@At(value="INVOKE",
            target="Lnet/minecraft/server/level/ChunkMap$DistanceManager;removePlayer(Lnet/minecraft/core/SectionPos;Lnet/minecraft/server/level/ServerPlayer;)V"),index=0,require=2)
    private SectionPos qfx$anchorRemove(SectionPos section){return qfx$ticket(section);}
    @Inject(method="updateChunkTracking",at=@At("HEAD"),cancellable=true)
    private void qfx$court(ServerPlayer p,CallbackInfo ci){
        if(!VesperRaid.emptyArena(level)||!VesperRaid.inArena(p)||getPlayerViewDistance(p)<3)return;
        if(Math.abs(p.getX())>25||Math.abs(p.getZ())>25)return;
        if(p.getChunkTrackingView()!=QFX_COURT)applyChunkTrackingView(p,QFX_COURT);
        ci.cancel();
    }
}
