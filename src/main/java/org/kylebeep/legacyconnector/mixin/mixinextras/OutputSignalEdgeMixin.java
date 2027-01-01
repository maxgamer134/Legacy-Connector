package org.kylebeep.legacyconnector.mixin.mixinextras;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.kylebeep.legacyconnector.core.LateWrites;
import org.kylebeep.legacyconnector.core.NeighbourUpdates;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The comparators around a legacy write: {@code hasChunkAt} is true for a chunk that is still being generated, and reading it waits ({@link NeighbourUpdates}). */
@Mixin(Level.class)
public abstract class OutputSignalEdgeMixin {
    @WrapOperation(method = "updateNeighbourForOutputSignal", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"), require = 0)
    private BlockState legacyconnector$notYetLoaded(Level level, BlockPos pos, Operation<BlockState> original,
            @Local(argsOnly = true) BlockPos from, @Local(argsOnly = true) Block source) {
        return LateWrites.waits(level, pos, from, source.defaultBlockState()) || NeighbourUpdates.putOff(level, pos, source.defaultBlockState()) ? Blocks.AIR.defaultBlockState() : original.call(level, pos);
    }
}
