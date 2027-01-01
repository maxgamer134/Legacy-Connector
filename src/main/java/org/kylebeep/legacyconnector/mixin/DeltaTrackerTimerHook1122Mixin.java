package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.client.DeltaTracker;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesClock1122;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Coremod hook site (generic, {@code CoremodSitesClock1122.TIMER}): 1.12.2 coremods change the ticks {@code Timer.updateTimer} counted}. A no-op without such a hook.
 */
@CoremodHook
@Mixin(DeltaTracker.Timer.class)
public abstract class DeltaTrackerTimerHook1122Mixin {
    @ModifyReturnValue(method = "advanceTime", at = @At("RETURN"), require = 0)
    private int legacyconnector$coremodClock1122Ticks(int ticks) {
        return CoremodSitesClock1122.TIMER.listed() ? CoremodSitesClock1122.ticks(ticks) : ticks;
    }
}
