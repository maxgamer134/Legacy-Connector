package org.kylebeep.legacyconnector.mixinplugin.late.hurt.mixins;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.kylebeep.legacyconnector.mixinplugin.late.hurt.HurtModes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A 1.20.1 mod's hooks on the amount of a hit, as the loader hands them over. */
@Mixin(LivingEntity.class)
public abstract class OldModMixin {
    @ModifyArg(method = "hurt", index = 1, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;actuallyHurt(Lnet/minecraft/world/damagesource/DamageSource;F)V"))
    private float oldmod$call(float amount) {
        return amount * HurtModes.call;
    }

    @ModifyVariable(method = "actuallyHurt", at = @At("HEAD"), argsOnly = true)
    private float oldmod$head(float amount) {
        return amount * HurtModes.head;
    }

    @ModifyVariable(method = "actuallyHurt", argsOnly = true, at = @At(value = "INVOKE_ASSIGN",
            target = "Lnet/minecraft/world/entity/LivingEntity;getDamageAfterArmorAbsorb(Lnet/minecraft/world/damagesource/DamageSource;F)F"))
    private float oldmod$armor(float amount) {
        return amount * HurtModes.armor;
    }

    @ModifyVariable(method = "actuallyHurt", argsOnly = true, at = @At(value = "INVOKE_ASSIGN",
            target = "Lnet/minecraft/world/entity/LivingEntity;getDamageAfterMagicAbsorb(Lnet/minecraft/world/damagesource/DamageSource;F)F"))
    private float oldmod$magic(float amount) {
        return amount * HurtModes.magic;
    }

    @Inject(method = "actuallyHurt", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/damagesource/CombatTracker;recordDamage(Lnet/minecraft/world/damagesource/DamageSource;F)V"))
    private void oldmod$read(DamageSource source, float amount, CallbackInfo ci) {
        HurtModes.read = amount;
    }
}
