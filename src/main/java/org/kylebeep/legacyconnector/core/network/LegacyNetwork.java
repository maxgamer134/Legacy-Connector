package org.kylebeep.legacyconnector.core.network;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.slf4j.LoggerFactory;

/** Routes {@link LegacyPayload}s to the legacy family that owns the channel. */
public final class LegacyNetwork {
    private static final Map<String, BiConsumer<LegacyPayload, IPayloadContext>> RECEIVERS = new ConcurrentHashMap<>();

    /**
     * The most a client may send in one message. The old versions took 32767 bytes ({@code C17PacketCustomPayload} and its relatives); twice that,
     * because an item or a tag can be a little longer in today's form.
     */
    static final int SERVER_BOUND = 65536;
    /** The families of the layer's own that send a server more. */
    private static final Map<String, Integer> SERVER_BOUND_OF = Map.of(
            "b1.7.3", 1 << 20, // whole Beta packets, which had no common limit (PacketsB173 has its own)
            "b1.7.3-gui", 1 << 17); // a pasted text of up to 65535 bytes beside the input
    private static final PeerNames TOO_LONG = new PeerNames();

    private LegacyNetwork() {}

    /** Whether a message is of a size its direction takes. */
    static boolean fits(LegacyPayload payload, boolean serverBound) {
        return !serverBound || payload.data().length <= SERVER_BOUND_OF.getOrDefault(payload.version(), SERVER_BOUND);
    }

    public static void registerReceiver(String version, BiConsumer<LegacyPayload, IPayloadContext> receiver) {
        var previous = RECEIVERS.put(version, receiver);
        // one receiver per family: a second one silently takes over the first one's packets
        if (previous != null && previous != receiver)
            LoggerFactory.getLogger("LegacyConnector/network").error("Two receivers registered for legacy payload family {}; the earlier one no longer gets its packets", version);
    }

    public static void onRegisterPayloads(RegisterPayloadHandlersEvent event) {
        // optional(): vanilla clients and servers without the layer can still connect.
        event.registrar("1").optional().playBidirectional(LegacyPayload.TYPE, LegacyPayload.CODEC, LegacyNetwork::receive);
    }

    static void receive(LegacyPayload payload, IPayloadContext context) {
        var receiver = RECEIVERS.get(payload.version());
        if (receiver == null) {
            LoggerFactory.getLogger("LegacyConnector/Network").debug("Dropping legacy message for unknown family {}", PeerNames.shown(payload.version()));
            return;
        }
        if (!fits(payload, context.flow().isServerbound())) {
            if (TOO_LONG.first(payload.version() + " " + payload.channel()))
                LoggerFactory.getLogger("LegacyConnector/Network").warn("Dropped a message of {} bytes from a client on legacy channel {} ({}): more than a server takes",
                        payload.data().length, PeerNames.shown(payload.channel()), payload.version());
            return;
        }
        receiver.accept(payload, context);
    }
}
