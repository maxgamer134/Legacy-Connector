package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** 1.7.10's lower limit of a vertical speed, where a 1.7.10 mod's hook changed the gravity: see {@code CoremodSites.keptFallSpeed}. */
@Mixin(LivingEntity.class)
public abstract class LivingKeptFallSpeed1710Mixin {
    @ModifyExpressionValue(method = "aiStep", at = @At(value = "INVOKE", target = "Ljava/lang/Math;abs(D)D", ordinal = 1), require = 0)
    private double legacyconnector$keptFallSpeed(double speed) {
        return org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites.keptFallSpeed((LivingEntity) (Object) this, speed);
    }
}
