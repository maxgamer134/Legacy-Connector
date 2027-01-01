package org.kylebeep.legacyconnector.v1_20_1.migrate;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.ConnectionProtocol;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.ProtocolInfo;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.VarInt;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.PacketType;
import net.minecraft.network.protocol.configuration.ConfigurationProtocols;
import net.minecraft.network.protocol.game.GameProtocols;
import net.minecraft.network.protocol.handshake.HandshakeProtocols;
import net.minecraft.network.protocol.login.LoginProtocols;
import net.minecraft.network.protocol.status.StatusProtocols;
import org.kylebeep.legacyconnector.util.Declared;

/**
 * A vanilla packet written into and read from a mod's own buffer by its 1.19.2/1.20.1 numeric id ({@code ConnectionProtocol.getProtocolForPacket},
 * {@code getPacketId}, {@code createPacket}, {@code Packet.write}: a network field type that carries a vanilla packet inside a mod packet). Since 1.20.5
 * a protocol is a codec, not a table of packet classes. The ids are still there: each protocol and direction numbers its packets in registration order
 * ({@code ProtocolInfo.Unbound.listPackets}), which is the id the codec writes. So {@code getPacketId} answers that id (-1 for a packet the protocol and
 * direction do not have, as 1.20.1's table did), {@code write} writes the packet's body as the codec writes it without the id, and
 * {@code createPacket} reads a body of the given id (null for an id the direction does not have).
 */
public final class VanillaPackets1201 {
    private static final Map<Object, ProtocolInfo<?>> PLAY = new ConcurrentHashMap<>();
    private static volatile Map<ConnectionProtocol, Map<PacketFlow, List<PacketType<?>>>> types;

    private VanillaPackets1201() {}

    private static ProtocolInfo.Unbound<?, ?> template(ConnectionProtocol protocol, PacketFlow flow) {
        boolean server = flow == PacketFlow.SERVERBOUND;
        return switch (protocol) {
            case PLAY -> server ? GameProtocols.SERVERBOUND_TEMPLATE : GameProtocols.CLIENTBOUND_TEMPLATE;
            case CONFIGURATION -> server ? ConfigurationProtocols.SERVERBOUND_TEMPLATE : ConfigurationProtocols.CLIENTBOUND_TEMPLATE;
            case LOGIN -> server ? LoginProtocols.SERVERBOUND_TEMPLATE : LoginProtocols.CLIENTBOUND_TEMPLATE;
            case STATUS -> server ? StatusProtocols.SERVERBOUND_TEMPLATE : StatusProtocols.CLIENTBOUND_TEMPLATE;
            case HANDSHAKING -> server ? HandshakeProtocols.SERVERBOUND_TEMPLATE : null;
        };
    }

    /** The packet types of a protocol and direction by id (index = the id the codec writes). */
    static List<PacketType<?>> types(ConnectionProtocol protocol, PacketFlow flow) {
        Map<ConnectionProtocol, Map<PacketFlow, List<PacketType<?>>>> all = types;
        if (all == null) {
            all = new EnumMap<>(ConnectionProtocol.class);
            for (ConnectionProtocol p : ConnectionProtocol.values()) {
                Map<PacketFlow, List<PacketType<?>>> byFlow = new EnumMap<>(PacketFlow.class);
                for (PacketFlow f : PacketFlow.values()) {
                    List<PacketType<?>> list = new ArrayList<>();
                    ProtocolInfo.Unbound<?, ?> t = template(p, f);
                    if (t != null) t.listPackets((type, id) -> {
                        while (list.size() <= id) list.add(null);
                        list.set(id, type);
                    });
                    byFlow.put(f, List.copyOf(list.stream().map(x -> x == null ? MISSING : x).toList()));
                }
                all.put(p, byFlow);
            }
            types = all;
        }
        return all.get(protocol).get(flow);
    }

    private static final PacketType<?> MISSING = new PacketType<>(PacketFlow.CLIENTBOUND, net.minecraft.resources.ResourceLocation.withDefaultNamespace("legacyconnector_missing"));

    private static ProtocolInfo<?> bound(ConnectionProtocol protocol, PacketFlow flow) {
        boolean server = flow == PacketFlow.SERVERBOUND;
        return switch (protocol) {
            case PLAY -> {
                RegistryAccess registries = MigrateContext.registries();
                yield PLAY.computeIfAbsent(List.of(flow, registries), k -> (server ? GameProtocols.SERVERBOUND_TEMPLATE : GameProtocols.CLIENTBOUND_TEMPLATE)
                        .bind(RegistryFriendlyByteBuf.decorator(registries)));
            }
            case CONFIGURATION -> server ? ConfigurationProtocols.SERVERBOUND : ConfigurationProtocols.CLIENTBOUND;
            case LOGIN -> server ? LoginProtocols.SERVERBOUND : LoginProtocols.CLIENTBOUND;
            case STATUS -> server ? StatusProtocols.SERVERBOUND : StatusProtocols.CLIENTBOUND;
            case HANDSHAKING -> server ? HandshakeProtocols.SERVERBOUND : null;
        };
    }

    /** {@code ConnectionProtocol.getProtocolForPacket(packet)}: the protocol that has the packet's type (play first: a type in two is a play packet). */
    public static ConnectionProtocol protocolOf(Packet<?> packet) {
        PacketType<?> type = packet.type();
        if (types(ConnectionProtocol.PLAY, type.flow()).contains(type)) return ConnectionProtocol.PLAY;
        for (ConnectionProtocol p : ConnectionProtocol.values()) {
            if (types(p, type.flow()).contains(type)) return p;
        }
        return ConnectionProtocol.PLAY;
    }

    /** {@code protocol.getPacketId(flow, packet)}: the packet's id in that protocol and direction, -1 when it has none there. */
    public static Integer packetId(ConnectionProtocol protocol, PacketFlow flow, Packet<?> packet) {
        int id = packetIdInt(protocol, flow, packet);
        return id < 0 ? null : id;   // 1.19's getPacketId: null for a packet the protocol does not know
    }

    /** 1.20.1's {@code int getPacketId(flow, packet)} (1.19.4 made it an int): -1 for a packet the protocol does not know. */
    public static int packetIdInt(ConnectionProtocol protocol, PacketFlow flow, Packet<?> packet) {
        return types(protocol, flow).indexOf(packet.type());
    }

    /** {@code packet.write(buf)}: the packet's body as its protocol's codec writes it (without the id); a mod's own packet class runs its own {@code write}. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void write(Packet<?> packet, FriendlyByteBuf buf) {
        RuntimeException failure;
        try {
            PacketType<?> type = packet.type();
            ProtocolInfo info = bound(protocolOf(packet), type.flow());
            ByteBuf whole = Unpooled.buffer();
            try {
                info.codec().encode(whole, packet);
                VarInt.read(whole);
                buf.writeBytes(whole);
            } finally {
                whole.release();
            }
            return;
        } catch (RuntimeException e) {
            failure = e;
        }
        try {
            Method own = Declared.publicMethod(packet.getClass(), "write", FriendlyByteBuf.class);
            own.invoke(packet, buf);
        } catch (ReflectiveOperationException e) {
            throw failure;
        }
    }

    /** {@code protocol.createPacket(flow, id, buf)}: the packet of that id read from the buffer (null for an id the direction does not have). */
    public static Packet<?> createPacket(ConnectionProtocol protocol, PacketFlow flow, int id, FriendlyByteBuf buf) {
        List<PacketType<?>> list = types(protocol, flow);
        if (id < 0 || id >= list.size() || list.get(id) == MISSING) return null;
        ByteBuf head = VarInt.write(Unpooled.buffer(5), id);
        int headLength = head.readableBytes();
        ByteBuf joined = Unpooled.wrappedBuffer(head, buf.retainedSlice());
        try {
            Packet<?> packet = (Packet<?>) bound(protocol, flow).codec().decode(joined);
            buf.skipBytes(joined.readerIndex() - headLength);
            return packet;
        } finally {
            joined.release();
        }
    }
}
