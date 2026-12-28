package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesWorld;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Coremod hook site (generic, {@code CoremodSitesWorld.RIDER_CONTROLS}): 1.7.10 coremods left some mounts without their rider's steering (no controlling
 * passenger here). A no-op without such hooks.
 */
@CoremodHook
@Mixin(AbstractHorse.class)
public abstract class RiderControlHookMixin {
    @ModifyReturnValue(method = "getControllingPassenger", at = @At("RETURN"), require = 0)
    private LivingEntity legacyconnector$coremodRider(LivingEntity rider) {
        if (rider == null || !CoremodSitesWorld.RIDER_CONTROLS.listed()) return rider;
        return CoremodSitesWorld.riderControls((AbstractHorse) (Object) this) ? rider : null;
    }
}
