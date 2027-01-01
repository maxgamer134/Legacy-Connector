package org.kylebeep.legacyconnector.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.FireBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesGen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Coremod hook site (generic, {@code CoremodSitesGen.FIRE_ADDED}): 1.7.10 coremods put a hook first in {@code BlockFire.onBlockAdded}; when it answers true
 * the method ends there. Fire that only ages is no new block. A no-op without such a hook.
 */
@CoremodHook
@Mixin(FireBlock.class)
public abstract class FireAddedHookMixin {
    @Inject(method = "onPlace", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$coremodFireAdded(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean movedByPiston, CallbackInfo ci) {
        if (CoremodSitesGen.FIRE_ADDED.listed() && CoremodSitesGen.fireSet(state, oldState) && CoremodSitesGen.fireAdded(level, pos)) ci.cancel();
    }
}
