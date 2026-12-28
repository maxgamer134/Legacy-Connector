package org.kylebeep.legacyconnector.mixin.compat;

import net.minecraft.client.renderer.block.BlockAndTintGetter;
import org.kylebeep.legacyconnector.compat.fusion.FusionModelParts;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * PACK COMPAT (mod id "fusion" 1.3, translated, with Sodium 0.8): the model conditions on a dimension or a biome ask the level behind Sodium's slice, whose
 * dimension and biome they cannot read ({@link FusionModelParts#level}).
 */
@Pseudo
@Mixin(targets = {"com.supermartijn642.fusion.model.predicates.blockstate.DimensionBlockStateModelPredicate",
        "com.supermartijn642.fusion.model.predicates.blockstate.BiomeBlockStatePredicate"}, remap = false)
public abstract class FusionLevelConditionsMixin {
    @ModifyVariable(method = "test", at = @At("HEAD"), argsOnly = true, ordinal = 0, remap = false, require = 0)
    private BlockAndTintGetter legacyconnector$levelOfSlice(BlockAndTintGetter view) {
        return FusionModelParts.level(view);
    }
}
