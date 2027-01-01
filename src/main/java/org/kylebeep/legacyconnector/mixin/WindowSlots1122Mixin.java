package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import org.kylebeep.legacyconnector.v1_12_2.client.WindowSlots1122;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The slots of the game's own windows are drawn through 1.12's {@code GuiContainer.drawSlot} where a mod has a mixin in it. */
@Mixin(AbstractContainerScreen.class)
public abstract class WindowSlots1122Mixin {
    @WrapOperation(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/screens/inventory/AbstractContainerScreen;renderSlot(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/world/inventory/Slot;)V"),
            require = 0)
    private void legacyconnector$throughTheOldWindow(AbstractContainerScreen<?> screen, GuiGraphics graphics, Slot slot, Operation<Void> original) {
        WindowSlots1122.draw(screen, graphics, slot, () -> original.call(screen, graphics, slot));
    }
}
