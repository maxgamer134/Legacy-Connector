package org.kylepitcock.legacyconnector.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelSimulatedReader;
import net.minecraft.world.level.levelgen.feature.trunkplacers.TrunkPlacer;
import org.kylepitcock.legacyconnector.v1_16_5.migrate.Hooks1165;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Forge 36's {@code Block.canBeReplacedByLogs}: a trunk placer asked the block whether a log could go there; 1.21.1's {@code TrunkPlacer.isFree} asks
 * the tags. A block of a 1.16 mod that overrides the hook (marked {@link Hooks1165.LogsReplaceable}) answers itself.
 */
@Mixin(TrunkPlacer.class)
public abstract class TrunkReplace1165Mixin {
    @Inject(method = "isFree", at = @At("RETURN"), cancellable = true, require = 0)
    private void legacyconnector$legacyLogsReplaceable(LevelSimulatedReader level, BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
        Boolean own = Hooks1165.logsReplaceable(level, pos);
        if (own != null) cir.setReturnValue(own);
    }
}
