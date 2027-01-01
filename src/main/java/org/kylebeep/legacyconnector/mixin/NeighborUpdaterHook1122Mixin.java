package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.redstone.NeighborUpdater;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSitesWhole1122;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesEnds1710;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Coremod hook site {@code CoremodSitesWhole1122.NEIGHBOUR}: {@code World.neighborChanged}, one block told of another's change;
 * 1.7.10's {@code World.notifyBlockOfNeighborChange} is {@code CoremodSitesEnds1710.NEIGHBOR_MAY}. A no-op without such a hook.
 */
@CoremodHook
@Mixin(NeighborUpdater.class)
public interface NeighborUpdaterHook1122Mixin {
    @WrapOperation(method = "executeUpdate", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/state/BlockState;handleNeighborChanged(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/Block;Lnet/minecraft/core/BlockPos;Z)V"), require = 0)
    private static void legacyconnector$coremodNeighbour(BlockState state, Level level, BlockPos pos, Block changed, BlockPos from, boolean moving, Operation<Void> original) {
        if (CoremodSitesEnds1710.NEIGHBOR_MAY.listed() && CoremodSitesEnds1710.untold(level, pos, changed)) return;
        if (!CoremodSitesWhole1122.NEIGHBOUR.listed()) original.call(state, level, pos, changed, from, moving);
        else CoremodSitesWhole1122.neighbour(level, pos, changed, from, () -> original.call(state, level, pos, changed, from, moving));
    }
}
