package org.kylepitcock.legacyconnector.v1_16_5.client;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.world.item.ItemStack;

/** Forge 36's {@code RenderTooltipEvent.PostText}: after the tooltip's text. */
public class TooltipPostText1165 extends TooltipPost1165 {
    public TooltipPostText1165(ItemStack stack, List<? extends FormattedText> lines, PoseStack pose, int x, int y, Font font, int width, int height) {
        super(stack, lines, pose, x, y, font, width, height);
    }
}
