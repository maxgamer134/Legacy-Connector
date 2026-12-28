package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.util.profiling.ProfilerFiller;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesClientGui;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import net.minecraft.client.renderer.GameRenderer;

/**
 * Coremod hook site of 1.7.10's {@code Profiler.startSection} (generic, {@link CoremodSitesClientGui#PROFILE}): a profiler section the game opens
 * while it draws the GUI runs its hooks in that GUI draw (1.7.10's watchers of such sections draw on the HUD). No-op without such hooks.
 * Here: the "gui" section of {@code GameRenderer.render} (1.7.10's {@code EntityRenderer.updateCameraAndRender}), right before the HUD and its
 * {@code hideGui} check.
 */
@CoremodHook
@Mixin(GameRenderer.class)
public abstract class ClientGuiSectionGameRendererHookMixin {
    @WrapOperation(method = "render(Lnet/minecraft/client/DeltaTracker;Z)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/util/profiling/ProfilerFiller;popPush(Ljava/lang/String;)V"), require = 0)
    private void legacyconnector$coremodGuiSection(ProfilerFiller profiler, String name, Operation<Void> original, @Local GuiGraphicsExtractor graphics) {
        if (!CoremodSitesClientGui.PROFILE.listed()) {
            original.call(profiler, name);
            return;
        }
        GuiGraphicsExtractor previous = CoremodSitesClientGui.guiSection(graphics);
        try {
            original.call(profiler, name);
        } finally {
            CoremodSitesClientGui.guiSection(previous);
        }
    }
}
