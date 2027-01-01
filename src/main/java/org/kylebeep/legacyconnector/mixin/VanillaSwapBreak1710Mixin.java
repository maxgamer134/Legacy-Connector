package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayerGameMode;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import org.kylebeep.legacyconnector.v1_12_2.bridge.VanillaSwap1122;
import org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaSwap1710;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** A vanilla block a 1.7.10 or 1.12.2 mod replaced in the registry ({@link VanillaSwap1710}, {@link VanillaSwap1122}), broken by a player on the server. */
@Mixin(ServerPlayerGameMode.class)
public abstract class VanillaSwapBreak1710Mixin {
    @WrapOperation(method = "removeBlock", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/state/BlockState;onDestroyedByPlayer(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/entity/player/Player;ZLnet/minecraft/world/level/material/FluidState;)Z"))
    private boolean legacyconnector$swapRemoved(BlockState state, Level level, BlockPos pos, Player player, boolean willHarvest, FluidState fluid, Operation<Boolean> original) {
        // both games told the block right here, after the tool (Item.onBlockDestroyed); the modern playerWillDestroy comes before that
        var s = VanillaSwap1710.swapOf(state.getBlock(), state);
        if (s != null) VanillaSwap1710.harvested(s, state, level, pos, player);
        var swapped = VanillaSwap1122.swapOf(state.getBlock(), state);
        if (swapped != null) VanillaSwap1122.harvested(swapped, state, level, pos, player);
        Boolean answer = s == null ? null : VanillaSwap1710.removed(s, level, pos, player, willHarvest, () -> original.call(state, level, pos, player, willHarvest, fluid));
        var later = answer != null ? null : swapped;
        if (later != null) answer = VanillaSwap1122.removed(later, state, level, pos, player, willHarvest, () -> original.call(state, level, pos, player, willHarvest, fluid));
        return answer != null ? answer : original.call(state, level, pos, player, willHarvest, fluid);
    }

    @WrapOperation(method = "removeBlock", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/Block;destroy(Lnet/minecraft/world/level/LevelAccessor;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)V"))
    private void legacyconnector$swapDestroyed(Block block, LevelAccessor level, BlockPos pos, BlockState state, Operation<Void> original) {
        var s = VanillaSwap1710.swapOf(block, state);
        if (s != null) VanillaSwap1710.destroyed(s, state, level, pos);
        var later = VanillaSwap1122.swapOf(block, state);
        if (later != null) VanillaSwap1122.destroyed(later, state, level, pos);
        original.call(block, level, pos, state);
    }

    @WrapOperation(method = "destroyBlock", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/Block;playerDestroy(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/block/entity/BlockEntity;Lnet/minecraft/world/item/ItemStack;)V"))
    private void legacyconnector$swapHarvest(Block block, Level level, Player player, BlockPos pos, BlockState state, BlockEntity tile, ItemStack tool, Operation<Void> original) {
        var s = VanillaSwap1710.swapOf(block, state);
        if (s != null && VanillaSwap1710.harvest(s, state, level, pos, player)) return;
        var later = VanillaSwap1122.swapOf(block, state);
        if (later == null || !VanillaSwap1122.harvest(later, state, level, pos, player, tile, tool)) original.call(block, level, player, pos, state, tile, tool);
    }
}
