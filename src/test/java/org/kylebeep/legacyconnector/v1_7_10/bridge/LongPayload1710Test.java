package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.netty.buffer.Unpooled;
import legacyconnector.v1_7_10.net.minecraft.network.PacketBuffer;
import legacyconnector.v1_7_10.net.minecraft.network.play.server.S3FPacketCustomPayload;
import org.junit.jupiter.api.Test;

/** Forge 1.7.10's S3FPacketCustomPayload: up to 2,097,050 bytes, the length as two bytes and a third where it needs one. */
class LongPayload1710Test {
    @Test
    void aLongMessageComesBackWhole() throws Exception {
        for (int length : new int[] {0, 5, 32767, 32768, 70000, 2097050}) {
            byte[] data = new byte[length];
            for (int i = 0; i < length; i++) data[i] = (byte) (i * 31);
            var buf = new PacketBuffer(Unpooled.buffer());
            new S3FPacketCustomPayload("chan", data).writePacketData(buf);
            assertEquals(1 + 4 + (length > 32767 ? 3 : 2) + length, buf.readableBytes());
            var read = new S3FPacketCustomPayload();
            read.readPacketData(buf);
            assertEquals("chan", read.func_149169_c());
            assertArrayEquals(data, read.func_149168_d());
        }
    }

    @Test
    void oneByteMoreIsRefused() {
        assertThrows(IllegalArgumentException.class, () -> new S3FPacketCustomPayload("chan", new byte[2097051]));
    }
}
