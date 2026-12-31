package org.kylebeep.legacyconnector.mixin;

import net.minecraft.server.ServerFunctionManager;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodEnds1122;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Coremod hook sites (generic, {@code CoremodEnds1122.FUNCTIONS}): the start and the end of the functions' tick. Applied only when a coremod hooks that method. */
@CoremodHook
@Mixin(ServerFunctionManager.class)
public abstract class FunctionManagerTickHook1122Mixin {
    @Inject(method = "tick", at = @At("HEAD"), require = 0)
    private void legacyconnector$coremodTickStart(CallbackInfo ci) {
        CoremodEnds1122.functionsTick(true);
    }

    @Inject(method = "tick", at = @At("RETURN"), require = 0)
    private void legacyconnector$coremodTickEnd(CallbackInfo ci) {
        CoremodEnds1122.functionsTick(false);
    }
}
