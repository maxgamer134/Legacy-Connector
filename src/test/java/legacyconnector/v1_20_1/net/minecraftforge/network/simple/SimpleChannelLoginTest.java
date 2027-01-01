package legacyconnector.v1_20_1.net.minecraftforge.network.simple;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.netty.buffer.Unpooled;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import legacyconnector.v1_20_1.net.minecraftforge.network.HandshakeHandler;
import legacyconnector.v1_20_1.net.minecraftforge.network.LoginExchange;
import legacyconnector.v1_20_1.net.minecraftforge.network.NetworkEvent;
import legacyconnector.v1_20_1.net.minecraftforge.network.RawChannels;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** Forge 1.20.1 login messages of a SimpleChannel (sent in the configuration phase here) and the channel's wire format for hand-built packets. */
class SimpleChannelLoginTest {
    /** The game's packets name things of the registries. */
    @BeforeAll
    static void game() {
        GameForTests.boot();
    }

    /** A login message the way mods write them: an index field the channel sets (given back as Forge's IntSupplier), one int of content. */
    public static final class Sync implements java.util.function.IntSupplier {
        int loginIndex = -1;
        int value;

        public Sync() {
            this.value = 7;
        }

        Sync(int value) {
            this.value = value;
        }

        @Override
        public int getAsInt() {
            return loginIndex;
        }
    }

    public static final class Ack {
    }

    private static SimpleChannel channel(String path) {
        return new SimpleChannel(ResourceLocation.fromNamespaceAndPath("lctest", path), () -> "1", v -> true, v -> true);
    }

    private static <M> void noop(M m, Supplier<NetworkEvent.Context> c) {
    }

    @Test
    void loginListIsSentInOrderWithIndicesSet() {
        SimpleChannel ch = channel("login_list");
        List<Boolean> asked = new ArrayList<>();
        ch.messageBuilder(Sync.class, 3)
                .encoder((m, b) -> b.writeInt(m.value))
                .decoder(b -> new Sync(b.readInt()))
                .loginIndex(m -> m.loginIndex, (m, i) -> m.loginIndex = i)
                .buildLoginPacketList(isLocal -> {
                    asked.add(isLocal);
                    return List.of(org.apache.commons.lang3.tuple.Pair.of("a", new Sync(1)), org.apache.commons.lang3.tuple.Pair.of("b", new Sync(2)));
                })
                .consumerNetworkThread(HandshakeHandler.indexFirst((handler, msg, ctx) -> {}))
                .add();
        ch.messageBuilder(Ack.class, 4).encoder((m, b) -> {}).decoder(b -> new Ack()).consumerMainThread(SimpleChannelLoginTest::noop).add();

        List<LoginExchange.Outgoing> payloads = ch.loginPayloads(true);
        assertEquals(List.of(true), asked);
        assertEquals(2, payloads.size());
        assertEquals("a", payloads.get(0).context());
        assertTrue(payloads.get(0).needsResponse());
        // Forge's wire format of a message: index byte, then the mod's encoding (the login index the exchange gives it is set first)
        assertArrayEquals(new byte[] {3, 0, 0, 0, 2}, payloads.get(1).encode().apply(4));
    }

    /**
     * A relocated copy of a library (GeckoLib 3 shaded into another mod) asks {@code NetworkRegistry.findTarget} and builds a second channel of the same
     * name: the first is found, and a packet of that name stays bytes until each channel decodes it with its own index table.
     */
    @Test
    void secondChannelOfANameSharesItsPackets() {
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath("lctest", "shared");
        assertNull(SimpleChannel.existing(id));
        SimpleChannel first = new SimpleChannel(id, () -> "2", v -> true, v -> true);
        assertSame(first, SimpleChannel.existing(id));
        assertEquals("2", first.version());
        SimpleChannel second = new SimpleChannel(id, () -> "2", v -> true, v -> true);
        assertSame(first, SimpleChannel.existing(id), "the first channel answers findTarget");
        first.messageBuilder(Sync.class, 0).encoder((m, b) -> b.writeInt(m.value)).decoder(b -> new Sync(b.readInt())).consumerMainThread(SimpleChannelLoginTest::noop).add();
        second.messageBuilder(Ack.class, 0).encoder((m, b) -> {}).decoder(b -> new Ack()).consumerMainThread(SimpleChannelLoginTest::noop).add();
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.wrappedBuffer(new byte[] {0, 0, 0, 0, 9}));
        SimpleChannel.Payload p = first.decode(buf);
        assertNull(p.message, "decoded later, once per channel");
        assertEquals(0, p.rawIndex);
        assertArrayEquals(new byte[] {0, 0, 0, 9}, p.raw);
    }

    @Test
    void markAsLoginPacketSendsOneDefaultInstance() {
        SimpleChannel ch = channel("login_default");
        ch.messageBuilder(Sync.class, 0).encoder((m, b) -> b.writeInt(m.value)).decoder(b -> new Sync(b.readInt()))
                .consumerMainThread(SimpleChannelLoginTest::noop).markAsLoginPacket().add();
        List<LoginExchange.Outgoing> payloads = ch.loginPayloads(false);
        assertEquals(1, payloads.size());
        assertArrayEquals(new byte[] {0, 0, 0, 0, 7}, payloads.get(0).encode().apply(0));
        assertTrue(channel("login_none").loginPayloads(false).isEmpty());
        SimpleChannel quiet = channel("login_quiet");
        quiet.messageBuilder(Sync.class, 0).encoder((m, b) -> b.writeInt(m.value)).decoder(b -> new Sync(b.readInt()))
                .consumerMainThread(SimpleChannelLoginTest::noop).markAsLoginPacket().noResponse().add();
        assertFalse(quiet.loginPayloads(false).get(0).needsResponse(), "noResponse(): the server does not wait for an answer");
    }

    @Test
    void handshakeConsumersRunWithAHandler() {
        List<Object> seen = new ArrayList<>();
        HandshakeHandler.<Sync>indexFirst((handler, msg, ctx) -> {
            seen.add(handler);
            seen.add(msg);
        }).accept(new Sync(5), () -> null);
        assertEquals(2, seen.size());
        assertInstanceOf(HandshakeHandler.class, seen.get(0));
    }

    @Test
    void loginListElementsAreUnpaired() {
        Object msg = new Object();
        assertSame(msg, SimpleChannel.loginMessageOf(org.apache.commons.lang3.tuple.Pair.of("x", msg)));
        assertSame(msg, SimpleChannel.loginMessageOf(com.mojang.datafixers.util.Pair.of("x", msg)));
        assertSame(msg, SimpleChannel.loginMessageOf(msg));
    }

    @Test
    void wireBytesOfAHandBuiltPacketBecomeTheChannelsPayload() {
        SimpleChannel ch = channel("wire");
        ch.messageBuilder(Sync.class, 9).encoder((m, b) -> b.writeInt(m.value)).decoder(b -> new Sync(b.readInt()))
                .consumerMainThread(SimpleChannelLoginTest::noop).add();
        byte[] wire = {9, 0, 0, 1, 0};
        CustomPacketPayload p = RawChannels.fromWire(ch.getName(), wire);
        assertInstanceOf(SimpleChannel.Payload.class, p);
        assertArrayEquals(wire, ((RawChannels.WireBytes) p).wireBytes());
        assertNull(RawChannels.fromWire(ResourceLocation.fromNamespaceAndPath("lctest", "nobody"), wire));
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.wrappedBuffer(wire));
        assertEquals(5, buf.readableBytes());
    }

    /** Forge's encodeMessage writes the packet as it goes out, the message index first, and answers the login index (none: Integer.MIN_VALUE). */
    @Test
    void aMessageTheModEncodesItselfIsTheWholePacket() {
        SimpleChannel ch = channel("encoded");
        ch.messageBuilder(Sync.class, 9).encoder((m, b) -> b.writeInt(m.value)).decoder(b -> new Sync(b.readInt()))
                .consumerMainThread(SimpleChannelLoginTest::noop).add();
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        int login = ch.encodeMessage(new Sync(256), buf);
        byte[] wire = {9, 0, 0, 1, 0};
        assertArrayEquals(wire, java.util.Arrays.copyOf(buf.array(), buf.writerIndex()));
        assertEquals(Integer.MIN_VALUE, login);
        // the two ways such a buffer is sent: as a reply of the dispatcher, and as a packet made by the direction
        assertArrayEquals(wire, ((RawChannels.WireBytes) RawChannels.fromWire(ch.getName(), buf)).wireBytes());
        var packet = (net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket) legacyconnector.v1_20_1.net.minecraftforge.network.NetworkDirection.PLAY_TO_CLIENT
                .buildPacket(org.apache.commons.lang3.tuple.Pair.of(buf, login), ch.getName()).getThis();
        assertArrayEquals(wire, ((RawChannels.WireBytes) packet.payload()).wireBytes());
    }

    /**
     * A mod that splits large messages gives the encoder a buffer with a number of its own in front; the encoder takes that number away, writes the message
     * and reads the index back from the front, to write the header of the first part.
     */
    @Test
    void anEncoderFindsTheIndexInFrontOfItsMessage() {
        SimpleChannel ch = channel("split");
        int[] read = new int[2];
        ch.messageBuilder(Sync.class, 7).encoder((m, b) -> {
            read[0] = b.readInt();
            b.discardReadBytes();
            b.writeInt(m.value);
            read[1] = b.readUnsignedByte();
            b.setIndex(0, 0);
            b.writeByte(read[1]);
            b.writeShort(2);
        }).decoder(b -> new Sync(b.readInt())).consumerMainThread(SimpleChannelLoginTest::noop).add();
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        buf.writeInt(1234);
        ch.encodeMessage(new Sync(5), buf);
        assertArrayEquals(new int[] {1234, 7}, read);
        assertArrayEquals(new byte[] {7, 0, 2}, ((RawChannels.WireBytes) RawChannels.fromWire(ch.getName(), buf)).wireBytes());
    }

    @Test
    void encodeMessageAnswersTheLoginIndex() {
        SimpleChannel ch = channel("encoded_login");
        ch.messageBuilder(Sync.class, 3).loginIndex(m -> m.loginIndex, (m, i) -> m.loginIndex = i).encoder((m, b) -> b.writeInt(m.value))
                .decoder(b -> new Sync(b.readInt())).consumerMainThread(SimpleChannelLoginTest::noop).add();
        Sync message = new Sync(1);
        message.loginIndex = 42;
        assertEquals(42, ch.encodeMessage(message, new FriendlyByteBuf(Unpooled.buffer())));
    }
}
