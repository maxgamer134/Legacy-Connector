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
import net.minecraft.client.gui.Gui;

/**
 * Coremod hook site of 1.7.10's {@code Profiler.startSection} (generic, {@link CoremodSitesClientGui#PROFILE}): a profiler section the game opens
 * while it draws the GUI runs its hooks in that GUI draw (1.7.10's watchers of such sections draw on the HUD). No-op without such hooks.
 * Here: the HUD parts of {@code Gui} (sleep, action bar, title, jump bar, experience, item name, demo, health, armour, food, air, mount health).
 */
@CoremodHook
@Mixin(Gui.class)
public abstract class ClientGuiSectionHudHookMixin {
    @WrapOperation(method = {"renderSleepOverlay(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/DeltaTracker;)V",
            "renderOverlayMessage(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/DeltaTracker;)V",
            "renderTitle(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/DeltaTracker;)V",
            "renderJumpMeter(Lnet/minecraft/world/entity/PlayerRideableJumping;Lnet/minecraft/client/gui/GuiGraphicsExtractor;I)V",
            "renderExperienceBar(Lnet/minecraft/client/gui/GuiGraphicsExtractor;I)V",
            "renderExperienceLevel(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/DeltaTracker;)V",
            "renderSelectedItemName(Lnet/minecraft/client/gui/GuiGraphicsExtractor;I)V",
            "renderDemoOverlay(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/DeltaTracker;)V",
            "renderHealthLevel(Lnet/minecraft/client/gui/GuiGraphicsExtractor;)V",
            "renderArmorLevel(Lnet/minecraft/client/gui/GuiGraphicsExtractor;)V",
            "renderFoodLevel(Lnet/minecraft/client/gui/GuiGraphicsExtractor;)V",
            "renderAirLevel(Lnet/minecraft/client/gui/GuiGraphicsExtractor;)V"}, at = @At(value = "INVOKE", target = "Lnet/minecraft/util/profiling/ProfilerFiller;push(Ljava/lang/String;)V"), require = 0)
    private void legacyconnector$coremodHudSection(ProfilerFiller profiler, String name, Operation<Void> original, @Local(argsOnly = true) GuiGraphicsExtractor graphics) {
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

    @WrapOperation(method = "renderVehicleHealth(Lnet/minecraft/client/gui/GuiGraphicsExtractor;)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/util/profiling/ProfilerFiller;popPush(Ljava/lang/String;)V"), require = 0)
    private void legacyconnector$coremodHudSectionSwap(ProfilerFiller profiler, String name, Operation<Void> original, @Local(argsOnly = true) GuiGraphicsExtractor graphics) {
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
