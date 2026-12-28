package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.FlowerPotBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.kylebeep.legacyconnector.v1_20_1.migrate.MixinTargetCompat;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The end of 1.20.1's {@code FlowerPotBlock.use} (a plant put in or taken out), for hooks of its {@code sidedSuccess} call. */
@Mixin(value = FlowerPotBlock.class, priority = 100)
public abstract class FlowerPotUsedLegacy1201Mixin {
    private InteractionResult lc$legacyUsed(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        return InteractionResult.SUCCESS;
    }

    @WrapOperation(method = "useItemOn", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/ItemInteractionResult;sidedSuccess(Z)Lnet/minecraft/world/ItemInteractionResult;"), require = 0)
    private ItemInteractionResult legacyconnector$filled(boolean client, Operation<ItemInteractionResult> original, @Local(argsOnly = true) BlockState state,
            @Local(argsOnly = true) Level level, @Local(argsOnly = true) BlockPos pos, @Local(argsOnly = true) Player player,
            @Local(argsOnly = true) InteractionHand hand, @Local(argsOnly = true) BlockHitResult hit) {
        return (ItemInteractionResult) MixinTargetCompat.itemInteractionResult(lc$legacyUsed(state, level, pos, player, hand, hit), original.call(client));
    }

    @WrapOperation(method = "useWithoutItem", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/InteractionResult;sidedSuccess(Z)Lnet/minecraft/world/InteractionResult;"), require = 0)
    private InteractionResult legacyconnector$emptied(boolean client, Operation<InteractionResult> original, @Local(argsOnly = true) BlockState state,
            @Local(argsOnly = true) Level level, @Local(argsOnly = true) BlockPos pos, @Local(argsOnly = true) Player player, @Local(argsOnly = true) BlockHitResult hit) {
        InteractionResult modern = original.call(client);
        InteractionResult old = lc$legacyUsed(state, level, pos, player, InteractionHand.MAIN_HAND, hit);
        return old == InteractionResult.SUCCESS ? modern : old;
    }
}
