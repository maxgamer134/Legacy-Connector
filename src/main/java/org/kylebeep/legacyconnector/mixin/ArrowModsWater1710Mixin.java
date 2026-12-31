package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.entity.projectile.AbstractArrow;
import org.kylebeep.legacyconnector.core.ModsWater;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** An arrow kept 0.8 of its motion in water (EntityArrow.onUpdate), today's 0.6; one with a number of its own (a trident) keeps that. */
@Mixin(AbstractArrow.class)
public abstract class ArrowModsWater1710Mixin {
    @WrapOperation(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/projectile/AbstractArrow;getWaterInertia()F"))
    private float legacyconnector$oldDrag(AbstractArrow arrow, Operation<Float> original) {
        float now = original.call(arrow);
        return now == 0.6F && ModsWater.only(arrow) ? 0.8F : now;
    }
}
