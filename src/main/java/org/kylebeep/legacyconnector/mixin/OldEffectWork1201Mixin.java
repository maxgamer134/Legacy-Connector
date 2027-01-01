package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import org.kylebeep.legacyconnector.v1_20_1.migrate.AskedOverrides1201;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** 1.20.1's {@code MobEffectInstance.tick} did its work through {@code applyEffect(entity)}, which a mod's own effect instance may override. */
@Mixin(MobEffectInstance.class)
public abstract class OldEffectWork1201Mixin {
    @WrapOperation(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/effect/MobEffect;applyEffectTick(Lnet/minecraft/world/entity/LivingEntity;I)Z"), require = 0)
    private boolean legacyconnector$ownWork(MobEffect effect, LivingEntity entity, int amplifier, Operation<Boolean> original) {
        if (!((Object) this instanceof AskedOverrides1201.ApplyEffect own)) return original.call(effect, entity, amplifier);
        own.applyEffect(entity);
        return true; // 1.20.1 had no effect that ends itself
    }
}
