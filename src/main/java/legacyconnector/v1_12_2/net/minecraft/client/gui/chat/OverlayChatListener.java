package legacyconnector.v1_12_2.net.minecraft.client.gui.chat;

import legacyconnector.v1_12_2.net.minecraft.client.Minecraft;
import legacyconnector.v1_12_2.net.minecraft.util.text.ChatType;
import legacyconnector.v1_12_2.net.minecraft.util.text.ITextComponent;

/** Shows a message above the hotbar. The game's HUD does this itself; mods that build a HUD of their own list one. */
public class OverlayChatListener implements IChatListener {
    private final Minecraft mc;

    public OverlayChatListener(Minecraft mcIn) {
        this.mc = mcIn;
    }

    @Override
    public void say(ChatType chatTypeIn, ITextComponent message) {
        if (legacyconnector.v1_12_2.net.minecraft.client.gui.GuiIngame.mcc$hearing) return;
        mc.ingameGUI.setOverlayMessage(message, false);
    }
}
