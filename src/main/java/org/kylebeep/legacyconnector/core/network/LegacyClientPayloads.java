package org.kylebeep.legacyconnector.core.network;

import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.fml.loading.FMLEnvironment;

/**
 * Serverbound legacy packets use the current client connection, if there is one. A dedicated server has none, so the packet is dropped as on a
 * client that is not connected: mods send to the server from code that also runs for a fake player on the server (an item's use, then the
 * same work done directly), and a thrown error there skipped that work too. Sent while a click runs, it waits for the game's own packet
 * ({@link org.kylebeep.legacyconnector.core.AfterClick}).
 */
public final class LegacyClientPayloads {
    private LegacyClientPayloads() {}

    public static void send(CustomPacketPayload payload) {
        send(payload, () -> {});
    }

    /** @param leaving told right before the payload goes to the connection, which a click can put off */
    public static void send(CustomPacketPayload payload, Runnable leaving) {
        if (onClient(FMLEnvironment.dist.isClient()) && !org.kylebeep.legacyconnector.core.AfterClick.later(() -> Client.send(payload, leaving))) Client.send(payload, leaving);
    }

    /** Whether a serverbound send can go anywhere in this distribution. */
    static boolean onClient(boolean clientDist) {
        return clientDist;
    }

    /* Capture the connection once: it can disappear between a separate check and a send. */
    static <T> void dispatch(Supplier<T> connection, Consumer<T> send) {
        T current = connection.get();
        if (current != null) send.accept(current);
    }

    private static final class Client {
        private static void send(CustomPacketPayload payload, Runnable leaving) {
            // no game yet while mods load
            dispatch(() -> connection(net.minecraft.client.Minecraft.getInstance()), listener -> {
                leaving.run();
                listener.send(payload);
            });
        }

        private static net.minecraft.client.multiplayer.ClientPacketListener connection(net.minecraft.client.Minecraft game) {
            return game == null ? null : game.getConnection();
        }
    }
}
