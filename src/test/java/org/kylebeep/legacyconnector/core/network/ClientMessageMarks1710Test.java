package org.kylebeep.legacyconnector.core.network;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.netty.buffer.Unpooled;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_7_10.cpw.mods.fml.common.network.FMLEventChannel;
import legacyconnector.v1_7_10.cpw.mods.fml.common.network.internal.FMLProxyPacket;
import legacyconnector.v1_7_10.cpw.mods.fml.common.network.simpleimpl.IMessage;
import legacyconnector.v1_7_10.cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import legacyconnector.v1_7_10.cpw.mods.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import legacyconnector.v1_7_10.cpw.mods.fml.relauncher.Side;
import legacyconnector.v1_7_10.net.minecraft.client.network.NetHandlerPlayClient;
import legacyconnector.v1_7_10.net.minecraft.network.play.client.C17PacketCustomPayload;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.core.AfterClick;
import org.kylebeep.legacyconnector.v1_7_10.bridge.PlayerTickOrder1710;

/** On every way a 1.7.10 mod's message leaves the client, the client's tick goes ahead of it: the server compares the ticks by that alone. */
class ClientMessageMarks1710Test {
    private static final String MARK = "1.7.10-tick-order";

    public static class Note implements IMessage {
        @Override
        public void fromBytes(io.netty.buffer.ByteBuf buf) {}

        @Override
        public void toBytes(io.netty.buffer.ByteBuf buf) {
            buf.writeByte(7);
        }
    }

    private final List<String> left = new ArrayList<>();
    private final SimpleNetworkWrapper channel = new SimpleNetworkWrapper("marks1710");

    private static String name(Object payload) {
        LegacyPayload p = (LegacyPayload) payload;
        return p.version().equals(MARK) ? "mark" : p.channel();
    }

    @BeforeEach
    void listen() {
        PlayerTickOrder1710.network();
        LegacyClientPayloads.instead = payload -> left.add(name(payload));
        channel.registerMessage((IMessageHandler<Note, IMessage>) (message, context) -> new Note(), Note.class, 3, Side.CLIENT);
        channel.registerMessage((IMessageHandler<Note, IMessage>) (message, context) -> null, Note.class, 4, Side.SERVER);
    }

    @AfterEach
    void over() {
        LegacyClientPayloads.instead = null;
    }

    /** The client's side of a connection: an answer that leaves past the one way out is seen too. */
    private IPayloadContext atClient() {
        return (IPayloadContext) Proxy.newProxyInstance(IPayloadContext.class.getClassLoader(), new Class<?>[] {IPayloadContext.class}, (proxy, method, args) -> {
            switch (method.getName()) {
                case "flow":
                    return PacketFlow.CLIENTBOUND;
                case "enqueueWork":
                    if (args[0] instanceof Runnable work) work.run();
                    return null;
                case "reply":
                    left.add("past it: " + name((CustomPacketPayload) args[0]));
                    return null;
                default:
                    return null;
            }
        });
    }

    @Test
    void aMessage() {
        channel.sendToServer(new Note());
        assertEquals(List.of("mark", "marks1710"), left);
    }

    @Test
    void aMessageWrappedAsAPacket() {
        NetHandlerPlayClient.INSTANCE.addToSendQueue(channel.getPacketFrom(new Note()));
        assertEquals(List.of("mark", "marks1710"), left);
    }

    @Test
    void theAnswerOfAHandler() {
        LegacyNetwork.receive(new LegacyPayload("1.7.10", "marks1710", 3, new byte[0]), atClient());
        assertEquals(List.of("mark", "marks1710"), left);
    }

    @Test
    void packetsOfAChannelAndTheGamesOwnPayloadPacket() {
        FMLProxyPacket packet = new FMLProxyPacket(Unpooled.wrappedBuffer(new byte[] {1, 2}), "marksfml1710");
        new FMLEventChannel("marksfml1710").sendToServer(packet);
        NetHandlerPlayClient.INSTANCE.addToSendQueue(packet);
        NetHandlerPlayClient.INSTANCE.addToSendQueue(new C17PacketCustomPayload("marksfml1710", new byte[] {1, 2}));
        assertEquals(List.of("mark", "marksfml1710", "mark", "marksfml1710", "mark", "marksfml1710"), left);
    }

    /** Held back by a click, the two still leave together. */
    @Test
    void fromAClick() {
        AfterClick.click(true, () -> {
            channel.sendToServer(new Note());
            assertEquals(List.of(), left);
        });
        assertEquals(List.of("mark", "marks1710"), left);
    }

    private static int since(Connection connection) throws ReflectiveOperationException {
        var servers = PlayerTickOrder1710.class.getDeclaredField("SERVERS");
        servers.setAccessible(true);
        Object server = ((Map<?, ?>) servers.get(null)).get(connection);
        var since = server.getClass().getDeclaredMethod("since");
        since.setAccessible(true);
        return (int) since.invoke(server);
    }

    /** What the server does not take leaves the count of the next message as it is. */
    @Test
    void messagesTheServerRefusesOrDoesNotKnow() throws ReflectiveOperationException {
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        IPayloadContext atServer = (IPayloadContext) Proxy.newProxyInstance(IPayloadContext.class.getClassLoader(), new Class<?>[] {IPayloadContext.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "flow" -> PacketFlow.SERVERBOUND;
                    case "connection" -> connection;
                    case "enqueueWork" -> {
                        if (args[0] instanceof Runnable work) work.run();
                        yield null;
                    }
                    default -> null;
                });
        LegacyPayload[] refused = {new LegacyPayload("1.7.10", "marks1710", 4, new byte[LegacyNetwork.SERVER_BOUND + 1]),
                new LegacyPayload("1.7.10", "nobody1710", 4, new byte[0]), new LegacyPayload("none", "marks1710", 4, new byte[0])};
        int tick = 40;
        for (LegacyPayload message : refused) {
            LegacyNetwork.receive(new LegacyPayload(MARK, "", ++tick, new byte[0]), atServer);
            LegacyNetwork.receive(message, atServer);
            assertEquals(tick, since(connection));
        }
    }

    @Test
    void otherFamiliesHaveNone() {
        LegacyClientPayloads.send(new LegacyPayload("1.12.2", "other", 0, new byte[0]));
        assertEquals(List.of("other"), left);
    }
}
