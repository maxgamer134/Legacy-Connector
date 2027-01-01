package org.kylebeep.legacyconnector.v1_16_5.client;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTextTooltip;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipPositioner;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.client.event.RenderTooltipEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Vector2ic;

/**
 * Posts Forge 36's tooltip post events where NeoForge has none, from {@code GuiGraphics.renderTooltipInternal} (mixin
 * {@code GuiGraphicsTooltipPost1165Mixin}): {@link TooltipPostBackground1165} right after the background is drawn and the pose moved to the tooltip's
 * depth, before the text (Forge 36's order), and {@link TooltipPostText1165} after the text and images. The box is measured as vanilla measured it, with
 * the position and font NeoForge's {@code RenderTooltipEvent.Pre} left (its last listener's answer). The lines are the tooltip's text lines as drawn
 * (wrapped), rebuilt as styled text from each text component; image components have no line. Inactive, one flag test per tooltip, until a mod loads
 * one of the event classes or the 1.20.1 client runtime starts ({@code Client1165.install}).
 */
public final class Tooltips1165 {
    private static volatile boolean active;
    private static RenderTooltipEvent.Pre lastPre;
    private static Box box;

    private record Box(ItemStack stack, List<FormattedText> lines, Font font, int x, int y, int width, int height, List<ClientTooltipComponent> components) {
    }

    private Tooltips1165() {
    }

    public static synchronized void activate() {
        if (active) return;
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, RenderTooltipEvent.Pre.class, e -> lastPre = e);
        active = true;
    }

    /** After the background, with the pose at the tooltip's depth: measures the box and posts {@code PostBackground}. */
    public static void afterBackground(GuiGraphics graphics, ItemStack stack, Font font, List<ClientTooltipComponent> components, int mouseX, int mouseY,
                                       ClientTooltipPositioner positioner) {
        box = null;
        if (!active || components.isEmpty()) return;
        RenderTooltipEvent.Pre pre = lastPre;
        lastPre = null;
        if (of(pre, components)) {
            font = pre.getFont();
            mouseX = pre.getX();
            mouseY = pre.getY();
        }
        int width = 0;
        int height = components.size() == 1 ? -2 : 0;
        for (ClientTooltipComponent c : components) {
            width = Math.max(width, c.getWidth(font));
            height += c.getHeight();
        }
        Vector2ic at = positioner.positionTooltip(graphics.guiWidth(), graphics.guiHeight(), mouseX, mouseY, width, height);
        Box b = new Box(stack == null ? ItemStack.EMPTY : stack, lines(components), font, at.x(), at.y(), width, height, components);
        box = b;
        graphics.flush();
        NeoForge.EVENT_BUS.post(new TooltipPostBackground1165(graphics, b.components, b.stack, b.lines, graphics.pose(), b.x, b.y, b.font, b.width, b.height));
    }

    /** After the text and images: posts {@code PostText} at the tooltip's depth. */
    public static void afterTooltip(GuiGraphics graphics) {
        Box b = box;
        box = null;
        if (b == null) return;
        graphics.flush();
        graphics.pose().pushPose();
        graphics.pose().translate(0.0F, 0.0F, 400.0F);
        try {
            NeoForge.EVENT_BUS.post(new TooltipPostText1165(graphics, b.components, b.stack, b.lines, graphics.pose(), b.x, b.y, b.font, b.width, b.height));
        } finally {
            graphics.pose().popPose();
        }
    }

    /** Whether the event was this tooltip's: NeoForge gives its listeners an unmodifiable view of the list, never the list. */
    static boolean of(RenderTooltipEvent.Pre pre, List<ClientTooltipComponent> components) {
        return pre != null && TooltipStyle1165.same(pre.getComponents(), components);
    }

    static List<FormattedText> lines(List<ClientTooltipComponent> components) {
        List<FormattedText> out = new ArrayList<>(components.size());
        for (ClientTooltipComponent c : components) {
            if (c instanceof ClientTextTooltip t) out.add(text(t.text));
        }
        return out;
    }

    /** A character sequence as styled text: one part per run of one style. */
    static Component text(FormattedCharSequence sequence) {
        MutableComponent out = Component.empty();
        StringBuilder run = new StringBuilder();
        Style[] style = {Style.EMPTY};
        sequence.accept((index, s, codePoint) -> {
            if (!s.equals(style[0]) && run.length() > 0) {
                out.append(Component.literal(run.toString()).withStyle(style[0]));
                run.setLength(0);
            }
            style[0] = s;
            run.appendCodePoint(codePoint);
            return true;
        });
        if (run.length() > 0) out.append(Component.literal(run.toString()).withStyle(style[0]));
        return out;
    }
}
