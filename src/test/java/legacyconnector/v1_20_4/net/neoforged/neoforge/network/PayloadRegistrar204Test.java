package legacyconnector.v1_20_4.net.neoforged.neoforge.network;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_20_4.net.neoforged.neoforge.network.event.RegisterPayloadHandlerEvent;
import legacyconnector.v1_20_4.net.neoforged.neoforge.network.handling.IConfigurationPayloadHandler;
import legacyconnector.v1_20_4.net.neoforged.neoforge.network.handling.IPlayPayloadHandler;
import legacyconnector.v1_20_4.net.neoforged.neoforge.network.registration.IPayloadRegistrar;
import net.minecraft.network.ConnectionProtocol;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamDecoder;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadHandler;
import net.neoforged.neoforge.network.registration.NetworkRegistry;
import org.junit.jupiter.api.Test;

/** NeoForge 20.4's registrar: what it registers is on the network for the same phases and directions. */
class PayloadRegistrar204Test {
    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath("registrar204", path);
    }

    private static boolean known(String path, ConnectionProtocol phase, PacketFlow flow) {
        return NetworkRegistry.getCodec(id(path), phase, flow) != null;
    }

    @Test
    void playConfigurationAndCommonPayloadsReachTheirPhases() {
        IPayloadRegistrar registrar = new RegisterPayloadHandlerEvent(new RegisterPayloadHandlersEvent()).registrar("registrar204").optional();
        StreamDecoder<FriendlyByteBuf, CustomPacketPayload> reader = buffer -> null;
        IPlayPayloadHandler<CustomPacketPayload> play = (payload, context) -> {};
        IConfigurationPayloadHandler<CustomPacketPayload> configuration = (payload, context) -> {};
        IPayloadHandler<CustomPacketPayload> common = (payload, context) -> {};
        registrar.play(id("play"), reader, play);
        registrar.configuration(id("configuration"), reader, configuration);
        registrar.configuration(id("configuration_client"), reader, sides -> sides.client(configuration));
        registrar.common(id("common"), reader, common);
        registrar.common(id("common_server"), reader, sides -> sides.server(common));

        for (PacketFlow flow : PacketFlow.values()) {
            assertTrue(known("play", ConnectionProtocol.PLAY, flow));
            assertTrue(known("configuration", ConnectionProtocol.CONFIGURATION, flow));
            assertTrue(known("common", ConnectionProtocol.PLAY, flow));
            assertTrue(known("common", ConnectionProtocol.CONFIGURATION, flow));
        }
        assertFalse(known("play", ConnectionProtocol.CONFIGURATION, PacketFlow.SERVERBOUND));
        assertFalse(known("configuration", ConnectionProtocol.PLAY, PacketFlow.SERVERBOUND));
        assertTrue(known("configuration_client", ConnectionProtocol.CONFIGURATION, PacketFlow.CLIENTBOUND));
        assertFalse(known("configuration_client", ConnectionProtocol.CONFIGURATION, PacketFlow.SERVERBOUND));
        assertTrue(known("common_server", ConnectionProtocol.PLAY, PacketFlow.SERVERBOUND));
        assertEquals(false, known("common_server", ConnectionProtocol.PLAY, PacketFlow.CLIENTBOUND));
    }
}
