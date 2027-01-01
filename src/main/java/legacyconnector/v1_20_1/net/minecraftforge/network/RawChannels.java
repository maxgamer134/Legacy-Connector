package legacyconnector.v1_20_1.net.minecraftforge.network;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * The channels a mod can address by name ({@code NetworkDirection.buildPacket(Pair.of(buffer, index), channelName)}): every {@code SimpleChannel} and
 * {@code EventNetworkChannel} registers a factory that wraps raw bytes into its own payload type, because NeoForge 1.21.1 can only encode packets of a registered
 * payload type (Forge 1.20.1 sent any byte buffer under any channel name).
 */
public final class RawChannels {
    /** Builds the payload of a channel from the data a mod encoded itself; {@code index} is the message index of a {@code SimpleChannel} (0 for event channels). */
    @FunctionalInterface
    public interface Factory {
        CustomPacketPayload payload(FriendlyByteBuf data, int index);
    }

    /**
     * Builds the payload of a channel from the bytes of a whole 1.20.1 custom payload packet ({@code new ClientboundCustomPayloadPacket(name, buffer)}):
     * for a {@code SimpleChannel} the first byte is the message index, as Forge wrote it.
     */
    @FunctionalInterface
    public interface WireFactory {
        CustomPacketPayload payload(byte[] wire);
    }

    /** A channel payload that can give back the bytes a 1.20.1 packet of it carried ({@code packet.getData()}). */
    public interface WireBytes extends org.kylebeep.legacyconnector.core.network.OldModPayload {
        byte[] wireBytes();

        /** The channel's name as the mod gave it (the payload type's id may differ: {@link ChannelIds}). */
        ResourceLocation channel();

        @Override
        default String shownChannel() {
            return channel().toString();
        }
    }

    private static final Map<ResourceLocation, Factory> FACTORIES = new ConcurrentHashMap<>();
    private static final Map<ResourceLocation, WireFactory> WIRE = new ConcurrentHashMap<>();

    private RawChannels() {}

    public static void register(ResourceLocation name, Factory factory) {
        FACTORIES.put(name, factory);
    }

    public static void registerWire(ResourceLocation name, WireFactory factory) {
        WIRE.put(name, factory);
    }

    /**
     * The payload of a known channel built from a buffer that holds a whole packet's bytes (Forge's raw login payloads and their answers; for a
     * {@code SimpleChannel} the message index first), or null when no channel of that name exists on this side. The buffer is not read.
     */
    public static CustomPacketPayload fromWire(ResourceLocation name, FriendlyByteBuf data) {
        byte[] bytes = new byte[data.readableBytes()];
        data.getBytes(data.readerIndex(), bytes);
        return fromWire(name, bytes);
    }

    /**
     * The payload of a known channel built from a packet's whole bytes, or null when no channel of that name exists on this side or NeoForge refused it
     * (the caller's raw envelope can still be sent).
     */
    public static CustomPacketPayload fromWire(ResourceLocation name, byte[] wire) {
        WireFactory f = name == null || ChannelIds.refused(name) ? null : WIRE.get(name);
        return f == null ? null : f.payload(wire);
    }

    /** The vanilla packet carrying a payload in the given direction. */
    public static Packet<?> wrap(NetworkDirection direction, CustomPacketPayload payload) {
        return direction.getReceptionSide() == net.neoforged.fml.LogicalSide.CLIENT ? new ClientboundCustomPayloadPacket(payload) : new ServerboundCustomPayloadPacket(payload);
    }

    /** {@code NetworkDirection.buildPacket}: the packet of a channel this layer knows; a channel nobody registered gets a packet that is {@code null} (it cannot be encoded). */
    public static ICustomPacket<Packet<?>> build(NetworkDirection direction, FriendlyByteBuf data, int index, ResourceLocation channel) {
        Factory f = FACTORIES.get(channel);
        CustomPacketPayload payload = f == null ? null : f.payload(data, index);
        // a refused channel's payload type cannot be sent: the raw envelope can, and the other side drops it with a line
        if (payload instanceof WireBytes wire && ChannelIds.refused(channel)) {
            payload = new org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyRawPayload(channel, wire.wireBytes());
        }
        Packet<?> packet = payload == null ? null : wrap(direction, payload);
        return new RawPacket(packet, data, index, channel);
    }

    static ICustomPacket<Packet<?>> raw(Packet<?> packet, FriendlyByteBuf data, ResourceLocation channel) {
        return new RawPacket(packet, data, 0, channel);
    }

    /** What {@code buildPacket} returns: Forge mixed ICustomPacket into the vanilla payload packet; here it holds it ({@link #getThis}). */
    private record RawPacket(Packet<?> packet, FriendlyByteBuf data, int index, ResourceLocation name) implements ICustomPacket<Packet<?>> {
        @Override
        public FriendlyByteBuf getInternalData() {
            return data;
        }

        @Override
        public int getIndex() {
            return index;
        }

        @Override
        public ResourceLocation getName() {
            return name;
        }

        @Override
        public Packet<?> getThis() {
            return packet;
        }
    }
}
