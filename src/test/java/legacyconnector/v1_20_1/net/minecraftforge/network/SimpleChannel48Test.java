package legacyconnector.v1_20_1.net.minecraftforge.network;

import static org.junit.jupiter.api.Assertions.assertEquals;

import net.minecraft.network.FriendlyByteBuf;
import org.junit.jupiter.api.Test;

class SimpleChannel48Test {
    /** Forge 48's builder gives messages their indices itself; the buffer holds the index and then the message, and buildPacket reads it back. */
    @Test
    void messagesAreNumberedAsTheyAreBuilt() {
        SimpleChannel channel = ChannelBuilder.named("test:forge48").networkProtocolVersion(3).clientAcceptedVersions(Channel.VersionTest.exact(3)).simpleChannel();
        channel.messageBuilder(Integer.class).encoder((m, b) -> b.writeInt(m)).decoder(FriendlyByteBuf::readInt).consumerMainThread((m, c) -> {}).add();
        channel.messageBuilder(String.class, NetworkDirection.PLAY_TO_SERVER).encoder((m, b) -> b.writeUtf(m)).decoder(FriendlyByteBuf::readUtf)
                .consumerNetworkThread((m, c) -> true).add();
        FriendlyByteBuf buf = channel.toBuffer("x");
        assertEquals(1, buf.readByte());
        assertEquals("x", buf.readUtf());
        assertEquals(0, channel.toBuffer(7).readByte());
        assertEquals(3, channel.getProtocolVersion());
        assertEquals("test:forge48", channel.getName().toString());
    }
}
