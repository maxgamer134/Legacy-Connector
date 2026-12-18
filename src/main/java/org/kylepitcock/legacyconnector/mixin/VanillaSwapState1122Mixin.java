package org.kylepitcock.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import org.kylepitcock.legacyconnector.v1_12_2.bridge.VanillaSwap1122;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * A vanilla block a 1.12.2 mod replaced in the registry ({@link VanillaSwap1122}): the state's calls into its block run the mod's object for
 * the hooks its class declares. One field read for every other block.
 */
@Mixin(BlockBehaviour.BlockStateBase.class)
public abstract class VanillaSwapState1122Mixin {
    @WrapOperation(method = "entityInside", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/Block;entityInside(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/entity/Entity;)V"))
    private void legacyconnector$swapEntityInside(Block block, BlockState state, Level level, BlockPos pos, Entity entity, Operation<Void> original) {
        var s = VanillaSwap1122.swapOf(block);
        if (s == null || !VanillaSwap1122.entityInside(s, state, level, pos, entity, () -> original.call(block, state, level, pos, entity))) {
            original.call(block, state, level, pos, entity);
        }
    }

    @WrapOperation(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/Block;tick(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;Lnet/minecraft/util/RandomSource;)V"))
    private void legacyconnector$swapTick(Block block, BlockState state, ServerLevel level, BlockPos pos, RandomSource random, Operation<Void> original) {
        var s = VanillaSwap1122.swapOf(block);
        if (s == null || !VanillaSwap1122.tick(s, state, level, pos, () -> original.call(block, state, level, pos, random))) {
            original.call(block, state, level, pos, random);
        }
    }

    @WrapOperation(method = "randomTick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/Block;randomTick(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;Lnet/minecraft/util/RandomSource;)V"))
    private void legacyconnector$swapRandomTick(Block block, BlockState state, ServerLevel level, BlockPos pos, RandomSource random, Operation<Void> original) {
        var s = VanillaSwap1122.swapOf(block);
        if (s == null || !VanillaSwap1122.randomTick(s, state, level, pos, () -> original.call(block, state, level, pos, random))) {
            original.call(block, state, level, pos, random);
        }
    }

    @WrapOperation(method = "handleNeighborChanged", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/Block;neighborChanged(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/Block;Lnet/minecraft/core/BlockPos;Z)V"))
    private void legacyconnector$swapNeighborChanged(Block block, BlockState state, Level level, BlockPos pos, Block neighbor, BlockPos from, boolean moving,
            Operation<Void> original) {
        var s = VanillaSwap1122.swapOf(block);
        if (s == null || !VanillaSwap1122.neighborChanged(s, state, level, pos, neighbor, from, () -> original.call(block, state, level, pos, neighbor, from, moving))) {
            original.call(block, state, level, pos, neighbor, from, moving);
        }
    }

    @WrapOperation(method = "onPlace", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/Block;onPlace(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Z)V"))
    private void legacyconnector$swapOnPlace(Block block, BlockState state, Level level, BlockPos pos, BlockState old, boolean piston, Operation<Void> original) {
        var s = VanillaSwap1122.swapOf(block);
        if (s == null || !VanillaSwap1122.onPlace(s, state, level, pos, old, () -> original.call(block, state, level, pos, old, piston))) {
            original.call(block, state, level, pos, old, piston);
        }
    }

    @WrapOperation(method = "onRemove", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/Block;onRemove(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Z)V"))
    private void legacyconnector$swapOnRemove(Block block, BlockState state, Level level, BlockPos pos, BlockState next, boolean piston, Operation<Void> original) {
        var s = VanillaSwap1122.swapOf(block);
        if (s == null || !VanillaSwap1122.onRemove(s, state, level, pos, next, () -> original.call(block, state, level, pos, next, piston))) {
            original.call(block, state, level, pos, next, piston);
        }
    }
}
