package org.kylebeep.legacyconnector.mixin.mixinextras;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalBooleanRef;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.CommonHooks;
import org.kylebeep.legacyconnector.v1_20_1.migrate.BlockExperience1201;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * A translated mod's block that nobody mined gives its experience in {@code spawnAfterBreak} ({@link BlockExperience1201}); the drops' own is given beside it
 * only where the mod's method handed on to the game's.
 */
@Mixin(value = CommonHooks.class, remap = false)
public abstract class BlockExperienceGiven1201Mixin {
    @WrapOperation(method = "handleBlockDrops", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/state/BlockState;spawnAfterBreak(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/item/ItemStack;Z)V"),
            require = 0)
    private static void legacyconnector$afterBreak(BlockState state, ServerLevel level, BlockPos pos, ItemStack tool, boolean experience, Operation<Void> original,
            @Local(argsOnly = true) Entity breaker, @Share("legacyconnector$given") LocalBooleanRef given) {
        if (BlockExperience1201.gives(state, breaker)) given.set(!BlockExperience1201.giving(() -> original.call(state, level, pos, tool, true)));
        else original.call(state, level, pos, tool, experience);
    }

    @WrapOperation(method = "handleBlockDrops", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/Block;popExperience(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;I)V"), require = 0)
    private static void legacyconnector$notTwice(Block block, ServerLevel level, BlockPos pos, int amount, Operation<Void> original,
            @Share("legacyconnector$given") LocalBooleanRef given) {
        if (!given.get()) original.call(block, level, pos, amount);
    }
}
