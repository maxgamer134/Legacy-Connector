package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * 1.12 and older drew a creative tab's icon item without its decorations; 1.21 also draws the count and the durability bar. A legacy electric
 * item as a tab icon (a mining laser) showed an empty charge meter over the tab icon. The icon is drawn bare again. Client only.
 */
@Mixin(CreativeModeInventoryScreen.class)
public abstract class CreativeTabIconNoBarMixin {
    @WrapWithCondition(method = "renderTabButton", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;renderItemDecorations(Lnet/minecraft/client/gui/Font;Lnet/minecraft/world/item/ItemStack;II)V"), require = 0)
    private boolean legacyconnector$bareTabIcon(GuiGraphicsExtractor graphics, Font font, ItemStack stack, int x, int y) {
        return false;
    }
}
