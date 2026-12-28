package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.GameRenderer;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSitesModern1122;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Coremod hook sites (generic, {@code CoremodSitesModern1122.Client}): 1.12.2 coremods are told when the crosshair target was picked
 * ({@code EntityRenderer.getMouseOver}, 1.21's {@code pick}), and around the in-game GUI and after the world in {@code updateCameraAndRender}
 * (1.21's {@code render}). A no-op without such a hook.
 */
@CoremodHook
@Mixin(GameRenderer.class)
public abstract class GameRendererHookModern1122Mixin {
    @Inject(method = "pick", at = @At("RETURN"), require = 0)
    private void legacyconnector$coremodModernPicked(float partialTicks, CallbackInfo ci) {
        if (CoremodSitesModern1122.Client.MOUSE_OVER_DONE.listed()) CoremodSitesModern1122.Client.mouseOverDone(partialTicks);
    }

    @WrapOperation(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/Gui;render(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/DeltaTracker;)V"), require = 0)
    private void legacyconnector$coremodModernGuiPass(Gui gui, GuiGraphicsExtractor graphics, DeltaTracker deltaTracker, Operation<Void> original) {
        if (CoremodSitesModern1122.Client.OVERLAY_START.listed()) CoremodSitesModern1122.Client.overlay(CoremodSitesModern1122.Client.OVERLAY_START, graphics);
        original.call(gui, graphics, deltaTracker);
        if (CoremodSitesModern1122.Client.OVERLAY_END.listed()) CoremodSitesModern1122.Client.overlay(CoremodSitesModern1122.Client.OVERLAY_END, graphics);
    }

    @Inject(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/LevelRenderer;doEntityOutline()V"), require = 0)
    private void legacyconnector$coremodModernWorldDrawn(DeltaTracker deltaTracker, boolean renderLevel, CallbackInfo ci) {
        if (CoremodSitesModern1122.Client.WORLD_DRAWN.listed()) CoremodSitesModern1122.Client.worldDrawn(deltaTracker.getGameTimeDeltaPartialTick(false));
    }
}
