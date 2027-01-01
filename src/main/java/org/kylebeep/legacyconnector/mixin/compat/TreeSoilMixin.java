package org.kylebeep.legacyconnector.mixin.compat;

import forestry.api.arboriculture.genetics.ITree;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import org.kylebeep.legacyconnector.compat.forestry.genetics.TreeHooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** PACK COMPAT (Forestry CE): a sapling also stays on the soils its plant types of Forestry 4 allow ({@link TreeHooks#stands}). */
@Pseudo
@Mixin(targets = "forestry.arboriculture.trees.genetics.Tree", remap = false)
public abstract class TreeSoilMixin {
    @Inject(method = "canStay", at = @At("RETURN"), cancellable = true, require = 0)
    private void legacyconnector$plantTypes(BlockGetter level, BlockPos pos, CallbackInfoReturnable<Boolean> info) {
        if (!info.getReturnValueZ() && TreeHooks.stands((ITree) this, level, pos)) info.setReturnValue(true);
    }
}
