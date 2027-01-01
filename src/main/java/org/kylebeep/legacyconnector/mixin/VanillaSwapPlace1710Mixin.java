package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.kylebeep.legacyconnector.v1_12_2.bridge.VanillaSwap1122;
import org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaSwap1710;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** A vanilla block a 1.7.10 or 1.12.2 mod replaced in the registry ({@link VanillaSwap1710}, {@link VanillaSwap1122}), placed from its item: the mod's object hears who placed it. */
@Mixin(BlockItem.class)
public abstract class VanillaSwapPlace1710Mixin {
    @WrapOperation(method = "place", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/Block;setPlacedBy(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;)V"))
    private void legacyconnector$swapPlacedBy(Block block, Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack, Operation<Void> original) {
        var s = VanillaSwap1710.swapOf(block, state);
        if (s != null) VanillaSwap1710.addedFirst(s, level, pos, state);
        if (s != null && VanillaSwap1710.placedBy(s, level, pos, placer, stack, () -> original.call(block, level, pos, state, placer, stack))) return;
        var later = VanillaSwap1122.swapOf(block, state);
        if (later == null || !VanillaSwap1122.placedBy(later, state, level, pos, placer, stack, () -> original.call(block, level, pos, state, placer, stack))) {
            original.call(block, level, pos, state, placer, stack);
        }
    }
}
