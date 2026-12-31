package legacyconnector.v1_12_2.net.minecraft.client.gui.chat;

import legacyconnector.v1_12_2.net.minecraft.client.Minecraft;
import legacyconnector.v1_12_2.net.minecraft.util.text.ChatType;
import legacyconnector.v1_12_2.net.minecraft.util.text.ITextComponent;

/** Shows a message in the chat window. The game's HUD does this itself; mods that build a HUD of their own list one. */
public class NormalChatListener implements IChatListener {
    private final Minecraft mc;

    public NormalChatListener(Minecraft mcIn) {
        this.mc = mcIn;
    }

    @Override
    public void say(ChatType chatTypeIn, ITextComponent message) {
        if (legacyconnector.v1_12_2.net.minecraft.client.gui.GuiIngame.mcc$hearing) return;
        mc.ingameGUI.getChatGUI().printChatMessage(message);
    }
}
