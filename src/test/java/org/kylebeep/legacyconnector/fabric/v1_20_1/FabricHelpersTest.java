package org.kylebeep.legacyconnector.fabric.v1_20_1;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.netty.buffer.Unpooled;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.PacketSendListener;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

/** The parts of the Fabric API 1.20.1 helpers that need no running game: who receives a channel, what is sent, listeners. */
class FabricHelpersTest {
    @Test
    void aChannelKeepsItsFirstReceiver() {
        ChannelReceivers<String, String> r = new ChannelReceivers<>();
        assertTrue(r.register("a", "first"));
        assertFalse(r.register("a", "second"));
        assertEquals("first", r.get(new Object(), "a"));
        assertEquals("first", r.unregister("a"));
        assertNull(r.get(new Object(), "a"));
    }

    @Test
    void aReceiverOfOneConnectionIsForThatConnection() {
        ChannelReceivers<String, String> r = new ChannelReceivers<>();
        Object one = new Object();
        Object two = new Object();
        r.register("global", "g");
        assertFalse(r.register(one, "global", "other"), "the global receiver has the channel");
        assertTrue(r.register(one, "own", "o"));
        assertEquals("o", r.get(one, "own"));
        assertNull(r.get(two, "own"));
        assertEquals("g", r.unregister(one, "global"));
        assertNull(r.get(one, "global"));
        assertEquals("g", r.get(two, "global"));
        assertEquals(Set.of("own"), r.channels(one));
        assertEquals(Set.of("global"), r.channels(two));
        r.forget(one);
        assertEquals("g", r.get(one, "global"));
        assertNull(r.get(one, "own"));
    }

    private record Hello(int number) implements LegacyFabricPacket {
        static final LegacyPacketType<Hello> TYPE = LegacyPacketType.create(Identifier.fromNamespaceAndPath("my_mod", "hello"), buf -> new Hello(buf.readVarInt()));

        @Override
        public void write(FriendlyByteBuf buf) {
            buf.writeVarInt(number);
        }

        @Override
        public LegacyPacketType<?> getType() {
            return TYPE;
        }
    }

    @Test
    void aMessageKeepsItsChannelAndBytesAndTheModKeepsItsBuffer() {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        buf.writeByte(9);
        buf.writeByte(1);
        buf.writeByte(2);
        buf.readByte();
        Identifier channel = Identifier.fromNamespaceAndPath("my_mod", "raw");
        for (int player = 0; player < 2; player++) {
            var payload = FabricNetworking.payload(channel, buf);
            assertEquals(channel, payload.id());
            assertArrayEquals(new byte[] {1, 2}, payload.data());
        }
        var hello = FabricNetworking.payload(new Hello(300));
        assertEquals(Hello.TYPE.getId(), hello.id());
        assertEquals(new Hello(300), Hello.TYPE.read(new FriendlyByteBuf(Unpooled.wrappedBuffer(hello.data()))));
    }

    @Test
    void aNettyListenerHearsOfSuccessAndFailure() {
        List<Boolean> heard = new ArrayList<>();
        PacketSendListener listener = FabricNetworking.listener(future -> heard.add(future.isSuccess()));
        listener.onSuccess();
        assertNull(listener.onFailure());
        assertEquals(List.of(true, false), heard);
        assertNull(FabricNetworking.listener(null));
    }

    @Test
    void theBreakCallbackRunsWhateverEntityItIsGiven() {
        int[] runs = {0};
        FabricObjects.breakCallback(() -> runs[0]++).accept(null);
        assertEquals(1, runs[0]);
    }
}
