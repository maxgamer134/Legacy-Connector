package org.kylebeep.legacyconnector.v1_7_10.client;

import legacyconnector.v1_7_10.net.minecraft.network.NetworkManager;

/** The client's end of the connection to the server, as legacy code sees it (client only). */
public final class ClientNetwork1710 {
    private ClientNetwork1710() {}

    /** The legacy view of the client's connection, or null when not connected. */
    public static NetworkManager manager() {
        var listener = net.minecraft.client.Minecraft.getInstance().getConnection();
        return listener == null ? null : NetworkManager.mcc$of(listener.getConnection());
    }

    /** Sends a modern serverbound packet over the client's connection (dropped when not connected). */
    public static void send(net.minecraft.network.protocol.Packet<?> packet) {
        var listener = net.minecraft.client.Minecraft.getInstance().getConnection();
        if (listener != null) listener.send(packet);
    }

    private static boolean typed;

    /** Runs the sending of a line the player typed: its words are the game's, a mod's own are of its version. */
    public static void typed(Runnable send) {
        typed = true;
        try {
            send.run();
        } finally {
            typed = false;
        }
    }

    private static String command(net.minecraft.client.multiplayer.ClientPacketListener connection, String message) {
        return typed ? message.substring(1) : org.kylebeep.legacyconnector.core.commands.OldCommandLine.sent(message,
                command -> org.kylebeep.legacyconnector.core.commands.NativeCommands.understands(connection.getCommands(), connection.getSuggestionsProvider(), command),
                org.kylebeep.legacyconnector.v1_7_10.bridge.OldCommands1710::translate);
    }

    /** A line of a mod: a command or a (signed) chat line. */
    public static void chat(String message) {
        var connection = net.minecraft.client.Minecraft.getInstance().getConnection();
        if (connection == null || message == null) return;
        if (message.startsWith("/")) connection.sendCommand(command(connection, message));
        else connection.sendChat(message);
    }

    /** The player's settings with the given ones in their place. */
    public static void settings(String language, int view, int chat, boolean colours) {
        var now = net.minecraft.client.Minecraft.getInstance().options.buildPlayerInformation();
        send(new net.minecraft.network.protocol.common.ServerboundClientInformationPacket(new net.minecraft.server.level.ClientInformation(language, view,
                net.minecraft.world.entity.player.ChatVisiblity.byId(chat), colours, now.modelCustomisation(), now.mainHand(), now.textFilteringEnabled(),
                now.allowsListing())));
    }
}
