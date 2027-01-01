package org.kylebeep.legacyconnector.core.network;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.fml.loading.FMLEnvironment;

/**
 * Serverbound legacy packets use the current client connection, if there is one. A dedicated server has none, so the packet is dropped as on a
 * client that is not connected: mods send to the server from code that also runs for a fake player on the server (an item's use, then the
 * same work done directly), and a thrown error there skipped that work too. Sent while a click runs, it waits for the game's own packet
 * ({@link org.kylebeep.legacyconnector.core.AfterClick}).
 */
public final class LegacyClientPayloads {
    private static final Map<String, Function<Connection, CustomPacketPayload>> AHEAD = new ConcurrentHashMap<>();

    /** Takes what would leave, for tests: they have no connection. */
    static volatile Consumer<CustomPacketPayload> instead;

    private LegacyClientPayloads() {}

    /** What leaves right ahead of every message of a family, made when the message goes to the connection: a click can put that off. */
    public static void ahead(String family, Function<Connection, CustomPacketPayload> payload) {
        AHEAD.put(family, payload);
    }

    public static void send(CustomPacketPayload payload) {
        Consumer<CustomPacketPayload> test = instead;
        if (test == null && !onClient(FMLEnvironment.dist.isClient())) return;
        Runnable send = test == null ? () -> Client.send(payload) : () -> leave(payload, null, test);
        if (!org.kylebeep.legacyconnector.core.AfterClick.later(send)) send.run();
    }

    static void leave(CustomPacketPayload payload, Connection connection, Consumer<CustomPacketPayload> send) {
        var ahead = payload instanceof LegacyPayload message ? AHEAD.get(message.version()) : null;
        if (ahead != null) send.accept(ahead.apply(connection));
        send.accept(payload);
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
            // no game yet while mods load
            dispatch(() -> connection(net.minecraft.client.Minecraft.getInstance()), listener -> leave(payload, listener.getConnection(), listener::send));
        }

        private static net.minecraft.client.multiplayer.ClientPacketListener connection(net.minecraft.client.Minecraft game) {
            return game == null ? null : game.getConnection();
        }
    }
}
