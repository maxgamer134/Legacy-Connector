package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.phys.BlockHitResult;
import org.kylebeep.legacyconnector.vb1_7_3.VanillaSwapB173;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** A vanilla block a Beta mod replaced on its id runs the hooks of the mod's block ({@link VanillaSwapB173}). One field read for every other block. */
@Mixin(BlockBehaviour.BlockStateBase.class)
public abstract class VanillaSwapB173Mixin {
    @WrapOperation(method = "initCache", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/Block;isRandomlyTicking(Lnet/minecraft/world/level/block/state/BlockState;)Z"))
    private boolean legacyconnector$beta_isRandomlyTicking(Block block, BlockState state, Operation<Boolean> original) {
        if (original.call(block, state)) return true;
        var swap = VanillaSwapB173.of(state);
        return swap != null && swap.ticksRandomly();
    }

    @WrapOperation(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/Block;tick(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;Lnet/minecraft/util/RandomSource;)V"))
    private void legacyconnector$beta_tick(Block block, BlockState state, ServerLevel level, BlockPos pos, RandomSource random, Operation<Void> original) {
        var swap = VanillaSwapB173.of(state);
        if (swap == null || !swap.tick(level, pos)) original.call(block, state, level, pos, random);
    }

    @WrapOperation(method = "randomTick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/Block;randomTick(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;Lnet/minecraft/util/RandomSource;)V"))
    private void legacyconnector$beta_randomTick(Block block, BlockState state, ServerLevel level, BlockPos pos, RandomSource random, Operation<Void> original) {
        var swap = VanillaSwapB173.of(state);
        if (swap == null || !swap.tick(level, pos)) original.call(block, state, level, pos, random);
    }

    @WrapOperation(method = "handleNeighborChanged", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/Block;neighborChanged(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/Block;Lnet/minecraft/core/BlockPos;Z)V"))
    private void legacyconnector$beta_neighborChanged(Block block, BlockState state, Level level, BlockPos pos, Block neighbour, BlockPos from, boolean moving, Operation<Void> original) {
        var swap = VanillaSwapB173.of(state);
        if (swap == null || !swap.neighborChanged(level, pos, neighbour, from)) original.call(block, state, level, pos, neighbour, from, moving);
    }

    @WrapOperation(method = "onPlace", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/Block;onPlace(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Z)V"))
    private void legacyconnector$beta_onPlace(Block block, BlockState state, Level level, BlockPos pos, BlockState before, boolean piston, Operation<Void> original) {
        var swap = VanillaSwapB173.of(state);
        if (swap == null || !swap.onPlace(level, pos, state, before)) original.call(block, state, level, pos, before, piston);
    }

    @WrapOperation(method = "entityInside", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/Block;entityInside(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/entity/Entity;)V"))
    private void legacyconnector$beta_entityInside(Block block, BlockState state, Level level, BlockPos pos, Entity entity, Operation<Void> original) {
        var swap = VanillaSwapB173.of(state);
        if (swap == null || !swap.entityInside(level, pos, entity)) original.call(block, state, level, pos, entity);
    }

    @WrapOperation(method = "attack", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/Block;attack(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/entity/player/Player;)V"))
    private void legacyconnector$beta_attack(Block block, BlockState state, Level level, BlockPos pos, Player player, Operation<Void> original) {
        var swap = VanillaSwapB173.of(state);
        if (swap == null || !swap.attack(level, pos, player)) original.call(block, state, level, pos, player);
    }

    @WrapOperation(method = "onRemove", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/Block;onRemove(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Z)V"))
    private void legacyconnector$beta_onRemove(Block block, BlockState state, Level level, BlockPos pos, BlockState next, boolean piston, Operation<Void> original) {
        var swap = VanillaSwapB173.of(state);
        if (swap != null) swap.onRemove(level, pos, state, next);
        original.call(block, state, level, pos, next, piston);
    }

    @WrapOperation(method = "useItemOn", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/Block;useItemOn(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/InteractionHand;Lnet/minecraft/world/phys/BlockHitResult;)Lnet/minecraft/world/InteractionResult;"))
    private ItemInteractionResult legacyconnector$beta_useItemOn(Block block, ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
            InteractionHand hand, BlockHitResult hit, Operation<ItemInteractionResult> original) {
        var swap = VanillaSwapB173.of(state);
        if (swap != null && swap.uses()) return ItemInteractionResult.TRY_WITH_EMPTY_HAND; // Beta's one click hook follows
        return original.call(block, stack, state, level, pos, player, hand, hit);
    }

    @WrapOperation(method = "useWithoutItem", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/Block;useWithoutItem(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/phys/BlockHitResult;)Lnet/minecraft/world/InteractionResult;"))
    private InteractionResult legacyconnector$beta_useWithoutItem(Block block, BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit,
            Operation<InteractionResult> original) {
        var swap = VanillaSwapB173.of(state);
        return swap != null && swap.uses() ? swap.use(level, pos, player) : original.call(block, state, level, pos, player, hit);
    }

    @WrapOperation(method = "getDrops", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/Block;getDrops(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/storage/loot/LootParams$Builder;)Ljava/util/List;"))
    private List<ItemStack> legacyconnector$beta_getDrops(Block block, BlockState state, LootParams.Builder params, Operation<List<ItemStack>> original) {
        var swap = VanillaSwapB173.of(state);
        List<ItemStack> drops = swap == null ? null : swap.drops(state, params);
        return drops != null ? drops : original.call(block, state, params);
    }
}
