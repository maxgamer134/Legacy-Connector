package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.kylebeep.legacyconnector.v1_12_2.bridge.VanillaSwap1122;
import org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaSwap1710;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** A vanilla block a 1.12.2 mod replaced in the registry ({@link VanillaSwap1122}): its display ticks (particles) run the mod's object. */
@Mixin(ClientLevel.class)
public abstract class VanillaSwapAnimate1122Mixin {
    @WrapOperation(method = "doAnimateTick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/Block;animateTick(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/util/RandomSource;)V"))
    private void legacyconnector$swapAnimate(Block block, BlockState state, Level level, BlockPos pos, RandomSource random, Operation<Void> original) {
        var old = VanillaSwap1710.swapOf(block, state);
        if (old != null && VanillaSwap1710.animateTick(old, level, pos, random, () -> original.call(block, state, level, pos, random))) return;
        var s = VanillaSwap1122.swapOf(block, state);
        if (s == null || !VanillaSwap1122.animateTick(s, state, level, pos, random, () -> original.call(block, state, level, pos, random))) {
            original.call(block, state, level, pos, random);
        }
    }
}
