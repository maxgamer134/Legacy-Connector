package org.kylebeep.legacyconnector.mixin.mixinextras;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import org.kylebeep.legacyconnector.core.NeighbourUpdates;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * The shape update of a block in a chunk that is not loaded, caused by a legacy write: made when the chunk arrives ({@link NeighbourUpdates}). Still water and
 * lava beside a write that told nobody get none ({@link NeighbourUpdates#staysStill}).
 */
@Mixin(targets = "net.minecraft.world.level.redstone.CollectingNeighborUpdater$ShapeUpdate")
public abstract class ShapeUpdateEdgeMixin {
    @WrapOperation(method = "runNext", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/redstone/NeighborUpdater;executeShapeUpdate(Lnet/minecraft/world/level/LevelAccessor;Lnet/minecraft/core/Direction;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/BlockPos;II)V"),
            require = 0)
    private void legacyconnector$notYetLoaded(LevelAccessor level, Direction side, BlockState changed, BlockPos pos, BlockPos from, int flags, int limit, Operation<Void> original) {
        if (!NeighbourUpdates.putOff(level, pos, changed) && !NeighbourUpdates.staysStill(level, pos, flags)) original.call(level, side, changed, pos, from, flags, limit);
    }
}
