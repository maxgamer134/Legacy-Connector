package org.kylepitcock.legacyconnector.v1_19_2.migrate;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;

/**
 * 1.19.2 sent the player's commands through {@code LocalPlayer.commandSigned(command, preview)} and {@code commandUnsigned(command)}; 1.19.3 moved them to
 * {@code ClientPacketListener.sendCommand} / {@code sendUnsignedCommand}. The layer's mixins put the two 1.19.2 methods back on {@code LocalPlayer}
 * ({@code E} rows of {@code mixin-targets.tsv}) so that a 1.19.2 mod's injections into them have a target, and route the 1.21.1 methods through them: a
 * mod that cancels at their head stops the command as in 1.19.2. Render thread.
 */
public final class ChatCommands1192 {
    private ChatCommands1192() {}

    /** The 1.19.2 methods as the layer's {@code LocalPlayer} mixin adds them. */
    public interface Player {
        void commandSigned(String command, Component preview);

        boolean commandUnsigned(String command);
    }

    /** Set while a put-back method sends: the connection's own method then runs as is. */
    private static boolean sending;

    /**
     * Head of {@code ClientPacketListener.sendCommand}: true when the command went through the player's 1.19.2 {@code commandSigned} instead (the caller
     * returns), false to send it as is (already inside it, or no player of this connection).
     */
    public static boolean routeSigned(ClientPacketListener connection, String command) {
        if (sending) return false;
        LocalPlayer player = Minecraft.getInstance().player;
        if (!(player instanceof Player legacy) || player.connection != connection) return false;
        legacy.commandSigned(command, null);
        return true;
    }

    /** Head of {@code ClientPacketListener.sendUnsignedCommand}: the 1.19.2 {@code commandUnsigned} result, or null to run the method as is. */
    public static Boolean routeUnsigned(ClientPacketListener connection, String command) {
        if (sending) return null;
        LocalPlayer player = Minecraft.getInstance().player;
        if (!(player instanceof Player legacy) || player.connection != connection) return null;
        return legacy.commandUnsigned(command);
    }

    /** Body of the put-back {@code commandSigned}: the 1.21.1 send (signed by the connection as needed; the preview is gone since 1.19.3). */
    public static void sendSigned(LocalPlayer player, String command) {
        sending = true;
        try {
            player.connection.sendCommand(command);
        } finally {
            sending = false;
        }
    }

    /** Body of the put-back {@code commandUnsigned}: sent if it needs no signature; whether it was. */
    public static boolean sendUnsigned(LocalPlayer player, String command) {
        sending = true;
        try {
            return player.connection.sendUnsignedCommand(command);
        } finally {
            sending = false;
        }
    }
}
