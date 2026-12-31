package legacyconnector.v1_7_10.net.minecraft.client.gui;

import legacyconnector.v1_7_10.net.minecraft.client.network.NetHandlerPlayClient;

/**
 * 1.7.10's "Downloading terrain" screen. Displaying one opens the modern level-loading screen, which closes by itself once the chunk the player
 * stands in has been received (the legacy screen closed when the client had the terrain too).
 */
public class GuiDownloadTerrain extends GuiScreen {
    private final NetHandlerPlayClient netHandler;

    public GuiDownloadTerrain(NetHandlerPlayClient handler) {
        this.netHandler = handler;
    }

    @Override
    protected void keyTyped(char c, int keyCode) {
    }

    @Override
    public void initGui() {
        buttonList.clear();
    }

    /** For a mod's subclass. (1.7.10 kept the connection alive in updateScreen; the game's own does that by itself now.) */
    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawBackground(0);
        drawCenteredString(fontRendererObj, legacyconnector.v1_7_10.net.minecraft.client.resources.I18n.format("multiplayer.downloadingTerrain"), width / 2, height / 2 - 50, 16777215);
        super.drawScreen(mouseX, mouseY, partialTicks);
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }
}
