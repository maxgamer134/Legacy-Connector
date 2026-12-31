package org.kylebeep.legacyconnector.mixin;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import org.kylebeep.legacyconnector.v1_12_2.client.LegacyContainerScreen1122;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 1.12 container screens decide which slot is under the mouse ({@code isMouseOverSlot}); the modern test is private and always 16x16. */
@Mixin(AbstractContainerScreen.class)
public abstract class LegacySlotHover1122Mixin {
    @Inject(method = "isHovering(Lnet/minecraft/world/inventory/Slot;DD)Z", at = @At("HEAD"), cancellable = true)
    private void legacyconnector$legacySlotHover(Slot slot, double mouseX, double mouseY, CallbackInfoReturnable<Boolean> cir) {
        if ((Object) this instanceof LegacyContainerScreen1122 screen) {
            Boolean over = screen.mcc$overSlot(slot, mouseX, mouseY);
            if (over != null) cir.setReturnValue(over);
        }
    }
}
