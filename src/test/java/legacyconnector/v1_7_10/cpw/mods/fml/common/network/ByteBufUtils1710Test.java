package legacyconnector.v1_7_10.cpw.mods.fml.common.network;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.netty.buffer.Unpooled;
import org.junit.jupiter.api.Test;

/** FML 1.7.10 refused a number or a text longer than its length field before it wrote anything; written all the same, the other side reads garbage. */
class ByteBufUtils1710Test {
    @Test
    void whatDoesNotFitIsRefusedAndNothingIsWritten() {
        var buf = Unpooled.buffer();
        ByteBufUtils.writeVarInt(buf, 127, 1);
        assertEquals(1, buf.readableBytes());
        assertEquals("Integer is too big for 1 bytes", assertThrows(IllegalArgumentException.class, () -> ByteBufUtils.writeVarInt(buf, 128, 1)).getMessage());
        assertThrows(IllegalArgumentException.class, () -> ByteBufUtils.writeVarInt(buf, -1, 4));
        assertThrows(IllegalArgumentException.class, () -> ByteBufUtils.writeUTF8String(buf, "a".repeat(16384)));
        assertEquals(1, buf.readableBytes());
        ByteBufUtils.writeVarInt(buf, -1, 5);
        assertEquals(127, ByteBufUtils.readVarInt(buf, 1));
        assertEquals(-1, ByteBufUtils.readVarInt(buf, 5));
    }

    @Test
    void aLengthFieldHasOneToFiveBytes() {
        assertEquals("Varint length is between 1 and 5, not 6", assertThrows(IllegalArgumentException.class, () -> ByteBufUtils.readVarInt(Unpooled.buffer(), 6)).getMessage());
        assertThrows(IllegalArgumentException.class, () -> ByteBufUtils.readVarInt(Unpooled.buffer(), 0));
    }
}
