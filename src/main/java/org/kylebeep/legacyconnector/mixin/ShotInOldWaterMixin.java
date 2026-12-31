package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.AbstractHurtingProjectile;
import net.minecraft.world.entity.projectile.ThrowableProjectile;
import org.kylebeep.legacyconnector.v1_12_2.bridge.FluidBridge1122;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Arrows, thrown things and fireballs of the game are slowed by the water of a 1.12.2 mod as by the game's own: 1.12.2 found water by its material, today
 * {@code isInWater} is the game's water alone. How much they keep there (0.6 for an arrow, 0.8 for the others) is the same in both games.
 */
@Mixin({AbstractArrow.class, ThrowableProjectile.class, AbstractHurtingProjectile.class})
public abstract class ShotInOldWaterMixin {
    @ModifyExpressionValue(method = "tick", at = @At(value = "INVOKE", target = "isInWater()Z"), require = 0)
    private boolean legacyconnector$inOldWater(boolean water) {
        return water || FluidBridge1122.inWater((Entity) (Object) this);
    }
}
