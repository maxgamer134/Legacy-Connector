package org.kylebeep.legacyconnector.v1_16_5.client;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.Event;

/**
 * Forge 36's {@code RenderTooltipEvent.Post} (and its {@code PostBackground}, {@code PostText}): posted on the game bus after a tooltip is drawn, so a mod
 * can draw over it (icons, bars). NeoForge has no post event; {@link Tooltips1165} posts these at the end of the tooltip's drawing. Forge 37 and later
 * names of the getters are here too, as the forge member tables may give either.
 */
/*
 * Forge 36's RenderTooltipEvent.Post (PostBackground, PostText) extended RenderTooltipEvent; a 1.16 jar's RenderTooltipEvent is NeoForge's, so
 * these extend it too: mod code that hands a post event to a method taking the base event verifies (it failed before). NeoForge's base is
 * abstract, which its bus does not let anyone listen to, so native listeners see nothing new.
 */
public abstract class TooltipPost1165 extends net.neoforged.neoforge.client.event.RenderTooltipEvent {
    private final ItemStack stack;
    private final List<? extends FormattedText> lines;
    private final PoseStack pose;
    private final int x;
    private final int y;
    private final Font font;
    private final int width;
    private final int height;

    static {
        Tooltips1165.activate();
    }

    protected TooltipPost1165(net.minecraft.client.gui.GuiGraphicsExtractor graphics, List<net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent> components,
            ItemStack stack, List<? extends FormattedText> lines, PoseStack pose, int x, int y, Font font, int width, int height) {
        super(stack, graphics, x, y, font, components);
        this.stack = stack;
        this.lines = lines;
        this.pose = pose;
        this.x = x;
        this.y = y;
        this.font = font;
        this.width = width;
        this.height = height;
    }

    public ItemStack getStack() {
        return stack;
    }

    public ItemStack getItemStack() {
        return stack;
    }

    public List<? extends FormattedText> getLines() {
        return lines;
    }

    public PoseStack getMatrixStack() {
        return pose;
    }

    public PoseStack getPoseStack() {
        return pose;
    }

    public int getX() {
        return x;
    }

    public int getY() {
        return y;
    }

    public Font getFontRenderer() {
        return font;
    }

    public Font getFont() {
        return font;
    }

    public int getWidth() {
        return width;
    }

    public int getHeight() {
        return height;
    }
}
