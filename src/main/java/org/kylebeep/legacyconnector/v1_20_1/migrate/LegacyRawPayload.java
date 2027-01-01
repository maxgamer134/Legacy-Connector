package org.kylebeep.legacyconnector.v1_20_1.migrate;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * A 1.20.1 custom payload packet's content on a channel that no 1.20.1 channel object of this game owns: a channel id and raw bytes
 * ({@code new ClientboundCustomPayloadPacket(id, buf)}). The bytes of a channel that a {@code SimpleChannel} or {@code EventNetworkChannel} owns become that
 * channel's own payload instead ({@code RawChannels.fromWire}, see {@code FacadeCompat.newClientboundPayload}), so its receiver gets them.
 * <p>
 * NeoForge 1.21.1 refuses to send a payload of a type the other side did not register ("Payload ... may not be sent"), which Forge 1.20.1 did not check, so such
 * a payload travels inside one envelope type of this layer ({@link #TYPE}, registered optional); a connection whose other side lacks it is left out ({@code OldModPayload}).
 * <p>
 * Forge 1.20.1 ended such a packet in the listener's {@code handleCustomPayload} on the game thread: the client logged "Unknown custom packet identifier",
 * the server asked {@code NetworkHooks.onCustomPayload}, which found no channel. Mods with their own packet systems read their channels at those calls (a
 * mixin) and cancel. NeoForge's {@code handleCustomPayload} makes neither call and stays as it is: {@link #handle} (game thread) gives the packet once to
 * the layer's own method on the listener ({@link ClientEnd}, {@link ServerEnd}: {@code ClientPacketListenerPayload1201Mixin},
 * {@code ServerPacketListenerPayload1201Mixin}), which makes the old call, and translation moves mods' injectors at that call into it (S rows of
 * {@code forward/1.20.1/mixin-targets.tsv}). A packet no injector takes ends as before this layer put the call back: ignored, one line per channel.
 */
public record LegacyRawPayload(ResourceLocation id, byte[] data) implements CustomPacketPayload, org.kylebeep.legacyconnector.core.network.OldModPayload {
    public static final Type<LegacyRawPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("legacyconnector", "legacy_raw_payload"));

    /** Channel id, then the bytes as they are (no length prefix: the rest of the packet). */
    public static final StreamCodec<FriendlyByteBuf, LegacyRawPayload> CODEC = StreamCodec.of((buf, payload) -> {
        buf.writeResourceLocation(payload.id());
        buf.writeBytes(payload.data());
    }, buf -> {
        ResourceLocation id = buf.readResourceLocation();
        byte[] bytes = new byte[buf.readableBytes()];
        buf.readBytes(bytes);
        return new LegacyRawPayload(id, bytes);
    });

    private static final org.kylebeep.legacyconnector.core.network.PeerNames REPORTED = new org.kylebeep.legacyconnector.core.network.PeerNames();

    @Override
    public String shownChannel() {
        return id.toString();
    }

    @Override
    public Type<LegacyRawPayload> type() {
        return TYPE;
    }

    /** Takes raw packets by channel id before the listener's old call sees them (Fabric mods' receivers); true: the packet was its own. */
    @FunctionalInterface
    public interface Receiver {
        boolean receive(LegacyRawPayload payload, IPayloadContext context);
    }

    private static final java.util.List<Receiver> RECEIVERS = new java.util.concurrent.CopyOnWriteArrayList<>();

    public static void addReceiver(Receiver receiver) {
        RECEIVERS.add(receiver);
    }

    /** Called by the runtime on {@link RegisterPayloadHandlersEvent}. */
    public static void register(RegisterPayloadHandlersEvent event) {
        // play only: no legacyconnector payload in the configuration phase (SilentFailureChecks "network phases")
        event.registrar("1").optional().playBidirectional(TYPE, CODEC, LegacyRawPayload::handle);
    }

    /** The client listener's method holding Forge 1.20.1's last call for an unowned packet (the warning). */
    public interface ClientEnd {
        void lc$unownedPayload(net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket packet);
    }

    /** The server listener's method holding Forge 1.20.1's last call for an unowned packet ({@code NetworkHooks.onCustomPayload}). */
    public interface ServerEnd {
        void lc$unownedPayload(net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket packet);
    }

    /** Set by the end of a listener's {@code lc$unownedPayload}: no injector at the old call cancelled. */
    private static final ThreadLocal<boolean[]> REACHED = new ThreadLocal<>();

    private static final org.slf4j.Logger LOGGER = org.slf4j.LoggerFactory.getLogger("LegacyConnector");

    private static void handle(LegacyRawPayload payload, IPayloadContext context) {
        for (Receiver receiver : RECEIVERS) if (receiver.receive(payload, context)) return;
        if (deliver(payload, context.flow(), context.listener()) && REPORTED.first(payload.id().toString())) {
            LOGGER.info("A 1.20.1 mod sent raw packets on channel {}, which no 1.20.1 channel object of this side handles and no mod read; they are ignored"
                    + " as Forge 1.20.1 did", org.kylebeep.legacyconnector.core.network.PeerNames.shown(payload.id().toString()));
        }
    }

    /**
     * Gives the packet to the listener's {@code lc$unownedPayload} once (never to {@code handleCustomPayload} again); true when nothing took it (no
     * injector at the old call cancelled, or the listener has no such method).
     */
    static boolean deliver(LegacyRawPayload payload, net.minecraft.network.protocol.PacketFlow flow, Object listener) {
        boolean[] reached = {false};
        REACHED.set(reached);
        try {
            if (flow == net.minecraft.network.protocol.PacketFlow.CLIENTBOUND && listener instanceof ClientEnd client) {
                client.lc$unownedPayload(new net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket(payload));
            } else if (flow == net.minecraft.network.protocol.PacketFlow.SERVERBOUND && listener instanceof ServerEnd server) {
                server.lc$unownedPayload(new net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket(payload));
            } else {
                return true;
            }
            return reached[0];
        } finally {
            REACHED.remove();
        }
    }

    /** Called last by a listener's {@code lc$unownedPayload}: the packet passed the old call untaken. */
    public static void ended() {
        boolean[] reached = REACHED.get();
        if (reached != null) reached[0] = true;
    }

    /**
     * The logger of the put-back "Unknown custom packet identifier" warning: silent, as 1.21.1 prints no such line (the call is there for mods' injectors;
     * {@link #handle} reports a channel nobody read once).
     */
    public static org.slf4j.Logger silentLogger() {
        return org.slf4j.helpers.NOPLogger.NOP_LOGGER;
    }

    /** The channel id of a raw payload ({@code ClientboundCustomPayloadPacket.getIdentifier()} of 1.20.1). */
    public static ResourceLocation idOf(CustomPacketPayload payload) {
        if (payload instanceof legacyconnector.v1_20_1.net.minecraftforge.network.RawChannels.WireBytes wire) return wire.channel();
        return payload instanceof LegacyRawPayload raw ? raw.id() : payload.type().id();
    }
}
