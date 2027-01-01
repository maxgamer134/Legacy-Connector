package org.kylebeep.legacyconnector.mixin;

import net.minecraft.client.Minecraft;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_12_2.client.CoremodClientTicks1122;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Coremod hook sites (generic, {@code CoremodClientTicks1122}): both ends of the client's tick and the pick block key, for 1.7.10 and 1.12.2. A no-op without such hooks. */
@CoremodHook
@Mixin(Minecraft.class)
public abstract class ClientMinecraftTickHookMixin {
    @Inject(method = "tick()V", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$coremodTickStart(CallbackInfo ci) {
        if ((CoremodClientTicks1122.START.listed() || CoremodClientTicks1122.STARTED.listed()) && CoremodClientTicks1122.starts()) ci.cancel();
    }

    @Inject(method = "pickBlock", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$coremodPickStart(CallbackInfo ci) {
        if (CoremodClientTicks1122.PICK.listed() && CoremodClientTicks1122.picks()) ci.cancel();
    }

    @Inject(method = "tick()V", at = @At("TAIL"), require = 0)
    private void legacyconnector$coremodTickEnd(CallbackInfo ci) {
        if (CoremodClientTicks1122.END.listed()) CoremodClientTicks1122.ends();
    }
}
