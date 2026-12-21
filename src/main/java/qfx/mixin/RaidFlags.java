package qfx.mixin;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(Entity.class)
public interface RaidFlags {
    @Accessor("DATA_SHARED_FLAGS_ID")
    static EntityDataAccessor<Byte> qfx$flags(){throw new AssertionError();}
    @Accessor("FLAG_INVISIBLE")
    static int qfx$invisible(){throw new AssertionError();}
}
