package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.item.ItemStack;
import org.kylebeep.legacyconnector.v1_16_5.migrate.ItemTooltip1165;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * The other places of the game that called {@code Screen.renderTooltip(pose, stack, x, y)} up to 1.19.4 (read in 1.16.5): the villagers' trades, the
 * stonecutter's recipes and an item hovered in the chat. {@link ScreenItemTooltipLegacy1165Mixin} has the slots.
 */
@Mixin(targets = {"net.minecraft.client.gui.screens.inventory.MerchantScreen$TradeOfferButton", "net.minecraft.client.gui.screens.inventory.StonecutterScreen",
        "net.minecraft.client.gui.GuiGraphicsExtractor"}, priority = 100)
public abstract class ItemTooltipCallersLegacy1165Mixin {
    @WrapOperation(method = {"renderToolTip", "renderTooltip(Lnet/minecraft/client/gui/GuiGraphicsExtractor;II)V", "renderComponentHoverEffect"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;renderTooltip(Lnet/minecraft/client/gui/Font;Lnet/minecraft/world/item/ItemStack;II)V"), require = 0)
    private void legacyconnector$itemTooltip1165(GuiGraphicsExtractor graphics, Font font, ItemStack stack, int x, int y, Operation<Void> original) {
        if (!ItemTooltip1165.draw(Minecraft.getInstance().screen, graphics.pose(), stack, x, y, (atX, atY) -> original.call(graphics, font, stack, atX, atY)))
            original.call(graphics, font, stack, x, y);
    }
}
