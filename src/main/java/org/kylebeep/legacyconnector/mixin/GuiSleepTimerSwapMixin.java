package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import org.kylebeep.legacyconnector.core.swap.ClassSwaps;
import org.kylebeep.legacyconnector.core.swap.HudAsks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The HUD's question for the sleep timer, in which a legacy override draws ({@code SwapSlot.SLEEP_TIMER}). The first of the two reads: the second is a sleeper's. */
@Mixin(Gui.class)
public abstract class GuiSleepTimerSwapMixin {
    @WrapOperation(method = "renderSleepOverlay", require = 0, at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;getSleepTimer()I", ordinal = 0))
    private int legacyconnector$askInTheHud(LocalPlayer player, Operation<Integer> original, @Local(argsOnly = true) GuiGraphics graphics) {
        return ClassSwaps.ACTIVE ? HudAsks.with(graphics, () -> original.call(player)) : original.call(player);
    }
}
