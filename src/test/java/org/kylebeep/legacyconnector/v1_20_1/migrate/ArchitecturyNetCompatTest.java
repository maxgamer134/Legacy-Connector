package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;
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

        LegacyPayload p = ArchitecturyNetCompat.carrier(Identifier.fromNamespaceAndPath("m", "attacker_data"), buf);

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
}
