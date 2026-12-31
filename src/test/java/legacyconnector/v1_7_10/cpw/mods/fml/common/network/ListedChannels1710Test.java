package legacyconnector.v1_7_10.cpw.mods.fml.common.network;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_7_10.cpw.mods.fml.relauncher.Side;
import legacyconnector.v1_7_10.net.minecraftforge.common.network.ForgeMessage;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** FML's list holds a pipeline for Forge's own channels, message channels and event channels (NetworkRegistry.newChannel makes each). */
class ListedChannels1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @Test
    void everyListedChannelHasAPipeline() {
        NetworkRegistry.INSTANCE.newSimpleChannel("listed1710s");
        NetworkRegistry.INSTANCE.newEventDrivenChannel("listed1710e");
        for (String name : new String[] {"FML", "FORGE", "listed1710s", "listed1710e"}) {
            for (Side side : Side.values()) {
                assertTrue(NetworkRegistry.INSTANCE.hasChannel(name, side), name);
                var channel = NetworkRegistry.INSTANCE.getChannel(name, side);
                assertNotNull(channel, name);
                assertSame(channel, NetworkRegistry.INSTANCE.getChannel(name, side), name);
            }
        }
        assertFalse(NetworkRegistry.INSTANCE.hasChannel("unlisted1710", Side.SERVER));
        assertNull(NetworkRegistry.INSTANCE.getChannel("unlisted1710", Side.SERVER));
    }

    @Test
    void aDimensionRegistrationWrittenIntoForgesChannelSucceeds() {
        var channel = NetworkRegistry.INSTANCE.getChannel("FORGE", Side.SERVER);
        assertNotNull(channel);
        channel.attr(FMLOutboundHandler.FML_MESSAGETARGET).set(FMLOutboundHandler.OutboundTarget.PLAYER);
        var written = channel.writeAndFlush(new ForgeMessage.DimensionRegisterMessage(7, 0));
        assertTrue(written.isSuccess());
        assertNull(channel.readOutbound());
    }
}
