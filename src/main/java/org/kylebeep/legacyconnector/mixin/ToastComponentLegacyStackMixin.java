package org.kylebeep.legacyconnector.mixin;

import legacyconnector.v1_12_2.net.minecraft.client.gui.toasts.GuiToast;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.toasts.Toast;
import net.minecraft.client.gui.components.toasts.ToastComponent;
import org.kylebeep.legacyconnector.v1_12_2.client.LegacyToasts1122;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * A 1.12.2 mod's own toast stack ({@code mc.toastGui = new MyGuiToast()}, {@link GuiToast#mcc$install}) replaces the modern one, as it
 * replaced the game's in 1.12.2: toasts the game adds enter that stack, lookups search it, and it is drawn in place of the modern stack.
 * No-ops while no such stack is installed. The same place draws 1.8.9's achievement window while a mod shows one.
 */
@Mixin(ToastComponent.class)
public abstract class ToastComponentLegacyStackMixin {
    @Inject(method = "addToast", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$toLegacyStack(Toast toast, CallbackInfo ci) {
        if (GuiToast.mcc$installed() != null && LegacyToasts1122.addToInstalled(toast)) ci.cancel();
    }

    @Inject(method = "getToast", at = @At("HEAD"), cancellable = true, require = 0)
    private <T extends Toast> void legacyconnector$findInLegacyStack(Class<? extends T> cls, Object token, CallbackInfoReturnable<T> cir) {
        GuiToast stack = GuiToast.mcc$installed();
        if (stack != null) cir.setReturnValue(LegacyToasts1122.findInInstalled(stack, cls, token));
    }

    @Inject(method = "clear", at = @At("HEAD"), require = 0)
    private void legacyconnector$clearLegacyStack(CallbackInfo ci) {
        GuiToast stack = GuiToast.mcc$installed();
        if (stack != null) stack.clear();
    }

    @Inject(method = "render", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$drawLegacyStack(GuiGraphicsExtractor graphics, CallbackInfo ci) {
        LegacyToasts1122.renderAchievementWindow(graphics); // 1.8.9 drew it with the HUD hidden too, so before the game asks for that
        GuiToast stack = GuiToast.mcc$installed();
        if (stack == null) return;
        LegacyToasts1122.renderInstalled(stack, graphics);
        ci.cancel();
    }
}
