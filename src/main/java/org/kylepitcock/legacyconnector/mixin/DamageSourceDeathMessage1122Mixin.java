package org.kylepitcock.legacyconnector.mixin;

import net.minecraft.network.chat.Component;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 1.12's {@code DamageSource.getDeathMessage}: a mod's damage source names the death in its own words. A modern source made from a 1.12
 * source whose class overrides it gives that message; every other source keeps the modern one.
 */
@Mixin(DamageSource.class)
public abstract class DamageSourceDeathMessage1122Mixin {
    @Inject(method = "getLocalizedDeathMessage", at = @At("HEAD"), cancellable = true)
    private void legacyconnector$ownDeathMessage(LivingEntity victim, CallbackInfoReturnable<Component> cir) {
        Component own = legacyconnector.v1_12_2.net.minecraft.util.DamageSource.mcc$ownDeathMessage((DamageSource) (Object) this, victim);
        if (own != null) cir.setReturnValue(own);
    }
}
