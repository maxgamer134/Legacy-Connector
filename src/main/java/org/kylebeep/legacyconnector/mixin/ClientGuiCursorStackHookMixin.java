package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.item.ItemStack;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesClientGui;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Coremod hook site of 1.7.10's {@code GuiContainer.drawScreen} stack at the pointer (generic, {@link CoremodSitesClientGui#CURSOR_STACK}): the first
 * {@code renderFloatingItem} of {@code render} (the carried stack; the second is the snap-back animation, which 1.7.10's hook left alone); a hook
 * that ran stands in for the draw. No-op without such hooks.
 */
@CoremodHook
@Mixin(AbstractContainerScreen.class)
public abstract class ClientGuiCursorStackHookMixin {
    @Shadow
    private ItemStack draggingItem;

    @WrapOperation(method = "render(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IIF)V",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/screens/inventory/AbstractContainerScreen;renderFloatingItem(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/world/item/ItemStack;IILjava/lang/String;)V",
                    ordinal = 0), require = 0)
    private void legacyconnector$coremodCursorStack(AbstractContainerScreen<?> screen, GuiGraphicsExtractor graphics, ItemStack stack, int x, int y, String text,
            Operation<Void> original) {
        if (CoremodSitesClientGui.CURSOR_STACK.listed() && CoremodSitesClientGui.cursorStack(screen, graphics, stack, x, y, text, draggingItem)) return;
        original.call(screen, graphics, stack, x, y, text);
    }
}
