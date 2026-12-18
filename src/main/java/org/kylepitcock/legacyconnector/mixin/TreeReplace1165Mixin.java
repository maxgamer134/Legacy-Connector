package org.kylepitcock.legacyconnector.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelSimulatedReader;
import net.minecraft.world.level.levelgen.feature.TreeFeature;
import org.kylepitcock.legacyconnector.v1_16_5.migrate.Hooks1165;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Forge 36's {@code Block.canBeReplacedByLeaves}: the tree feature asked the block where a tree could grow ({@code validTreePos}, {@code isAirOrLeaves}); 1.21.1
 * asks the {@code replaceable_by_trees} and leaves tags. A block of a 1.16 mod that overrides the hook (marked {@link Hooks1165.LeavesReplaceable})
 * answers itself; every other block keeps the tags.
 */
@Mixin(TreeFeature.class)
public abstract class TreeReplace1165Mixin {
    @Inject(method = {"validTreePos", "isAirOrLeaves"}, at = @At("RETURN"), cancellable = true, require = 0)
    private static void legacyconnector$legacyLeavesReplaceable(LevelSimulatedReader level, BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
        Boolean own = Hooks1165.leavesReplaceable(level, pos);
        if (own != null) cir.setReturnValue(own);
    }
}
