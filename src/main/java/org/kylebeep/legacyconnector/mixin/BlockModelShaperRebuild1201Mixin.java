package org.kylebeep.legacyconnector.mixin;

import java.util.Map;
import net.minecraft.client.renderer.block.BlockModelShaper;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.level.block.state.BlockState;
import org.kylebeep.legacyconnector.v1_20_1.migrate.BakedStateModels1201;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** The block-state model cache is rebuilt from the model manager's map when a legacy BakingCompleted handler wrote to it ({@link BakedStateModels1201}). */
@Mixin(BlockModelShaper.class)
public abstract class BlockModelShaperRebuild1201Mixin {
    @ModifyVariable(method = "replaceCache", at = @At("HEAD"), argsOnly = true)
    private Map<BlockState, BakedModel> legacyconnector$rebuild(Map<BlockState, BakedModel> built) {
        return BakedStateModels1201.cache((BlockModelShaper) (Object) this, built);
    }
}
