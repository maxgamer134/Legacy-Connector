package testmod1122;

import legacyconnector.v1_12_2.net.minecraft.client.gui.inventory.GuiContainer;

/** A container screen with a panel open over the rows from y 80 down: the slots below it are not under the pointer. */
public class OpenPanelGui extends GuiContainer {
    public OpenPanelGui() {
        super(null);
    }

    @Override
    public void drawGuiContainerBackgroundLayer(float partialTicks, int mouseX, int mouseY) {}

    @Override
    public boolean isPointInRegion(int x, int y, int w, int h, int pointX, int pointY) {
        return pointY < 130 && super.isPointInRegion(x, y, w, h, pointX, pointY);
    }
}
