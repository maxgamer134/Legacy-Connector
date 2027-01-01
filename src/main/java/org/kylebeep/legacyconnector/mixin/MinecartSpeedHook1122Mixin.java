package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.world.entity.vehicle.AbstractMinecart;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSitesLimits1122;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Coremod hook site {@code CoremodSitesLimits1122.CART_SPEED}: the result of {@code EntityMinecart.getMaximumSpeed}. A no-op without such a hook. */
@CoremodHook
@Mixin(AbstractMinecart.class)
public abstract class MinecartSpeedHook1122Mixin {
    @ModifyReturnValue(method = "getMaxSpeed", at = @At("RETURN"), require = 0)
    private double legacyconnector$coremodCartSpeed(double speed) {
        return CoremodSitesLimits1122.cartSpeed((AbstractMinecart) (Object) this, speed);
    }
}
