package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.kylebeep.legacyconnector.v1_19_2.client.WindowMatrix1192;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The labels of a 1.13.2 to 1.19.3 mod's window are drawn with the window's place in the game's own matrix, as then ({@link WindowMatrix1192}). */
@Mixin(AbstractContainerScreen.class)
public abstract class ContainerLabelsMatrixLegacy1192Mixin {
    @WrapOperation(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/screens/inventory/AbstractContainerScreen;renderLabels(Lnet/minecraft/client/gui/GuiGraphics;II)V"),
            require = 0)
    private void legacyconnector$labelsInGameMatrix(AbstractContainerScreen<?> screen, GuiGraphics graphics, int mouseX, int mouseY, Operation<Void> original) {
        if (WindowMatrix1192.old(screen.getClass())) WindowMatrix1192.inGameMatrix(graphics, () -> original.call(screen, graphics, mouseX, mouseY));
        else original.call(screen, graphics, mouseX, mouseY);
    }
}
