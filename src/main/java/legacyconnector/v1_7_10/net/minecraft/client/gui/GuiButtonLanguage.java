package legacyconnector.v1_7_10.net.minecraft.client.gui;

/** 1.7.10's small square "language" button of the main menu and the options screen: the globe of the widgets sheet. */
public class GuiButtonLanguage extends GuiButton {
    public GuiButtonLanguage(int id, int x, int y) {
        super(id, x, y, 20, 20, "");
    }

    @Override
    public void drawButton(legacyconnector.v1_7_10.net.minecraft.client.Minecraft mc, int mouseX, int mouseY) {
        if (!visible) return;
        mc.getTextureManager().bindTexture(buttonTextures);
        legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        boolean over = mouseX >= xPosition && mouseY >= yPosition && mouseX < xPosition + width && mouseY < yPosition + height;
        drawTexturedModalRect(xPosition, yPosition, 0, over ? 106 + height : 106, width, height);
    }
}
