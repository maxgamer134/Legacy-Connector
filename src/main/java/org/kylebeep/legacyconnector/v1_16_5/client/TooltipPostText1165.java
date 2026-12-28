package org.kylebeep.legacyconnector.v1_16_5.client;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.world.item.ItemStack;

/** Forge 36's {@code RenderTooltipEvent.PostText}: after the tooltip's text. */
public class TooltipPostText1165 extends TooltipPost1165 {
    public TooltipPostText1165(net.minecraft.client.gui.GuiGraphicsExtractor graphics, List<net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent> components,
            ItemStack stack, List<? extends FormattedText> lines, PoseStack pose, int x, int y, Font font, int width, int height) {
        super(graphics, components, stack, lines, pose, x, y, font, width, height);
    }

    /**
     * Forge 36's constructor {@code (stack, lines, matrixStack, x, y, font, width, height)}: a mod that draws a tooltip itself posts the event after its
     * own background or text. No 1.21.1 graphics or tooltip components belong to that drawing (the mod drew with its pose stack): none are given.
     */
    public TooltipPostText1165(ItemStack stack, List<? extends FormattedText> lines, PoseStack pose, int x, int y, Font font, int width, int height) {
        super(null, List.of(), stack, lines, pose, x, y, font, width, height);
    }
}
