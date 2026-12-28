package legacyconnector.v1_20_1.net.minecraftforge.network;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_20_1.net.minecraftforge.network.event.EventNetworkChannel;
import legacyconnector.v1_20_1.net.minecraftforge.network.simple.SimpleChannel;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.NetworkRegistry;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyRawPayload;

/** Channels named without a namespace, with a blank version or with a name that is taken: NeoForge's own registration takes or refuses them. */
class ChannelIds1201Test {
    private static Identifier id(String s) {
        return Identifier.parse(s);
    }

    private static boolean known(Identifier payload) {
        return NetworkRegistry.getCodec(payload, net.minecraft.network.ConnectionProtocol.PLAY, net.minecraft.network.protocol.PacketFlow.SERVERBOUND) != null;
    }

    @Test
    void aChannelWithoutANamespaceIsRegisteredUnderAnIdOfTheLayer() {
        SimpleChannel simple = new SimpleChannel(id("nonamespace-simple"), () -> "1", v -> true, v -> true);
        EventNetworkChannel event = new EventNetworkChannel(id("nonamespace/event"), () -> " ");
        SimpleChannel.registerAll(new RegisterPayloadHandlersEvent());
        EventNetworkChannel.registerAll(new RegisterPayloadHandlersEvent());

        assertTrue(known(id("legacyconnector:mc_nonamespace-simple")));
        assertTrue(known(id("legacyconnector:mc_nonamespace/event")), "a blank version is no reason to refuse the channel");
        assertEquals(id("minecraft:nonamespace-simple"), simple.getName());
        assertEquals(id("minecraft:nonamespace/event"), event.getName());
        for (Identifier name : new Identifier[] {simple.getName(), event.getName()}) {
            CustomPacketPayload payload = RawChannels.fromWire(name, new byte[] {0, 1});
            assertEquals(ChannelIds.payloadId(name), payload.type().id());
            assertEquals(name, LegacyRawPayload.idOf(payload), "packet.getIdentifier() answers the mod's name");
        }
    }

    @Test
    void otherNamesStayAsTheyAre() {
        assertEquals(id("mymod:main"), ChannelIds.payloadId(id("mymod:main")));
    }

    @Test
    void aRefusedChannelLeavesTheOthersAlone() {
        Identifier taken = id("channelids:taken");
        NetworkRegistry.register(new CustomPacketPayload.Type<>(taken), LegacyRawPayload.CODEC, (p, c) -> {},
                java.util.List.of(net.minecraft.network.ConnectionProtocol.PLAY), java.util.Optional.empty(), "1", true);
        new EventNetworkChannel(taken);
        new EventNetworkChannel(id("channelids:after"));
        EventNetworkChannel.registerAll(new RegisterPayloadHandlersEvent());

        assertTrue(ChannelIds.refused(taken));
        assertFalse(ChannelIds.refused(id("channelids:after")));
        assertTrue(known(id("channelids:after")));
        assertInstanceOf(LegacyRawPayload.class, ((net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket)
                RawChannels.build(NetworkDirection.PLAY_TO_SERVER, new net.minecraft.network.FriendlyByteBuf(io.netty.buffer.Unpooled.buffer()), 0, taken).getThis()).payload());
    }
}
