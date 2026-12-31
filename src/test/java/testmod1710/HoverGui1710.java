package testmod1710;

import legacyconnector.v1_7_10.net.minecraft.client.gui.inventory.GuiContainer;

/** A container screen whose slots do not answer to the mouse while a drawer covers its left half, and that stops the game. */
public class HoverGui1710 extends GuiContainer {
    public boolean drawer;
    public boolean pauses;

    public HoverGui1710() {
        super(null);
    }

    @Override
    public void drawGuiContainerBackgroundLayer(float partialTicks, int mouseX, int mouseY) {}

    @Override
    public boolean isPointInRegion(int x, int y, int w, int h, int mouseX, int mouseY) {
        return !(drawer && x < 80) && super.isPointInRegion(x, y, w, h, mouseX, mouseY);
    }

    @Override
    public boolean doesGuiPauseGame() {
        return pauses;
    }
}
