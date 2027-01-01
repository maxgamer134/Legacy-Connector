package legacyconnector.v1_7_10.cpw.mods.fml.client;

import legacyconnector.v1_7_10.net.minecraft.client.gui.GuiErrorScreen;

/** The screen a mod draws itself about what stopped the game from loading ({@code CustomModLoadingErrorDisplayException}). */
public class GuiCustomModLoadingErrorScreen extends GuiErrorScreen {
    private CustomModLoadingErrorDisplayException customException;

    public GuiCustomModLoadingErrorScreen(CustomModLoadingErrorDisplayException customException) {
        super(null, null);
        this.customException = customException;
    }

    @Override
    public void initGui() {
        super.initGui();
        this.buttonList.clear();
        this.customException.initGui(this, this.fontRendererObj);
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        this.drawDefaultBackground();
        this.customException.drawScreen(this, this.fontRendererObj, mouseX, mouseY, partialTicks);
    }
}
