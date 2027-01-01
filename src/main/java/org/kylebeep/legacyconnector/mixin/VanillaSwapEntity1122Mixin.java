package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.kylebeep.legacyconnector.v1_12_2.bridge.VanillaSwap1122;
import org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaSwap1710;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** A vanilla block a 1.12.2 mod replaced in the registry ({@link VanillaSwap1122}): walking, landing and falling on it run the mod's object. */
@Mixin(Entity.class)
public abstract class VanillaSwapEntity1122Mixin {
    @WrapOperation(method = "move", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/Block;stepOn(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/entity/Entity;)V"))
    private void legacyconnector$swapStepOn(Block block, Level level, BlockPos pos, BlockState state, Entity entity, Operation<Void> original) {
        var old = VanillaSwap1710.swapOf(block, state);
        if (old != null && VanillaSwap1710.stepOn(old, level, pos, entity, () -> original.call(block, level, pos, state, entity))) return;
        var s = VanillaSwap1122.swapOf(block, state);
        if (s == null || !VanillaSwap1122.stepOn(s, level, pos, entity, () -> original.call(block, level, pos, state, entity))) {
            original.call(block, level, pos, state, entity);
        }
    }

    @WrapOperation(method = "move", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/Block;updateEntityAfterFallOn(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/world/entity/Entity;)V"))
    private void legacyconnector$swapLanded(Block block, BlockGetter getter, Entity entity, Operation<Void> original) {
        var s = VanillaSwap1122.swapOf(block);
        if (s == null || !VanillaSwap1122.landed(s, entity, () -> original.call(block, getter, entity))) original.call(block, getter, entity);
    }

    @WrapOperation(method = "checkFallDamage", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/Block;fallOn(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/entity/Entity;F)V"))
    private void legacyconnector$swapFallOn(Block block, Level level, BlockState state, BlockPos pos, Entity entity, float distance, Operation<Void> original) {
        var old = VanillaSwap1710.swapOf(block, state);
        if (old != null && VanillaSwap1710.fallOn(old, level, pos, entity, distance, () -> original.call(block, level, state, pos, entity, distance))) return;
        var s = VanillaSwap1122.swapOf(block, state);
        if (s == null || !VanillaSwap1122.fallOn(s, level, pos, entity, distance, () -> original.call(block, level, state, pos, entity, distance))) {
            original.call(block, level, state, pos, entity, distance);
        }
    }
}
