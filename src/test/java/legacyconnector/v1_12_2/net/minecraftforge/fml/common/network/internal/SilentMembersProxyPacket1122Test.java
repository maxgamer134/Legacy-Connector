package legacyconnector.v1_12_2.net.minecraftforge.fml.common.network.internal;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.ByteBufUtil;
import io.netty.buffer.Unpooled;
import legacyconnector.v1_12_2.net.minecraft.network.play.client.CPacketCustomPayload;
import legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketCustomPayload;
import org.junit.jupiter.api.Test;

/** A mod channel's packet as the game's own ones: whole below 1048496 bytes, else FML's head and numbered parts. */
class SilentMembersProxyPacket1122Test {
    private static SPacketCustomPayload part(Object packet) {
        return (SPacketCustomPayload) packet;
    }

    @Test
    void aSmallOneIsOnePacketEachWay() throws Exception {
        byte[] data = {1, 2, 3};
        var packet = new FMLProxyPacket(Unpooled.wrappedBuffer(data), "chan");
        var sent = packet.toS3FPackets();
        assertEquals(1, sent.size());
        assertEquals("chan", part(sent.get(0)).getChannelName());
        assertArrayEquals(data, ByteBufUtil.getBytes((ByteBuf) part(sent.get(0)).getBufferData()));
        var client = (CPacketCustomPayload) packet.toC17Packet();
        assertEquals("chan", client.getChannelName());
        assertArrayEquals(data, ByteBufUtil.getBytes((ByteBuf) client.getBufferData()));
    }

    @Test
    void aLargeOneIsSentInParts() throws Exception {
        byte[] data = new byte[1048496 + 10];
        for (int i = 0; i < data.length; i++) data[i] = (byte) (i * 31);
        var sent = new FMLProxyPacket(Unpooled.wrappedBuffer(data), "chan").toS3FPackets();
        assertEquals(3, sent.size());
        var head = part(sent.get(0)).getBufferData();
        assertEquals("FML|MP", part(sent.get(0)).getChannelName());
        assertEquals("chan", head.readString(20));
        assertEquals(2, head.readUnsignedByte());
        assertEquals(data.length, head.readInt());
        ByteBuf whole = Unpooled.buffer();
        for (int i = 1; i < 3; i++) {
            var body = part(sent.get(i)).getBufferData();
            assertEquals("FML|MP", part(sent.get(i)).getChannelName());
            assertEquals(i - 1, body.readUnsignedByte());
            whole.writeBytes((ByteBuf) body);
        }
        assertArrayEquals(data, ByteBufUtil.getBytes(whole));
    }
}
