package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.phys.BlockHitResult;
import org.kylebeep.legacyconnector.v1_12_2.bridge.SwapTarget1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.VanillaSwap1122;
import org.kylebeep.legacyconnector.v1_7_10.bridge.SwapTarget1710;
import org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaSwap1710;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * A vanilla block a 1.7.10 mod replaced in the registry ({@link VanillaSwap1710}): clicks, block events, drops and random ticking ask the mod's object; clicks,
 * block events and random ticking ask a 1.12.2 mod's too ({@link VanillaSwap1122}). The other hooks of both are in {@code VanillaSwapState1122Mixin}. One field read for every other block.
 */
@Mixin(BlockBehaviour.BlockStateBase.class)
public abstract class VanillaSwapState1710Mixin {
    /** Read while the blocks are still being made, so only a block that has a swap may touch the bridge. */
    @WrapOperation(method = "initCache", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/Block;isRandomlyTicking(Lnet/minecraft/world/level/block/state/BlockState;)Z"))
    private boolean legacyconnector$swapRandomTicks(Block block, BlockState state, Operation<Boolean> original) {
        if (original.call(block, state)) return true;
        var s = ((SwapTarget1710) block).legacyconnector$swaps1710() == null ? null : VanillaSwap1710.swapOf(block, state);
        if (s != null && s.ticksRandomly()) return true;
        var later = ((SwapTarget1122) block).legacyconnector$swap1122() == null ? null : VanillaSwap1122.swapOf(block, state);
        return later != null && later.ticksRandomly();
    }

    @WrapOperation(method = "useItemOn", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/Block;useItemOn(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/InteractionHand;Lnet/minecraft/world/phys/BlockHitResult;)Lnet/minecraft/world/ItemInteractionResult;"))
    private ItemInteractionResult legacyconnector$swapUseItemOn(Block block, ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
            InteractionHand hand, BlockHitResult hit, Operation<ItemInteractionResult> original) {
        var s = VanillaSwap1710.swapOf(block, state);
        ItemInteractionResult answer = s == null ? null : VanillaSwap1710.useItemOn(s, state, level, pos, player, hand, hit,
                () -> original.call(block, stack, state, level, pos, player, hand, hit));
        var later = answer != null ? null : VanillaSwap1122.swapOf(block, state);
        if (later != null) answer = VanillaSwap1122.useItemOn(later, state, level, pos, player, hand, hit, () -> original.call(block, stack, state, level, pos, player, hand, hit));
        return answer != null ? answer : original.call(block, stack, state, level, pos, player, hand, hit);
    }

    @WrapOperation(method = "useWithoutItem", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/Block;useWithoutItem(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/phys/BlockHitResult;)Lnet/minecraft/world/InteractionResult;"))
    private InteractionResult legacyconnector$swapUseWithoutItem(Block block, BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit,
            Operation<InteractionResult> original) {
        var s = VanillaSwap1710.swapOf(block, state);
        InteractionResult answer = s == null ? null : VanillaSwap1710.useWithoutItem(s, level, pos, player, hit,
                () -> original.call(block, state, level, pos, player, hit));
        var later = answer != null ? null : VanillaSwap1122.swapOf(block, state);
        if (later != null) answer = VanillaSwap1122.useWithoutItem(later, state, level, pos, player, hit, () -> original.call(block, state, level, pos, player, hit));
        return answer != null ? answer : original.call(block, state, level, pos, player, hit);
    }

    @WrapOperation(method = "attack", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/Block;attack(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/entity/player/Player;)V"))
    private void legacyconnector$swapAttack(Block block, BlockState state, Level level, BlockPos pos, Player player, Operation<Void> original) {
        var s = VanillaSwap1710.swapOf(block, state);
        if (s != null && VanillaSwap1710.attack(s, level, pos, player, () -> original.call(block, state, level, pos, player))) return;
        var later = VanillaSwap1122.swapOf(block, state);
        if (later == null || !VanillaSwap1122.attack(later, level, pos, player, () -> original.call(block, state, level, pos, player))) {
            original.call(block, state, level, pos, player);
        }
    }

    @WrapOperation(method = "triggerEvent", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/Block;triggerEvent(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;II)Z"))
    private boolean legacyconnector$swapTriggerEvent(Block block, BlockState state, Level level, BlockPos pos, int id, int param, Operation<Boolean> original) {
        var s = VanillaSwap1710.swapOf(block, state);
        Boolean answer = s == null ? null : VanillaSwap1710.triggerEvent(s, level, pos, id, param, () -> original.call(block, state, level, pos, id, param));
        var later = answer != null ? null : VanillaSwap1122.swapOf(block, state);
        if (later != null) answer = VanillaSwap1122.triggerEvent(later, state, level, pos, id, param, () -> original.call(block, state, level, pos, id, param));
        return answer != null ? answer : original.call(block, state, level, pos, id, param);
    }

    @WrapOperation(method = "onExplosionHit", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/Block;onExplosionHit(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/Explosion;Ljava/util/function/BiConsumer;)V"))
    private void legacyconnector$swapExplosion(Block block, BlockState state, Level level, BlockPos pos, net.minecraft.world.level.Explosion explosion,
            java.util.function.BiConsumer<ItemStack, BlockPos> drops, Operation<Void> original) {
        if (VanillaSwap1710.swapOf(block, state) == null) original.call(block, state, level, pos, explosion, drops);
        else VanillaSwap1710.explode(explosion.radius(), () -> original.call(block, state, level, pos, explosion, drops));
    }

    @WrapOperation(method = "getDrops", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/Block;getDrops(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/storage/loot/LootParams$Builder;)Ljava/util/List;"))
    private List<ItemStack> legacyconnector$swapDrops(Block block, BlockState state, LootParams.Builder params, Operation<List<ItemStack>> original) {
        var s = VanillaSwap1710.swapOf(block, state);
        List<ItemStack> answer = s == null ? null : VanillaSwap1710.drops(s, state, params);
        var later = answer != null ? null : VanillaSwap1122.swapOf(block, state);
        if (later != null) answer = VanillaSwap1122.drops(later, state, params);
        return answer != null ? answer : original.call(block, state, params);
    }
}
