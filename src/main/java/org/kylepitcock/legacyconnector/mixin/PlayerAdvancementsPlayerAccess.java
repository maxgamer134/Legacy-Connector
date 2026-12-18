package org.kylepitcock.legacyconnector.mixin;

import net.minecraft.server.PlayerAdvancements;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The player whose advancements these are (private in 1.21). */
@Mixin(PlayerAdvancements.class)
public interface PlayerAdvancementsPlayerAccess {
    @Accessor("player")
    ServerPlayer legacyconnector$player();
}
