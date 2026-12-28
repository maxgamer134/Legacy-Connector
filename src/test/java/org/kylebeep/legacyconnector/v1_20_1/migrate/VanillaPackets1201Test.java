package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.netty.buffer.Unpooled;
import java.util.List;
import net.minecraft.network.ConnectionProtocol;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.ServerboundKeepAlivePacket;
import net.minecraft.network.protocol.game.ClientboundSetTimePacket;
import net.minecraft.network.protocol.login.ServerboundHelloPacket;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** 1.20.1 numeric vanilla packet ids (a vanilla packet carried in a mod packet) from 1.21.1's protocol codecs. */
class VanillaPackets1201Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.DEDICATED_SERVER);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test
    void idsFollowEachDirectionsRegistrationOrder() {
        ClientboundSetTimePacket time = new ClientboundSetTimePacket(1234L, 5678L, true);
        assertEquals(ConnectionProtocol.PLAY, VanillaPackets1201.protocolOf(time));
        int id = VanillaPackets1201.packetIdInt(ConnectionProtocol.PLAY, PacketFlow.CLIENTBOUND, time);
        assertTrue(id >= 0);
        assertEquals(time.type(), VanillaPackets1201.types(ConnectionProtocol.PLAY, PacketFlow.CLIENTBOUND).get(id));
        assertEquals(Integer.valueOf(id), VanillaPackets1201.packetId(ConnectionProtocol.PLAY, PacketFlow.CLIENTBOUND, time), "1.19's Integer form, same id");
        // an unknown packet: 1.20.1's int form answers -1, 1.19's Integer form null
        assertEquals(-1, VanillaPackets1201.packetIdInt(ConnectionProtocol.PLAY, PacketFlow.SERVERBOUND, time), "not a serverbound packet");
        assertEquals(null, VanillaPackets1201.packetId(ConnectionProtocol.PLAY, PacketFlow.SERVERBOUND, time), "not a serverbound packet");
        assertEquals(ConnectionProtocol.LOGIN, VanillaPackets1201.protocolOf(new ServerboundHelloPacket("a", java.util.UUID.randomUUID())));
        assertEquals(ConnectionProtocol.PLAY, VanillaPackets1201.protocolOf(new ServerboundKeepAlivePacket(1L)), "a common packet counts as play");
    }

    @Test
    void bodyRoundTripsThroughTheId() {
        ClientboundSetTimePacket time = new ClientboundSetTimePacket(1234L, 5678L, true);
        int id = VanillaPackets1201.packetId(ConnectionProtocol.PLAY, PacketFlow.CLIENTBOUND, time);
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        buf.writeInt(id);
        VanillaPackets1201.write(time, buf);
        assertEquals(4 + 8 + 8, buf.readableBytes(), "the id the mod wrote, then the body without the codec's id");
        buf.writeByte(42);
        ClientboundSetTimePacket back = assertInstanceOf(ClientboundSetTimePacket.class,
                VanillaPackets1201.createPacket(ConnectionProtocol.PLAY, PacketFlow.CLIENTBOUND, buf.readInt(), buf));
        assertEquals(1234L, back.gameTime());
        assertEquals(5678L, back.getDayTime());
        assertEquals(42, buf.readByte(), "the reader stops after the packet");
        assertEquals(1, buf.refCnt());
        assertNull(VanillaPackets1201.createPacket(ConnectionProtocol.PLAY, PacketFlow.CLIENTBOUND, 100000, buf));
    }
}
