package org.kylebeep.legacyconnector.mixin;

import net.minecraft.world.level.ClipContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** What a trace asks of blocks and liquids, for {@code CoremodSitesWhole1122.RAY}. */
@Mixin(ClipContext.class)
public interface ClipContextFlagsAccessor1122Mixin {
    @Accessor("block")
    ClipContext.Block legacyconnector$block();

    @Accessor("fluid")
    ClipContext.Fluid legacyconnector$fluid();
}
