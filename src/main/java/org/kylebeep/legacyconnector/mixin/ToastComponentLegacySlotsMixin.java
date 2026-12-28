package org.kylebeep.legacyconnector.mixin;

import net.minecraft.client.gui.components.toasts.Toast;
import net.minecraft.client.gui.components.toasts.ToastManager;
import org.kylebeep.legacyconnector.v1_19_2.migrate.Toasts1192;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * {@code getToast} also finds a toast shown in the 1.18.2-1.19.2 slot array of a legacy mod's toast component ({@link Toasts1192}): the old method
 * searched that array, so a recipe or system toast already on screen is updated instead of shown a second time.
 */
@Mixin(ToastManager.class)
public abstract class ToastComponentLegacySlotsMixin {
    @Inject(method = "getToast", at = @At("HEAD"), cancellable = true)
    private <T extends Toast> void legacyconnector$legacySlots(Class<? extends T> type, Object token, CallbackInfoReturnable<T> cir) {
        T found = Toasts1192.find((ToastManager) (Object) this, type, token);
        if (found != null) cir.setReturnValue(found);
    }
}
