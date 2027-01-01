package org.kylebeep.legacyconnector.core.network;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.network.Connection;
import net.minecraft.network.ConnectionProtocol;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.neoforged.neoforge.network.registration.ChannelAttributes;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** The messages of 1.7.10 and 1.12.2 mods share one channel: a player whose game lacks it is left out, and every other player is not. */
class PlayersWithoutTheLayerTest {
    @BeforeAll
    static void game() {
        GameForTests.boot();
    }

    private static Connection line() {
        Connection c = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(c);
        return c;
    }

    @Test
    void onlyThePlayerWithoutTheChannelIsLeftOut() {
        var packet = new ClientboundCustomPayloadPacket(new LegacyPayload("1.7.10", "channel", 0, new byte[0]));
        Connection without = line(), with = line();
        ChannelAttributes.getOrCreateAdHocChannels(with).add(LegacyPayload.TYPE.id());
        assertTrue(OldModPayload.leftOut(packet, without, ConnectionProtocol.PLAY));
        assertFalse(OldModPayload.leftOut(packet, with, ConnectionProtocol.PLAY));
    }

    @Test
    void itIsToldOnce() {
        Connection c = line();
        assertTrue(OldModPayload.LeftOut.tell(c, LegacyPayload.TYPE.id()));
        assertFalse(OldModPayload.LeftOut.tell(c, LegacyPayload.TYPE.id()));
        assertTrue(OldModPayload.LeftOut.tell(line(), LegacyPayload.TYPE.id()));
    }
}
