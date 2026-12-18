package org.kylepitcock.legacyconnector.core.network;

import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.fml.loading.FMLEnvironment;

/**
 * Serverbound legacy packets use the current client connection, if there is one. A dedicated server has none, so the packet is dropped as on a
 * client that is not connected: mods send to the server from code that also runs for a fake player on the server (an item's use, then the
 * same work done directly), and a thrown error there skipped that work too.
 */
public final class LegacyClientPayloads {
    private LegacyClientPayloads() {}

    public static void send(CustomPacketPayload payload) {
        if (onClient(FMLEnvironment.dist.isClient())) Client.send(payload);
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
        private static void send(CustomPacketPayload payload) {
            dispatch(() -> net.minecraft.client.Minecraft.getInstance().getConnection(), listener -> listener.send(payload));
        }
    }
}
