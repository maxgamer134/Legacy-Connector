package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.kylebeep.legacyconnector.v1_16_5.migrate.BlockEntity1165;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/** World generation makes a block's block entity for the world Forge 36 named: the region where it places a block, the level where it reads one ({@link BlockEntity1165#in}). */
@Mixin(WorldGenRegion.class)
public abstract class OldTileRegionMixin {
    @Shadow
    @Final
    private ServerLevel level;

    @WrapOperation(method = "setBlock", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/EntityBlock;newBlockEntity(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)Lnet/minecraft/world/level/block/entity/BlockEntity;"))
    private BlockEntity legacyconnector$forTheRegion(EntityBlock block, BlockPos pos, BlockState state, Operation<BlockEntity> original) {
        return BlockEntity1165.in((BlockGetter) this, () -> original.call(block, pos, state));
    }

    @WrapOperation(method = "getBlockEntity", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/EntityBlock;newBlockEntity(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)Lnet/minecraft/world/level/block/entity/BlockEntity;"))
    private BlockEntity legacyconnector$forTheLevel(EntityBlock block, BlockPos pos, BlockState state, Operation<BlockEntity> original) {
        return BlockEntity1165.in(level, () -> original.call(block, pos, state));
    }
}
