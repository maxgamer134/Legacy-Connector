package org.kylebeep.legacyconnector.mixin.compat;

import forestry.api.arboriculture.ITreeSpecies;
import forestry.api.core.genetics.ILifeStage;
import org.kylebeep.legacyconnector.compat.forestry.genetics.TreeHooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** PACK COMPAT (Forestry CE): the saplings and pollen of a legacy mod's tree have the colours the mod gives them ({@link TreeHooks#colour}). */
@Pseudo
@Mixin(targets = "forestry.arboriculture.trees.TreeSpecies", remap = false)
public abstract class TreeGermlingColourMixin {
    @Inject(method = "getGermlingColor", at = @At("RETURN"), cancellable = true, require = 0)
    private void legacyconnector$ownColours(ILifeStage stage, int pass, CallbackInfoReturnable<Integer> info) {
        info.setReturnValue(TreeHooks.colour(((ITreeSpecies) this).id(), stage, pass, info.getReturnValueI()));
    }
}
