package legacyconnector.v1_20_1.net.minecraftforge.network;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.netty.buffer.Unpooled;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_20_1.net.minecraftforge.event.network.ChannelRegistrationChangeEvent;
import net.minecraft.network.Connection;
import net.minecraft.network.ConnectionProtocol;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.common.extensions.ICommonPacketListener;
import net.neoforged.neoforge.network.connection.ConnectionType;
import org.apache.commons.lang3.tuple.Pair;
import org.junit.jupiter.api.Test;

/** Forge's {@code NetworkHooks.getConnectionData}: what the OTHER side announced; nothing while it has not, or when it is no modded game. */
class ConnectionData1201Test {
    private static final ResourceLocation CHANNEL = ResourceLocation.parse("theirs:main");

    private static Connection connection(PacketFlow receives) {
        Connection c = new Connection(receives);
        new EmbeddedChannel(c);
        return c;
    }

    @Test
    void nothingIsKnownOfASideThatAnnouncedNothing() {
        assertNull(NetworkHooks.getConnectionData(connection(PacketFlow.SERVERBOUND)));
    }

    @Test
    void theServerKnowsTheClientsModsAndChannels() {
        Connection c = connection(PacketFlow.SERVERBOUND);
        List<CustomPacketPayload> replies = new ArrayList<>();
        ConnectionExchange.handle(new ConnectionExchange.Announced(Map.of("theirs", Pair.of("", "")), Map.of(CHANNEL, "3")),
                LoginExchange1201Test.context(c, PacketFlow.SERVERBOUND, replies), () -> null);
        ConnectionData data = NetworkHooks.getConnectionData(c);
        assertEquals(List.of("theirs"), data.getModList());
        assertEquals(Pair.of("", ""), data.getModData().get("theirs"));
        assertEquals(Map.of(CHANNEL, "3"), data.getChannels());
        assertTrue(replies.isEmpty());
    }

    @Test
    void theClientKnowsTheServersModsAndAnswersWithItsOwn() {
        Connection c = connection(PacketFlow.CLIENTBOUND);
        List<CustomPacketPayload> replies = new ArrayList<>();
        ConnectionExchange.Announced own = new ConnectionExchange.Announced(Map.of("mine", Pair.of("", "")), Map.of());
        ConnectionExchange.handle(new ConnectionExchange.Announced(Map.of("theirs", Pair.of("Their Mod", "1.2")), Map.of(CHANNEL, "3")),
                LoginExchange1201Test.context(c, PacketFlow.CLIENTBOUND, replies), () -> own);
        assertEquals(List.of(own), replies);
        assertEquals(Pair.of("Their Mod", "1.2"), NetworkHooks.getConnectionData(c).getModData().get("theirs"));
    }

    @Test
    void modsAreToldTheChannelsOfTheOtherSide() {
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.start();
        Connection c = connection(PacketFlow.SERVERBOUND);
        List<ChannelRegistrationChangeEvent> told = new ArrayList<>();
        java.util.function.Consumer<ChannelRegistrationChangeEvent> listener = told::add;
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(ChannelRegistrationChangeEvent.class, listener);
        ResourceLocation theirs = ResourceLocation.parse("lcjoin:theirs"), unknown = ResourceLocation.parse("lcjoin:ours_alone");
        List<ResourceLocation> onChannel = new ArrayList<>();
        for (ResourceLocation name : List.of(theirs, unknown)) {
            var channel = new legacyconnector.v1_20_1.net.minecraftforge.network.event.EventNetworkChannel(name);
            java.util.function.Consumer<NetworkEvent.ChannelRegistrationChangeEvent> seen = e -> {
                assertEquals(NetworkEvent.RegistrationChangeType.REGISTER, e.getRegistrationChangeType());
                assertEquals(c, e.getSource().get().getNetworkManager());
                onChannel.add(name);
            };
            channel.addListener(seen);
        }
        try {
            var context = LoginExchange1201Test.context(c, PacketFlow.SERVERBOUND, new ArrayList<>());
            ConnectionExchange.handle(new ConnectionExchange.Announced(Map.of(), Map.of(CHANNEL, "3", theirs, "1")), context, () -> null);
            assertEquals(List.of(), told, "nothing before the player has joined");
            ConnectionExchange.joined(c, context);
        } finally {
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.unregister(listener);
        }
        assertEquals(1, told.size());
        assertEquals(ChannelRegistrationChangeEvent.Type.REGISTER, told.get(0).getType());
        assertEquals(java.util.Set.of(CHANNEL, theirs), told.get(0).getChannels());
        assertEquals(c, told.get(0).getSource());
        assertEquals(List.of(theirs), onChannel);
    }

    @Test
    void itTravels() {
        ConnectionExchange.Announced sent = new ConnectionExchange.Announced(Map.of("a", Pair.of("A mod with a name of its own".repeat(20), "1.0"), "b", Pair.of("", "")),
                Map.of(CHANNEL, "", ResourceLocation.parse("theirs:other"), "v2"));
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        ConnectionExchange.Announced.CODEC.encode(buf, sent);
        assertEquals(sent, ConnectionExchange.Announced.CODEC.decode(buf));
        assertEquals(0, buf.readableBytes());
    }

    @Test
    void ourOwnChannelsAreAnnouncedWithTheirVersion() {
        ResourceLocation simple = ResourceLocation.parse("lcannounce:simple"), event = ResourceLocation.parse("lcannounce:event");
        new legacyconnector.v1_20_1.net.minecraftforge.network.simple.SimpleChannel(simple, () -> "7", v -> true, v -> true);
        new legacyconnector.v1_20_1.net.minecraftforge.network.event.EventNetworkChannel(event, () -> "8");
        Map<ResourceLocation, String> channels = ConnectionExchange.channels();
        assertEquals("7", channels.get(simple));
        assertEquals("8", channels.get(event));
    }

    private static Connection playing(ConnectionType type, ConnectionProtocol phase) throws ReflectiveOperationException {
        Connection c = connection(PacketFlow.SERVERBOUND);
        Object listener = java.lang.reflect.Proxy.newProxyInstance(ICommonPacketListener.class.getClassLoader(), new Class<?>[] {ICommonPacketListener.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getConnectionType" -> type;
                    case "protocol" -> phase;
                    default -> throw new UnsupportedOperationException(method.getName());
                });
        java.lang.reflect.Field f = Connection.class.getDeclaredField("packetListener");
        f.setAccessible(true);
        f.set(c, listener);
        return c;
    }

    @Test
    void aGameWithoutMods() throws Exception {
        assertTrue(NetworkHooks.isVanillaConnection(playing(ConnectionType.OTHER, ConnectionProtocol.PLAY)));
        assertFalse(NetworkHooks.isVanillaConnection(playing(ConnectionType.NEOFORGE, ConnectionProtocol.PLAY)));
        assertFalse(NetworkHooks.isVanillaConnection(playing(ConnectionType.OTHER, ConnectionProtocol.CONFIGURATION)), "not told yet");
    }
}
