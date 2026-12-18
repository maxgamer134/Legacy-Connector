package org.kylepitcock.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import org.kylepitcock.legacyconnector.v1_12_2.bridge.VanillaSwap1122;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** A vanilla effect a 1.12.2 mod's potion replaced in the registry ({@link VanillaSwap1122}): its ticks run the mod's potion. */
@Mixin(MobEffectInstance.class)
public abstract class VanillaSwapEffectTick1122Mixin {
    @WrapOperation(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/effect/MobEffect;shouldApplyEffectTickThisTick(II)Z"))
    private boolean legacyconnector$swapReady(MobEffect effect, int duration, int amplifier, Operation<Boolean> original) {
        var s = VanillaSwap1122.effectSwapOf(effect);
        Boolean answer = s == null ? null : VanillaSwap1122.shouldApply(s, duration, amplifier);
        return answer != null ? answer : original.call(effect, duration, amplifier);
    }

    @WrapOperation(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/effect/MobEffect;applyEffectTick(Lnet/minecraft/world/entity/LivingEntity;I)Z"))
    private boolean legacyconnector$swapTick(MobEffect effect, LivingEntity entity, int amplifier, Operation<Boolean> original) {
        var s = VanillaSwap1122.effectSwapOf(effect);
        Boolean answer = s == null ? null : VanillaSwap1122.applyEffectTick(s, entity, amplifier);
        return answer != null ? answer : original.call(effect, entity, amplifier);
    }
}
