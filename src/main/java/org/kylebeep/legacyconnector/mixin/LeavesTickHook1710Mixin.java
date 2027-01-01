package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesEdits;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Coremod hook site (generic, {@code CoremodSitesEdits.LEAVES}): the head of 1.7.10's {@code BlockLeaves.updateTick}. 1.7.10 ticked every leaf block, the modern
 * game only those too far from a log; with a hook all of them are ticked again, and the game's own part still looks at the distance.
 * Applied only when a coremod hooks that method ({@code LegacyMixinPlugin.ONLY_WITH_HOOK}).
 */
@CoremodHook
@Mixin(LeavesBlock.class)
public abstract class LeavesTickHook1710Mixin {
    @ModifyReturnValue(method = "isRandomlyTicking", at = @At("RETURN"), require = 0)
    private boolean legacyconnector$coremodTicks(boolean ticks) {
        return true;
    }

    @Inject(method = "randomTick", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$coremodTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random, CallbackInfo ci) {
        if (CoremodSitesEdits.leavesTicked(state, level, pos)) ci.cancel();
    }
}
