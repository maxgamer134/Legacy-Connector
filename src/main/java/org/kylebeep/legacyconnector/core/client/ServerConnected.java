package org.kylebeep.legacyconnector.core.client;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.network.Connection;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;

/**
 * The moment this client is connected to a server. FML posted {@code ClientConnectedToServerEvent} at the end of its handshake, before the login packet
 * made the client's world, and mods set up what their worlds need there (Mystcraft: the client's saved data its dimension's provider reads). The new
 * game asks a dimension for its light and weather while the level is being built, before {@code LevelEvent.Load}, so the event has to come before that:
 * at the start of the login packet ({@code ClientPacketListenerConnectedMixin}).
 */
public final class ServerConnected {
    private static final List<Consumer<Connection>> LISTENERS = new CopyOnWriteArrayList<>();

    /** The connection the listeners were last told of: once per connection. */
    private static volatile Connection told;

    private static volatile String address = "";

    private ServerConnected() {
    }

    private static boolean registered;

    /** {@code listener} is run for every connection, on the game's thread, before the first world of it exists. */
    public static synchronized void listen(IEventBus bus, Consumer<Connection> listener) {
        LISTENERS.add(listener);
        if (registered) return;
        registered = true;
        // when the login packet's hook did not come through: the player exists, the mods' own login listeners run after this
        bus.addListener(EventPriority.HIGHEST, (ClientPlayerNetworkEvent.LoggingIn e) -> tell(e.getConnection(), null));
        bus.addListener((ClientPlayerNetworkEvent.LoggingOut e) -> ended());
    }

    /** Tells the listeners of {@code connection}, unless they know it. */
    public static void tell(Connection connection, ServerData server) {
        if (connection == null || told == connection) return;
        told = connection;
        address = server == null || server.ip == null ? "" : server.ip;
        for (var listener : LISTENERS) listener.accept(connection);
    }

    /** The address of the server as the player entered it; empty in the player's own world. */
    public static String address() {
        return address;
    }

    public static void ended() {
        told = null;
        address = "";
    }
}
