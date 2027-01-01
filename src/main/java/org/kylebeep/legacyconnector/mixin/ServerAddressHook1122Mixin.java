package org.kylebeep.legacyconnector.mixin;

import net.minecraft.client.multiplayer.resolver.ServerAddress;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesClock1122;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Coremod hook site (generic, {@code CoremodSitesClock1122.ADDRESS}): 1.12.2 coremods change the text {@code ServerAddress.fromString} reads}. A no-op without such a hook.
 */
@CoremodHook
@Mixin(ServerAddress.class)
public abstract class ServerAddressHook1122Mixin {
    @ModifyVariable(method = "parseString", at = @At("HEAD"), argsOnly = true, require = 0)
    private static String legacyconnector$coremodClock1122Address(String typed) {
        return CoremodSitesClock1122.ADDRESS.listed() ? CoremodSitesClock1122.address(typed) : typed;
    }
}
