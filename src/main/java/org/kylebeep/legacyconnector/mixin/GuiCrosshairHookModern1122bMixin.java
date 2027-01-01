package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.CameraType;
import net.minecraft.client.gui.Gui;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSitesModern1122b;
import org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesBodies1122;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Coremod hook site (generic, {@code CoremodSitesModern1122b.Client.CROSSHAIR}): 1.12.2 coremods answer the camera mode the crosshair is drawn in
 * ({@code GuiIngame.renderAttackIndicator}, 1.21's {@code Gui.renderCrosshair}, its first-person check). A no-op without such a hook.
 */
@CoremodHook
@Mixin(Gui.class)
public abstract class GuiCrosshairHookModern1122bMixin {
    @WrapOperation(method = "renderCrosshair", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/CameraType;isFirstPerson()Z"), require = 0)
    private boolean legacyconnector$coremodModernCrosshairMode(CameraType instance, Operation<Boolean> original) {
        boolean value = original.call(instance);
        return CoremodSitesModern1122b.Client.CROSSHAIR.listed() ? CoremodSitesModern1122b.Client.crosshairFirstPerson(value) : value;
    }

    @org.spongepowered.asm.mixin.injection.Inject(method = "renderCrosshair", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$coremodBodies1122Crosshair(net.minecraft.client.gui.GuiGraphics graphics, net.minecraft.client.DeltaTracker delta,
            org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        if (CoremodSitesBodies1122.CROSSHAIR_LEFT.listed() && CoremodSitesBodies1122.crosshairLeft(graphics, delta.getGameTimeDeltaPartialTick(true))) ci.cancel();
    }

    @org.spongepowered.asm.mixin.injection.Inject(method = "renderItemHotbar", at = @At("RETURN"), require = 0)
    private void legacyconnector$coremodBodies1122Hotbar(net.minecraft.client.gui.GuiGraphics graphics, net.minecraft.client.DeltaTracker delta,
            org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        if (CoremodSitesBodies1122.HOTBAR.listed()) CoremodSitesBodies1122.hotbar(graphics, delta.getGameTimeDeltaPartialTick(true));
    }
}
