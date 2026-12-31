package testmod1122;

import legacyconnector.v1_12_2.net.minecraft.client.gui.inventory.GuiContainer;

/** A container screen whose slots do not answer to the mouse while a drawer covers its left half, and that stops the game. */
public class HoverGui1122 extends GuiContainer {
    public boolean drawer;
    public boolean pauses;

    public HoverGui1122() {
        super(null);
    }

    @Override
    public void drawGuiContainerBackgroundLayer(float partialTicks, int mouseX, int mouseY) {}

    @Override
    public boolean isPointInRegion(int rectX, int rectY, int rectWidth, int rectHeight, int pointX, int pointY) {
        return !(drawer && rectX < 80) && super.isPointInRegion(rectX, rectY, rectWidth, rectHeight, pointX, pointY);
    }

    @Override
    public boolean doesGuiPauseGame() {
        return pauses;
    }
}
