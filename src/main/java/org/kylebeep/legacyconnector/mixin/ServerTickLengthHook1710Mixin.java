package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.server.MinecraftServer;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Coremod hook site (generic, {@code CoremodSites.TICK_MILLIS}): the 50 ms of 1.7.10's server loop. The length is changed in the loop itself, as there: the
 * game's tick rate manager would tell the clients too, which 1.7.10 never did (a mod that slows its clients down sets their timer itself, and both together
 * made them several times slower than the server). Applied only when a coremod hooks that loop.
 */
@CoremodHook
@Mixin(MinecraftServer.class)
public abstract class ServerTickLengthHook1710Mixin {
    @ModifyExpressionValue(method = "runServer", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/ServerTickRateManager;nanosecondsPerTick()J"), require = 0)
    private long legacyconnector$coremodTickLength(long nanos) {
        return CoremodSites.tickNanos(nanos);
    }
}
