package legacyconnector.v1_20_1.net.minecraftforge.network.simple;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;

import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

/**
 * Forge 1.20.1 encoded a message once when it was sent, and the receiver always decoded its own copy. A message that carries a buffer and writes it with
 * {@code writeBytes} (which drains the source) must reach every receiver whole, however often the payload is written out.
 */
class SimpleChannelEncodeOnceTest {
    /** A message like a UI-open packet: a buffer the server filled, written into the packet as it is. */
    static final class Carrier {
        final FriendlyByteBuf data;

        Carrier(FriendlyByteBuf data) {
            this.data = data;
        }

        void encode(FriendlyByteBuf buf) {
            buf.writeVarInt(data.readableBytes());
            buf.writeBytes(data);
        }

        static Carrier decode(FriendlyByteBuf buf) {
            return new Carrier(new FriendlyByteBuf(Unpooled.copiedBuffer(buf.readBytes(buf.readVarInt()))));
        }
    }

    private static SimpleChannel channel(String path) {
        SimpleChannel c = new SimpleChannel(ResourceLocation.fromNamespaceAndPath("encodeonce", path), () -> "1", v -> true, v -> true);
        c.registerMessage(3, Carrier.class, Carrier::encode, Carrier::decode, (m, ctx) -> {});
        return c;
    }

    private static Carrier carrier() {
        FriendlyByteBuf data = new FriendlyByteBuf(Unpooled.buffer());
        data.writeLong(0x1234_5678_9ABCL);
        return new Carrier(data);
    }

    @Test
    void aPayloadWrittenTwiceCarriesTheSameBytes() {
        SimpleChannel c = channel("twice");
        SimpleChannel.Payload p = c.wrap(carrier());
        byte[] first = p.wireBytes();
        byte[] second = p.wireBytes();
        assertArrayEquals(first, second);
        assertEquals(3, first[0]);
        assertEquals(1 + 1 + 8, first.length);
    }

    @Test
    void theReceiverOfAnUnencodedPayloadDecodesItsOwnCopy() {
        SimpleChannel c = channel("memory");
        Carrier sent = carrier();
        SimpleChannel.Payload p = c.wrap(sent);
        SimpleChannel.Payload got = c.received(p);
        Carrier message = (Carrier) got.message;
        assertNotSame(sent, message);
        assertEquals(0x1234_5678_9ABCL, message.data.readLong());
    }
}
