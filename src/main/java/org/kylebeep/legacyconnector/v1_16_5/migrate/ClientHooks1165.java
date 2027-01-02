package org.kylebeep.legacyconnector.v1_16_5.migrate;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.multiplayer.ServerData;

/**
 * Forge 36's {@code net.minecraftforge.fml.client.ClientHooks}, as far as a mod's own copy of the server list calls it. {@code drawForgePingInfo} drew the
 * icon that compared the server's mod list with the client's. The answer it read was Forge's ping data, which no server of this game sends; nothing is drawn.
 */
public final class ClientHooks1165 {
    private ClientHooks1165() {}

    public static void drawForgePingInfo(JoinMultiplayerScreen screen, ServerData server, PoseStack pose, int x, int y, int width, int mouseX, int mouseY) {}
}
