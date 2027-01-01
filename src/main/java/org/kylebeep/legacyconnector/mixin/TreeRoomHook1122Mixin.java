package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelSimulatedReader;
import net.minecraft.world.level.levelgen.feature.TreeFeature;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSitesLimits1122;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Coremod hook site {@code CoremodSitesLimits1122.TREE_ROOM}: the result of {@code WorldGenAbstractTree.canGrowInto}. A no-op without such a hook. */
@CoremodHook
@Mixin(TreeFeature.class)
public abstract class TreeRoomHook1122Mixin {
    @ModifyExpressionValue(method = "getMaxFreeTreeHeight", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/levelgen/feature/trunkplacers/TrunkPlacer;isFree(Lnet/minecraft/world/level/LevelSimulatedReader;Lnet/minecraft/core/BlockPos;)Z"), require = 0)
    private boolean legacyconnector$coremodTreeRoom(boolean free, @Local(argsOnly = true) LevelSimulatedReader level, @Local BlockPos.MutableBlockPos at) {
        return CoremodSitesLimits1122.TREE_ROOM.listed() ? CoremodSitesLimits1122.treeRoom(level, at, free) : free;
    }
}
