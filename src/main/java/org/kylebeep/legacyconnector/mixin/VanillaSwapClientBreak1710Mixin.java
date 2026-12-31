package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import org.kylebeep.legacyconnector.v1_12_2.bridge.VanillaSwap1122;
import org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaSwap1710;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** A vanilla block a 1.7.10 or 1.12.2 mod replaced in the registry ({@link VanillaSwap1710}, {@link VanillaSwap1122}), broken by the player on the client. */
@Mixin(MultiPlayerGameMode.class)
public abstract class VanillaSwapClientBreak1710Mixin {
    @WrapOperation(method = "destroyBlock", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/Block;playerWillDestroy(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/entity/player/Player;)Lnet/minecraft/world/level/block/state/BlockState;"))
    private BlockState legacyconnector$swapHarvested(Block block, Level level, BlockPos pos, BlockState state, Player player, Operation<BlockState> original) {
        // 1.7.10's client never told a block (PlayerControllerMP.onPlayerDestroyBlock); Forge 1.12.2's removedByPlayer did
        var later = VanillaSwap1122.swapOf(block, state);
        if (later != null) VanillaSwap1122.harvested(later, state, level, pos, player);
        return original.call(block, level, pos, state, player);
    }

    @WrapOperation(method = "destroyBlock", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/state/BlockState;onDestroyedByPlayer(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/entity/player/Player;ZLnet/minecraft/world/level/material/FluidState;)Z"))
    private boolean legacyconnector$swapRemoved(BlockState state, Level level, BlockPos pos, Player player, boolean willHarvest, FluidState fluid, Operation<Boolean> original) {
        var s = VanillaSwap1710.swapOf(state.getBlock(), state);
        Boolean answer = s == null ? null : VanillaSwap1710.removed(s, level, pos, player, willHarvest, () -> original.call(state, level, pos, player, willHarvest, fluid));
        var later = answer != null ? null : VanillaSwap1122.swapOf(state.getBlock(), state);
        if (later != null) answer = VanillaSwap1122.removed(later, state, level, pos, player, willHarvest, () -> original.call(state, level, pos, player, willHarvest, fluid));
        return answer != null ? answer : original.call(state, level, pos, player, willHarvest, fluid);
    }

    @WrapOperation(method = "destroyBlock", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/Block;destroy(Lnet/minecraft/world/level/LevelAccessor;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)V"))
    private void legacyconnector$swapDestroyed(Block block, LevelAccessor level, BlockPos pos, BlockState state, Operation<Void> original) {
        var s = VanillaSwap1710.swapOf(block, state);
        if (s != null) VanillaSwap1710.destroyed(s, state, level, pos);
        var later = VanillaSwap1122.swapOf(block, state);
        if (later != null) VanillaSwap1122.destroyed(later, state, level, pos);
        original.call(block, level, pos, state);
    }
}
