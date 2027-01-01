package org.kylebeep.legacyconnector.mixin;

import net.minecraft.client.server.IntegratedServer;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesClock1122;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Coremod hook site (generic, {@code CoremodSitesClock1122.SERVER_TICK}): 1.12.2 coremods run at the start of {@code IntegratedServer.tick}}. A no-op without such a hook.
 */
@CoremodHook
@Mixin(IntegratedServer.class)
public abstract class IntegratedServerTickHook1122Mixin {
    @Inject(method = "tickServer", at = @At("HEAD"), require = 0)
    private void legacyconnector$coremodClock1122ServerTick(CallbackInfo ci) {
        if (CoremodSitesClock1122.SERVER_TICK.listed()) CoremodSitesClock1122.serverTick();
    }
}
