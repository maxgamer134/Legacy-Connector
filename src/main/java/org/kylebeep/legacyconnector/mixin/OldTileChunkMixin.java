package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import org.kylebeep.legacyconnector.v1_16_5.migrate.BlockEntity1165;
import org.kylebeep.legacyconnector.v1_16_5.migrate.Hooks1165;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/** A chunk makes a block's block entity for its level ({@link BlockEntity1165#in}), and a client's drops the one the new state has no more ({@link Hooks1165.StateTile}). */
@Mixin(LevelChunk.class)
public abstract class OldTileChunkMixin {
    @Shadow
    @Final
    Level level;

    @WrapOperation(method = {"setBlockState", "createBlockEntity", "promotePendingBlockEntity"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/EntityBlock;newBlockEntity(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)Lnet/minecraft/world/level/block/entity/BlockEntity;"))
    private BlockEntity legacyconnector$forThisLevel(EntityBlock block, BlockPos pos, BlockState state, Operation<BlockEntity> original) {
        return BlockEntity1165.in(level, () -> original.call(block, pos, state));
    }

    /** The first question is the client's: is it another block now? The server's blocks are asked in {@code onRemove}. */
    @ModifyExpressionValue(method = "setBlockState",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/state/BlockState;is(Lnet/minecraft/world/level/block/Block;)Z", ordinal = 0))
    private boolean legacyconnector$sameWithTile(boolean same, @Local(argsOnly = true) BlockState now) {
        return same && !Hooks1165.StateTile.lost(now);
    }
}
