package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.world.entity.vehicle.Boat;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSitesLimits1122;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Coremod hook sites {@code CoremodSitesLimits1122.BOAT_THROWS_OUT/BOAT_TAKES_NOBODY}: the 60 ticks out of control of {@code EntityBoat}. A no-op without such a hook. */
@CoremodHook
@Mixin(Boat.class)
public abstract class BoatLimitHook1122Mixin {
    @ModifyExpressionValue(method = "tick", at = @At(value = "CONSTANT", args = "floatValue=60.0F"), require = 0)
    private float legacyconnector$coremodBoatThrowsOut(float limit) {
        return CoremodSitesLimits1122.boatLimit(CoremodSitesLimits1122.BOAT_THROWS_OUT, (Boat) (Object) this, limit);
    }

    @ModifyExpressionValue(method = "interact", at = @At(value = "CONSTANT", args = "floatValue=60.0F"), require = 0)
    private float legacyconnector$coremodBoatTakesNobody(float limit) {
        return CoremodSitesLimits1122.boatLimit(CoremodSitesLimits1122.BOAT_TAKES_NOBODY, (Boat) (Object) this, limit);
    }
}
