package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.BaseRailBlock;
import org.kylebeep.legacyconnector.core.SolidFaces;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** A rail lies on a mod's block, and leans on one, by the question of the mod's version ({@link SolidFaces.Asker}). */
@Mixin(BaseRailBlock.class)
public abstract class RailAsksOldBlockMixin {
    @WrapOperation(method = "canSurvive", at = @At(value = "INVOKE", target = "canSupportRigidBlock(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;)Z"), require = 0)
    private boolean legacyconnector$oldTop(BlockGetter level, BlockPos pos, Operation<Boolean> original) {
        return legacyconnector$holds(level, pos, original);
    }

    @WrapOperation(method = "shouldBeRemoved", at = @At(value = "INVOKE", target = "canSupportRigidBlock(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;)Z"), require = 0)
    private static boolean legacyconnector$oldTopStays(BlockGetter level, BlockPos pos, Operation<Boolean> original) {
        return legacyconnector$holds(level, pos, original);
    }

    private static boolean legacyconnector$holds(BlockGetter level, BlockPos pos, Operation<Boolean> original) {
        Boolean old = SolidFaces.old(SolidFaces.Asker.RAIL, null, level.getBlockState(pos), level, pos, Direction.UP);
        return old != null ? old : original.call(level, pos);
    }
}
