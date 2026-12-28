package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.List;
import java.util.Optional;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.ItemStack;
import org.kylebeep.legacyconnector.v1_16_5.migrate.ItemTooltip1165;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Up to 1.19.4 a container screen drew the hovered item's tooltip with its own {@code Screen.renderTooltip(pose, stack, x, y)}, which tooltip mods hook
 * (put back by {@link ScreenItemTooltipPutBackLegacy1165Mixin}); since 1.20 it asks the graphics object. When such a hook exists, or the screen has a method of its own, the drawing goes
 * through the old method, else nothing changes. The wrapped call stays the game's, so other mods' hooks on it run as before.
 */
@Mixin(value = AbstractContainerScreen.class, priority = 100)
public abstract class ScreenItemTooltipLegacy1165Mixin {
    @WrapOperation(method = "renderTooltip(Lnet/minecraft/client/gui/GuiGraphicsExtractor;II)V", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;renderTooltip(Lnet/minecraft/client/gui/Font;Ljava/util/List;Ljava/util/Optional;Lnet/minecraft/world/item/ItemStack;II)V"))
    private void legacyconnector$itemTooltip1165(GuiGraphicsExtractor graphics, Font font, List<Component> lines, Optional<TooltipComponent> image, ItemStack stack,
            int x, int y, Operation<Void> original) {
        if (!ItemTooltip1165.asked(this)) {
            original.call(graphics, font, lines, image, stack, x, y);
            return;
        }
        PoseStack pose = graphics.pose();
        ItemTooltip1165.draw((ItemTooltip1165.Drawn) this, pose, stack, x, y, (atX, atY) -> original.call(graphics, font, lines, image, stack, atX, atY));
    }
}
