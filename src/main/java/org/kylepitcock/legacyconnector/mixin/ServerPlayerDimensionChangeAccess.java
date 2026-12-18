package org.kylepitcock.legacyconnector.mixin;

import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Sets the player's changing-dimension flag (legacy {@code EntityPlayerMP.invulnerableDimensionChange}). */
@Mixin(ServerPlayer.class)
public interface ServerPlayerDimensionChangeAccess {
    @Accessor("isChangingDimension")
    void legacyconnector$setChangingDimension(boolean changing);
}
