package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;
import org.kylebeep.legacyconnector.core.ExplosionDrops;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Legacy harvest-drop handlers see what an explosion drops, and blocks of 1.14 to 1.18.2 mods are not told of a break ({@link ExplosionDrops}). */
@Mixin(BlockBehaviour.class)
public abstract class ExplosionHarvestMixin {
    @WrapOperation(method = "onExplosionHit", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/state/BlockState;"
            + "spawnAfterBreak(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/item/ItemStack;Z)V"), require = 0)
    private void legacyconnector$afterBreak(BlockState state, ServerLevel level, BlockPos pos, ItemStack tool, boolean experience, Operation<Void> original) {
        if (ExplosionDrops.breaksBlock(state)) original.call(state, level, pos, tool, experience);
    }

    @WrapOperation(method = "onExplosionHit", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/state/BlockState;"
            + "getDrops(Lnet/minecraft/world/level/storage/loot/LootParams$Builder;)Ljava/util/List;"), require = 0)
    private List<ItemStack> legacyconnector$harvest(BlockState state, LootParams.Builder params, Operation<List<ItemStack>> original,
            @Local(argsOnly = true) Level level, @Local(argsOnly = true) BlockPos pos) {
        return ExplosionDrops.through(level, pos, state, original.call(state, params));
    }
}
