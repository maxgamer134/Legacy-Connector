package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.gui.components.events.AbstractContainerEventHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;
import org.kylebeep.legacyconnector.v1_19_2.migrate.Focus1192;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** A mod text field with its own {@code setFocus} is not told it lost the focus when it is given it again ({@link Focus1192#keepsFocus}); a clicked button is not left highlighted
 * ({@link Focus1192#focusWithoutFlag}). */
@Mixin(AbstractContainerEventHandler.class)
public abstract class ContainerRefocusLegacy1192Mixin {
    @WrapOperation(method = "setFocused(Lnet/minecraft/client/gui/components/events/GuiEventListener;)V", require = 0, at = @At(value = "INVOKE", ordinal = 0,
            target = "Lnet/minecraft/client/gui/components/events/GuiEventListener;setFocused(Z)V"))
    private void legacyconnector$keepFocus(GuiEventListener before, boolean focused, Operation<Void> original, GuiEventListener next) {
        if (!Focus1192.keepsFocus(before, next)) original.call(before, focused);
    }

    @WrapOperation(method = "setFocused(Lnet/minecraft/client/gui/components/events/GuiEventListener;)V", require = 0, at = @At(value = "INVOKE", ordinal = 1,
            target = "Lnet/minecraft/client/gui/components/events/GuiEventListener;setFocused(Z)V"))
    private void legacyconnector$focusWithoutFlag(GuiEventListener next, boolean focused, Operation<Void> original) {
        if (!Focus1192.focusWithoutFlag((AbstractContainerEventHandler) (Object) this, next)) original.call(next, focused);
    }
}
