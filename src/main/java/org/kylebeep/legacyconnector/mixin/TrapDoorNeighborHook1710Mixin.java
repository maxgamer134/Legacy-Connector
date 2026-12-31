package org.kylebeep.legacyconnector.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesEdits;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Coremod hook site (generic, {@code CoremodSitesEdits.TRAPDOOR}): the head of 1.7.10's {@code BlockTrapDoor.onNeighborBlockChange}.
 * Applied only when a coremod hooks that method ({@code LegacyMixinPlugin.ONLY_WITH_HOOK}).
 */
@CoremodHook
@Mixin(TrapDoorBlock.class)
public abstract class TrapDoorNeighborHook1710Mixin {
    @Inject(method = "neighborChanged", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$coremodNeighbor(BlockState state, Level level, BlockPos pos, Block neighbor, BlockPos from, boolean moving, CallbackInfo ci) {
        if (CoremodSitesEdits.trapdoorTold(state, level, pos, neighbor)) ci.cancel();
    }
}
