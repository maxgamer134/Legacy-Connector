package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.toasts.Toast;
import net.minecraft.client.gui.components.toasts.ToastComponent;
import org.kylebeep.legacyconnector.core.client.TranslatedRenderGuard;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** A toast of a translated mod that throws while drawing is hidden (logged once per toast class) instead of crashing the client. */
@Mixin(targets = "net.minecraft.client.gui.components.toasts.ToastComponent$ToastInstance")
public abstract class ToastGuardMixin {
    @WrapOperation(method = "render",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/toasts/Toast;render(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/gui/components/toasts/ToastComponent;J)Lnet/minecraft/client/gui/components/toasts/Toast$Visibility;"),
            require = 0)
    private Toast.Visibility legacyconnector$guardTranslatedToast(Toast toast, GuiGraphicsExtractor graphics, ToastComponent toasts, long time,
            Operation<Toast.Visibility> original) {
        Toast.Visibility[] result = {Toast.Visibility.HIDE};
        TranslatedRenderGuard.render(toast, graphics.pose(), () -> result[0] = original.call(toast, graphics, toasts, time));
        return result[0];
    }
}
