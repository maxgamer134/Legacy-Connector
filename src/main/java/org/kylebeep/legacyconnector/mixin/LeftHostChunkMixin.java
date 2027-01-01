package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import org.kylebeep.legacyconnector.core.LeftHost;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** A chunk refuses the host of the block that stood there before, in a block of the game, as it refuses a block entity of another type ({@link LeftHost#left}). */
@Mixin(LevelChunk.class)
public abstract class LeftHostChunkMixin {
    /** What an unfinished chunk hands over when it is finished, written by whomever. */
    @WrapOperation(method = "setBlockEntity", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/entity/BlockEntityType;isValid(Lnet/minecraft/world/level/block/state/BlockState;)Z"))
    private boolean legacyconnector$leftHost(BlockEntityType<?> type, BlockState state, Operation<Boolean> original, BlockEntity be) {
        return original.call(type, state) && !LeftHost.left(be, state);
    }

    /** What the old block's {@code onRemove} did not take away. */
    @WrapOperation(method = "setBlockState", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/entity/BlockEntity;isValidBlockState(Lnet/minecraft/world/level/block/state/BlockState;)Z"))
    private boolean legacyconnector$leftHostInPlace(BlockEntity be, BlockState state, Operation<Boolean> original) {
        return original.call(be, state) && !LeftHost.left(be, state);
    }
}
