package legacyconnector.v1_12_2.net.minecraft.client.network;

import java.net.UnknownHostException;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.client.multiplayer.ServerData;

/**
 * Asks servers for their status (MOTD, player count, version, latency) through the game's pinger; what it knows is copied into the legacy
 * entry every tick until the server has answered in full. An address that is not found or a refused connection is the caller's to report, as in 1.12.2.
 */
public class ServerPinger {
    private final net.minecraft.client.multiplayer.ServerStatusPinger modern = new net.minecraft.client.multiplayer.ServerStatusPinger();
    private final Map<ServerData, net.minecraft.client.multiplayer.ServerData> pending = new java.util.concurrent.ConcurrentHashMap<>();

    public ServerPinger() {
    }

    public void ping(ServerData server) throws UnknownHostException {
        try (var once = org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesClock1122.once()) {
            mcc$ping(server); // reads the address here and again in the game's pinger
        }
    }

    private void mcc$ping(ServerData server) throws UnknownHostException {
        var data = server.mcc$modern();
        // the game's pinger only writes "can't connect" into its own entry for an unknown address, 1.12.2's threw
        if (net.minecraft.client.multiplayer.resolver.ServerNameResolver.DEFAULT
                .resolveAddress(net.minecraft.client.multiplayer.resolver.ServerAddress.parseString(data.ip)).isEmpty()) throw new UnknownHostException(data.ip);
        pending.put(server, data);
        boolean asked = false;
        try {
            modern.pingServer(data, () -> copy(server, data), () -> {
                data.setState(data.protocol == net.minecraft.SharedConstants.getCurrentVersion().getProtocolVersion()
                        ? net.minecraft.client.multiplayer.ServerData.State.SUCCESSFUL : net.minecraft.client.multiplayer.ServerData.State.INCOMPATIBLE);
                copy(server, data);
            });
            asked = true;
        } finally {
            if (!asked) pending.remove(server); // the caller writes the reason into the entry: a later copy must not take it away
        }
    }

    private static boolean answered(net.minecraft.client.multiplayer.ServerData data) {
        return data.state() == net.minecraft.client.multiplayer.ServerData.State.SUCCESSFUL || data.state() == net.minecraft.client.multiplayer.ServerData.State.INCOMPATIBLE;
    }

    private static void copy(ServerData server, net.minecraft.client.multiplayer.ServerData data) {
        server.mcc$update(data);
        if (!answered(data)) server.pingToServer = -1L; // 1.12.2's number for "no answer yet" and for a failed connection
    }

    /** Drives the pending pings (called every tick by the screen that pings) and copies what arrived. */
    public void pingPendingNetworks() {
        modern.tick();
        pending.forEach((legacy, data) -> {
            boolean done = answered(data);
            copy(legacy, data);
            if (done) pending.remove(legacy, data);
        });
    }

    public void clearPendingNetworks() {
        modern.removeAll();
        pending.clear();
    }
}
