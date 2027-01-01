package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.netty.buffer.Unpooled;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.network.LegacyPayload;

class ArchitecturyNetCompatTest {

    /** The carrier holds the id and exactly the unread bytes of the mod's buffer, and leaves the buffer as it was (Architectury's path reads it later). */
    @Test
    void carrierHoldsTheIdAndTheUnreadBytes() {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        buf.writeByte(9);
        buf.writeVarInt(300);
        buf.writeUtf("x");
        buf.readByte();
        int reader = buf.readerIndex();

        LegacyPayload p = ArchitecturyNetCompat.carrier(ResourceLocation.fromNamespaceAndPath("m", "attacker_data"), buf);

        assertEquals(ArchitecturyNetCompat.FAMILY, p.version());
        assertEquals("m:attacker_data", p.channel());
        FriendlyByteBuf back = new FriendlyByteBuf(Unpooled.wrappedBuffer(p.data()));
        assertEquals(300, back.readVarInt());
        assertEquals("x", back.readUtf());
        assertEquals(0, back.readableBytes());
        assertEquals(reader, buf.readerIndex());
        byte[] rest = new byte[buf.readableBytes()];
        buf.getBytes(reader, rest);
        assertArrayEquals(rest, p.data());
    }

    /** What {@code NetworkManager} of Architectury 13 does here: one payload type per id, so a second direction of an id is refused. */
    public static final class Manager {
        static final Map<Object, Object> C2S_TYPE = new HashMap<>(), S2C_TYPE = new HashMap<>(), C2S_RECEIVER = new HashMap<>(), S2C_RECEIVER = new HashMap<>();
        public static Supplier<Object> adaptor = Adaptor::new;

        public static void registerReceiver(Side side, ResourceLocation id, List<?> transformers, Receiver receiver) {
            if (C2S_TYPE.containsKey(id) || S2C_TYPE.containsKey(id)) throw new IllegalStateException(id + " is already registered");
            (side == Side.C2S ? C2S_TYPE : S2C_TYPE).put(id, id);
            (side == Side.C2S ? C2S_RECEIVER : S2C_RECEIVER).put(id, receiver);
        }
    }

    public enum Side { S2C, C2S }

    public interface Receiver {
        void receive(Object buf, Object context);
    }

    public record NativeBuffer(CustomPacketPayload.Type<?> type, byte[] data) {}

    public static final class Adaptor {
        public Object context(Player player, IPayloadContext context, boolean client) {
            return client ? "client" : "server";
        }
    }

    /** Architectury's channel: the layer reads its id. */
    static final class Channel {
        @SuppressWarnings("unused")
        private final ResourceLocation id = ResourceLocation.fromNamespaceAndPath("m", "main");
    }

    record Hit(int strength) {}

    private final List<Object> got = new ArrayList<>();

    @BeforeAll
    static void game() {
        GameForTests.boot();
    }

    @BeforeEach
    void architectury() {
        forget();
        ArchitecturyNetCompat.use(nativeApi());
    }

    @AfterEach
    void forget() {
        ArchitecturyNetCompat.use(null);
        ArchitecturyNetCompat.leftServer();
        List.of(ArchitecturyNetCompat.C2S, ArchitecturyNetCompat.S2C, Manager.C2S_TYPE, Manager.S2C_TYPE, Manager.C2S_RECEIVER, Manager.S2C_RECEIVER).forEach(Map::clear);
    }

    private IPayloadContext context(boolean toServer) throws ReflectiveOperationException {
        Player player = Allocated.of(ServerPlayer.class);
        player.setUUID(PLAYER);
        Allocated.set(player, net.minecraft.world.entity.Entity.class, "level", Allocated.of(net.minecraft.server.level.ServerLevel.class));
        return (IPayloadContext) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] {IPayloadContext.class}, (p, m, a) -> switch (m.getName()) {
            case "flow" -> toServer ? PacketFlow.SERVERBOUND : PacketFlow.CLIENTBOUND;
            case "player" -> player;
            case "reply" -> got.add(a[0]);
            default -> null;
        });
    }

    private static final UUID PLAYER = new UUID(1, 2);

    private static LegacyPayload packet(ResourceLocation id, int value) {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        buf.writeVarInt(value);
        return ArchitecturyNetCompat.carrier(id, buf);
    }

    /** #886: one id with a receiver on each side; each gets the packets of its own direction. */
    @Test
    void oneIdHasAReceiverInEachDirection() throws Exception {
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath("m", "both");
        Receiver server = (buf, context) -> got.add("server " + ((FriendlyByteBuf) buf).readVarInt() + " " + context);
        Receiver client = (buf, context) -> got.add("client " + ((FriendlyByteBuf) buf).readVarInt() + " " + context);
        ArchitecturyNetCompat.registerReceiver(Side.C2S, id, server);
        ArchitecturyNetCompat.registerReceiver(Side.S2C, id, client);

        ArchitecturyNetCompat.receive(packet(id, 7), context(true));
        ArchitecturyNetCompat.receive(packet(id, 8), context(false));

        assertEquals(List.of("server 7 server", "client 8 client"), got);
    }

    /** Architectury's transformers are its own: such a receiver goes there, and only the other direction of the same id is kept by the layer. */
    @Test
    void aReceiverWithTransformersGoesToArchitecturyUnlessTheIdIsTaken() throws Exception {
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath("m", "large");
        Receiver server = (buf, context) -> got.add("server " + ((NativeBuffer) buf).data().length);
        Receiver client = (buf, context) -> got.add("client " + ((FriendlyByteBuf) buf).readVarInt());
        ArchitecturyNetCompat.registerReceiver(Side.C2S, id, List.of("split"), server);
        ArchitecturyNetCompat.registerReceiver(Side.S2C, id, List.of("split"), client);

        assertTrue(Manager.C2S_RECEIVER.containsKey(id));
        ArchitecturyNetCompat.receive(packet(id, 3), context(true));
        ArchitecturyNetCompat.receive(packet(id, 4), context(false));
        assertEquals(List.of("server 1", "client 4"), got);
    }

    /** Architectury 9's {@code NetworkChannel}: a message goes both ways under one id, on a dedicated server too (which has no client receiver). */
    @Test
    void aChannelsMessageGoesBothWays() throws Exception {
        for (boolean client : new boolean[] {true, false}) {
            forget();
            got.clear();
            ArchitecturyNetCompat.use(nativeApi());
            Channel channel = new Channel();
            ArchitecturyChannelCompat.register(channel, Hit.class, (m, buf) -> buf.writeVarInt(((Hit) m).strength()), buf -> new Hit(buf.readVarInt()),
                    (m, context) -> got.add(m + " " + context.get()), client);

            Packet<?> toServer = ArchitecturyChannelCompat.toPacket(channel, Side.C2S, new Hit(5));
            Packet<?> toClient = ArchitecturyChannelCompat.toPacket(channel, Side.S2C, new Hit(300));
            LegacyPayload up = (LegacyPayload) ((ServerboundCustomPayloadPacket) toServer).payload();
            LegacyPayload down = (LegacyPayload) ((ClientboundCustomPayloadPacket) toClient).payload();
            // the id of Architectury 9: the channel's own, then the class name's UUID without dashes
            assertEquals("m:main/" + UUID.nameUUIDFromBytes(Hit.class.getName().getBytes(StandardCharsets.UTF_8)).toString().replace("-", ""), up.channel());
            assertEquals(up.channel(), down.channel());

            ArchitecturyNetCompat.receive(up, context(true));
            ArchitecturyNetCompat.receive(down, context(false));
            assertEquals(client ? List.of(new Hit(5) + " server", new Hit(300) + " client") : List.of(new Hit(5) + " server"), got);
        }
    }

    private static ArchitecturyNetCompat.Api nativeApi() {
        try {
            return new ArchitecturyNetCompat.Api(Manager.C2S_TYPE, Manager.S2C_TYPE, Manager.C2S_RECEIVER, Manager.S2C_RECEIVER, Manager.class.getField("adaptor"),
                    Manager.class, Side.class, Receiver.class, NativeBuffer.class.getConstructor(CustomPacketPayload.Type.class, byte[].class),
                    Receiver.class.getMethod("receive", Object.class, Object.class));
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    /** At a join the server names the ids it takes, the client keeps them and answers with its own; leaving forgets them. */
    @Test
    void eachSideLearnsWhatTheOtherTakes() throws Exception {
        ResourceLocation up = ResourceLocation.fromNamespaceAndPath("m", "up"), down = ResourceLocation.fromNamespaceAndPath("m", "down");
        Receiver none = (buf, context) -> {};
        ArchitecturyNetCompat.registerReceiver(Side.C2S, up, none);
        ArchitecturyNetCompat.registerReceiver(Side.S2C, down, none);
        assertFalse(ArchitecturyNetCompat.canServerReceive(up));

        ArchitecturyNetCompat.receive(ArchitecturyNetCompat.ids(true), context(false));
        assertTrue(ArchitecturyNetCompat.canServerReceive(up));
        assertFalse(ArchitecturyNetCompat.canServerReceive(down));
        assertEquals(1, got.size());

        IPayloadContext server = context(true);
        assertFalse(ArchitecturyNetCompat.canPlayerReceive((ServerPlayer) server.player(), down));
        ArchitecturyNetCompat.receive((LegacyPayload) got.get(0), server);
        assertTrue(ArchitecturyNetCompat.canPlayerReceive((ServerPlayer) server.player(), down));
        assertFalse(ArchitecturyNetCompat.canPlayerReceive((ServerPlayer) server.player(), up));

        ArchitecturyNetCompat.leftServer();
        assertFalse(ArchitecturyNetCompat.canServerReceive(up));
    }
}
