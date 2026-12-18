package org.kylepitcock.legacyconnector.mixin;

import net.minecraft.server.ServerFunctionLibrary;
import net.minecraft.server.ServerFunctionManager;
import org.kylepitcock.legacyconnector.mixinplugin.CoremodHook;
import org.kylepitcock.legacyconnector.v1_12_2.bridge.CoremodSitesGame1122b;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Coremod hook site (generic, {@code CoremodSitesGame1122b.FUNCTIONS_RELOADED}): 1.12.2's FunctionManager.loadFunctions end is 1.21's replaceLibrary end. */
@CoremodHook
@Mixin(ServerFunctionManager.class)
public abstract class FunctionReloadHook1122Mixin {
    @Inject(method = "replaceLibrary", at = @At("TAIL"), require = 0)
    private void legacyconnector$coremodFunctionsReloaded(ServerFunctionLibrary library, CallbackInfo ci) {
        if (CoremodSitesGame1122b.FUNCTIONS_RELOADED.listed()) CoremodSitesGame1122b.functionsReloaded();
    }
}
