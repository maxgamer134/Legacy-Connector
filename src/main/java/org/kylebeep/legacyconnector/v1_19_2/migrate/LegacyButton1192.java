package org.kylebeep.legacyconnector.v1_19_2.migrate;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;

/**
 * What {@code new Button(x, y, width, height, message, onPress[, onTooltip])} of Minecraft 1.19.2 builds on the 1.21.1 host, whose {@code Button}
 * constructor is protected (the {@code mc-calls.tsv} constructor rows of stage 3 call {@link Gui1192Widgets#button}). The tooltip callback runs after the
 * button is drawn while it is hovered or focused, as 1.19.2's {@code Button.renderButton} did.
 */
public class LegacyButton1192 extends Button {
    private LegacyButtonOnTooltip onTooltip;

    public LegacyButton1192(int x, int y, int width, int height, Component message, OnPress onPress, LegacyButtonOnTooltip onTooltip) {
        super(x, y, width, height, message, onPress, DEFAULT_NARRATION);
        this.onTooltip = onTooltip == null ? LegacyButtonOnTooltip.NO_TOOLTIP : onTooltip;
    }

    /** The default narration of {@code Button}, protected there: for the {@code super(...)} rows of 1.19.2 Button subclasses. */
    static CreateNarration defaultNarration() {
        return DEFAULT_NARRATION;
    }

    public LegacyButtonOnTooltip legacyTooltip() {
        return onTooltip;
    }

    /** {@code button.onTooltip = callback} of a mod (Gui1192Widgets.setOnTooltip). */
    void setLegacyTooltip(LegacyButtonOnTooltip onTooltip) {
        this.onTooltip = onTooltip;
    }

    @Override
    protected void renderWidget(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.renderWidget(graphics, mouseX, mouseY, partialTick);
        if (onTooltip != LegacyButtonOnTooltip.NO_TOOLTIP && isHoveredOrFocused()) {
            onTooltip.onTooltip(this, Gui1192.pose(graphics), mouseX, mouseY);
        }
    }
}
