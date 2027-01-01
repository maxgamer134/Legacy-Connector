package org.kylebeep.legacyconnector.v1_16_5.migrate;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.player.LocalPlayer;

/**
 * Up to 1.18.2 everything the player sent, chat and commands alike, went through {@code LocalPlayer.chat(message)}, a command with its slash; 1.19 split it
 * into {@code ClientPacketListener.sendChat} and {@code sendCommand}. The layer's mixins put the old method back on {@code LocalPlayer} ({@code E} row of
 * {@code mixin-targets.tsv}), so that a mod's injections into it have a target, and route the 1.21.1 methods through it: a mod that cancels at its head
 * (its own client command) keeps the line from being sent, as before. Render thread.
 */
public final class ChatLine1165 {
    private ChatLine1165() {}

    /** The old method as the layer's {@code LocalPlayer} mixin adds it. */
    public interface Player {
        void chat(String message);
    }

    /** Set while the put-back method sends: the connection's own methods then run as they are. */
    private static boolean sending;
    /** The routed line is a command that only goes out when it needs no signature (a clicked one), and whether it did. */
    private static boolean unsigned;
    private static boolean sent;

    /** Head of {@code sendChat} and {@code sendCommand}: true when the line went through the player's {@code chat} instead, false to send it as is. */
    public static boolean route(ClientPacketListener connection, String line) {
        Player player = player(connection);
        if (player == null) return false;
        unsigned = false;
        player.chat(line);
        return true;
    }

    /** Head of {@code sendUnsignedCommand}: its answer after the line went through {@code chat} (a cancelled line counts as sent), or null to run it as is. */
    public static Boolean routeUnsigned(ClientPacketListener connection, String line) {
        Player player = player(connection);
        if (player == null) return null;
        unsigned = true;
        sent = true;
        try {
            player.chat(line);
            return sent;
        } finally {
            unsigned = false;
        }
    }

    /** Sends without the player's {@code chat}: a packet a mod built itself never passed it. */
    public static void asItIs(Runnable send) {
        boolean before = sending;
        sending = true;
        try {
            send.run();
        } finally {
            sending = before;
        }
    }

    private static Player player(ClientPacketListener connection) {
        if (sending) return null;
        LocalPlayer player = Minecraft.getInstance().player;
        return player instanceof Player legacy && player.connection == connection ? legacy : null;
    }

    /** Body of the put-back {@code chat}: the 1.21.1 send. */
    public static void send(LocalPlayer player, String message) {
        boolean clicked = unsigned;
        unsigned = false;
        sending = true;
        try {
            if (!message.startsWith("/")) player.connection.sendChat(message);
            else if (clicked) sent = player.connection.sendUnsignedCommand(org.kylebeep.legacyconnector.v1_20_1.migrate.GiveLines1201.now(message.substring(1)));
            else player.connection.sendCommand(org.kylebeep.legacyconnector.v1_20_1.migrate.GiveLines1201.now(message.substring(1)));
        } finally {
            sending = false;
        }
    }
}
