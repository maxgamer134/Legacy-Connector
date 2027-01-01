package org.kylebeep.legacyconnector.mixin.mixinextras;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import org.kylebeep.legacyconnector.core.PlacedAdds;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** A block of an old mod hears {@code onBlockAdded} inside the write that places it, before {@code onBlockPlacedBy}: see {@link PlacedAdds}. */
@Mixin(LevelChunk.class)
public abstract class LevelChunkPlacedAddMixin {
    @ModifyExpressionValue(method = "setBlockState", at = @At(value = "FIELD", target = "Lnet/minecraft/world/level/Level;captureBlockSnapshots:Z"))
    private boolean legacyconnector$addedInWrite(boolean recording, @Local(argsOnly = true) BlockState state) {
        return recording && !PlacedAdds.inWrite(state);
    }
}
