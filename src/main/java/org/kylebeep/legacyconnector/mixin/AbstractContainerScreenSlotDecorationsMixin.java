package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.item.ItemStack;
import org.kylebeep.legacyconnector.v1_19_2.migrate.Render1192;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Up to 1.19 a container screen drew a slot's count and bars with its own {@code itemRenderer}, and mods set an item renderer of their own on the
 * screen for some slots (bigger stack counts, scaled text). 1.20 draws them through the graphics, so the slot's decorations go to that renderer's
 * 1.19.2 {@code renderGuiItemDecorations} while the screen has one ({@link Render1192#slotDecorations}); otherwise the game draws them.
 */
@Mixin(AbstractContainerScreen.class)
public abstract class AbstractContainerScreenSlotDecorationsMixin {
    @WrapOperation(method = "renderSlotContents", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;renderItemDecorations(Lnet/minecraft/client/gui/Font;Lnet/minecraft/world/item/ItemStack;IILjava/lang/String;)V"),
            require = 0)
    private void legacyconnector$screenItemRenderer(GuiGraphicsExtractor graphics, Font font, ItemStack stack, int x, int y, String text, Operation<Void> original) {
        if (!Render1192.slotDecorations(this, graphics, font, stack, x, y, text)) original.call(graphics, font, stack, x, y, text);
    }
}
