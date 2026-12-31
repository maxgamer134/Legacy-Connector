package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.kylebeep.legacyconnector.v1_20_1.migrate.MobTypes1201;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A legacy mod's mob is asked for its death sound at every death ({@link MobTypes1201#asksDeathSound}); what it answers is played where 1.21.1 plays one. */
@Mixin(LivingEntity.class)
public abstract class LivingEntityDeathSound1201Mixin {
    @Shadow
    protected abstract SoundEvent getDeathSound();

    /** {@code sounds}: the hit plays a sound, and the game has asked for it. */
    @Inject(method = "hurt", require = 0, at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;die(Lnet/minecraft/world/damagesource/DamageSource;)V"))
    private void legacyconnector$askDeathSound(DamageSource source, float amount, CallbackInfoReturnable<Boolean> cir, @Local(ordinal = 1) boolean sounds) {
        if (!sounds && MobTypes1201.asksDeathSound((LivingEntity) (Object) this)) this.getDeathSound();
    }
}
