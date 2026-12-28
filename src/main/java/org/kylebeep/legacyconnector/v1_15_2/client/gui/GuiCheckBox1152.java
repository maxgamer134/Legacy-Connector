package org.kylebeep.legacyconnector.v1_15_2.client.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;

/** Forge 28's and 31's {@code GuiCheckBox}: a small button that shows an x while it is checked. */
public class GuiCheckBox1152 extends Button {
    private boolean isChecked;

    public GuiCheckBox1152(int x, int y, String text, boolean checked) {
        super(x, y, Minecraft.getInstance().font.width(text) + 13, 11, Component.literal(text), button -> {}, DEFAULT_NARRATION);
        this.isChecked = checked;
    }

    @Override
    protected void renderWidget(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.renderWidget(graphics, mouseX, mouseY, partialTick);
        if (isChecked) graphics.drawCenteredString(Minecraft.getInstance().font, "x", getX() + 1, getY() + 1, 0xE0E0E0);
    }

    @Override
    public void onPress() {
        this.isChecked = !this.isChecked;
    }

    public boolean isChecked() {
        return isChecked;
    }

    public void setIsChecked(boolean checked) {
        this.isChecked = checked;
    }
}
