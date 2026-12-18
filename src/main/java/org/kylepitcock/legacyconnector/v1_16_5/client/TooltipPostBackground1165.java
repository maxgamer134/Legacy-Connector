package org.kylepitcock.legacyconnector.v1_16_5.client;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.world.item.ItemStack;

/** Forge 36's {@code RenderTooltipEvent.PostBackground}: Forge posted it between the background and the text; here it comes after both. */
public class TooltipPostBackground1165 extends TooltipPost1165 {
    public TooltipPostBackground1165(ItemStack stack, List<? extends FormattedText> lines, PoseStack pose, int x, int y, Font font, int width, int height) {
        super(stack, lines, pose, x, y, font, width, height);
    }
}
