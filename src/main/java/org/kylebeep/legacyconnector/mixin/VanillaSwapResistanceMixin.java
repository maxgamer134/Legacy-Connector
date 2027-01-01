package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.ExplosionDamageCalculator;
import net.minecraft.world.level.block.state.BlockState;
import org.kylebeep.legacyconnector.v1_12_2.bridge.VanillaSwap1122;
import org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaSwap1710;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** A vanilla block a 1.7.10 or 1.12.2 mod replaced in the registry ({@link VanillaSwap1710}, {@link VanillaSwap1122}) resists an explosion as the mod's block says. */
@Mixin(ExplosionDamageCalculator.class)
public abstract class VanillaSwapResistanceMixin {
    @WrapOperation(method = "getBlockExplosionResistance", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/state/BlockState;getExplosionResistance(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/Explosion;)F"))
    private float legacyconnector$swapResistance(BlockState state, BlockGetter level, BlockPos pos, Explosion explosion, Operation<Float> original) {
        var s = VanillaSwap1710.swapOf(state.getBlock(), state);
        Float answer = s == null ? null : VanillaSwap1710.resistance(s, level, pos, explosion);
        var later = answer != null ? null : VanillaSwap1122.swapOf(state.getBlock(), state);
        if (later != null) answer = VanillaSwap1122.resistance(later, level, pos, explosion);
        return answer != null ? answer : original.call(state, level, pos, explosion);
    }
}
