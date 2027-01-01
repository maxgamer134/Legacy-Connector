package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.kylebeep.legacyconnector.core.worldgen.SustainedLeaves;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The game's leaves ask an old mod's block beside them whether it keeps them alive ({@link SustainedLeaves}). */
@Mixin(LeavesBlock.class)
public abstract class LeavesSustainedMixin {
    @WrapOperation(method = "updateDistance", require = 0, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/LeavesBlock;getDistanceAt(Lnet/minecraft/world/level/block/state/BlockState;)I"))
    private static int legacyconnector$counted(BlockState beside, Operation<Integer> original, @Local(argsOnly = true) LevelAccessor level,
            @Local BlockPos.MutableBlockPos at) {
        return SustainedLeaves.distance(level, at, beside, original.call(beside));
    }

    @WrapOperation(method = "updateShape", require = 0, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/LeavesBlock;getDistanceAt(Lnet/minecraft/world/level/block/state/BlockState;)I"))
    private int legacyconnector$changed(BlockState beside, Operation<Integer> original, @Local(argsOnly = true) LevelAccessor level,
            @Local(argsOnly = true, ordinal = 1) BlockPos at) {
        return SustainedLeaves.distance(level, at, beside, original.call(beside));
    }
}
