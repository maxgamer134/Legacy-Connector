package org.kylebeep.legacyconnector.mixin;

import net.minecraft.world.level.chunk.LevelChunk;
import org.kylebeep.legacyconnector.core.GameTiles;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The old games' lists of loaded tile entities show a chest in the moment it is set or taken away ({@link GameTiles}). */
@Mixin(LevelChunk.class)
public abstract class LevelChunkTilesChangedMixin {
    @Inject(method = {"setBlockEntity", "removeBlockEntity"}, at = @At("RETURN"))
    private void legacyconnector$tilesChanged(CallbackInfo ci) {
        GameTiles.changed();
    }
}
