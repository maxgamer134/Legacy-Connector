package org.kylebeep.legacyconnector.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.chunk.LevelChunk;
import org.kylebeep.legacyconnector.core.PendingPlaceholders;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** See {@link PendingPlaceholders}. */
@Mixin(LevelChunk.class)
public abstract class LevelChunkPendingTileMixin {
    @Inject(method = "removeBlockEntity", at = @At("HEAD"))
    private void legacyconnector$noteGoes(BlockPos pos, CallbackInfo ci) {
        PendingPlaceholders.removed(((ChunkAccessPendingTilesAccess) this).legacyconnector$pendingTiles(), pos);
    }
}
