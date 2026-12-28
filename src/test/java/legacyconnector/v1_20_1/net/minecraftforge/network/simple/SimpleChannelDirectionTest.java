package legacyconnector.v1_20_1.net.minecraftforge.network.simple;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.netty.buffer.Unpooled;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import legacyconnector.v1_20_1.net.minecraftforge.network.NetworkDirection;
import legacyconnector.v1_20_1.net.minecraftforge.network.NetworkEvent;
import net.minecraft.network.ConnectionProtocol;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.junit.jupiter.api.Test;

/** A message registered with a direction arrives in that one only (Forge 1.15.2 to 1.20.1, {@code NetworkHooks.validatePacketDirection}). */
class SimpleChannelDirectionTest {
    record Msg(int value) {}

    private final List<String> disconnects = new ArrayList<>();
    private final List<Integer> handled = new ArrayList<>();
    private int decoded;

    private IPayloadContext context(PacketFlow flow, ConnectionProtocol protocol) {
        return (IPayloadContext) java.lang.reflect.Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] {IPayloadContext.class}, (p, m, a) -> switch (m.getName()) {
            case "flow" -> flow;
            case "protocol" -> protocol;
            case "disconnect" -> {
                disconnects.add(((net.minecraft.network.chat.Component) a[0]).getString());
                yield null;
            }
            case "toString" -> "context";
            default -> throw new UnsupportedOperationException(m.getName());
        });
    }

    private static SimpleChannel channel(String path) {
        return new SimpleChannel(Identifier.fromNamespaceAndPath("direction", path), () -> "1", v -> true, v -> true);
    }

    private Msg read(FriendlyByteBuf buf) {
        decoded++;
        return new Msg(buf.readInt());
    }

    private SimpleChannel registered(String path, Optional<NetworkDirection> direction) {
        SimpleChannel c = channel(path);
        c.registerMessage(4, Msg.class, (m, b) -> b.writeInt(m.value()), this::read, (m, ctx) -> handled.add(m.value()), direction);
        return c;
    }

    private SimpleChannel built(String path, NetworkDirection direction) {
        SimpleChannel c = channel(path);
        var builder = direction == null ? c.messageBuilder(Msg.class, 4) : c.messageBuilder(Msg.class, 4, direction);
        builder.encoder((m, b) -> b.writeInt(m.value())).decoder(this::read).consumerMainThread((Msg m, java.util.function.Supplier<NetworkEvent.Context> ctx) -> {
            handled.add(m.value());
        }).add();
        return c;
    }

    /** Over the network (decoded from bytes) and over the integrated server's memory connection (the sender's payload object). */
    private void arrives(SimpleChannel c, PacketFlow flow, ConnectionProtocol protocol) {
        int before = handled.size();
        c.handle(c.decode(new FriendlyByteBuf(Unpooled.wrappedBuffer(c.wrap(new Msg(77)).wireBytes()))), context(flow, protocol));
        c.handle(c.wrap(new Msg(78)), context(flow, protocol));
        assertEquals(List.of(77, 78), handled.subList(before, handled.size()));
        assertTrue(disconnects.isEmpty());
    }

    private void refused(SimpleChannel c, PacketFlow flow, ConnectionProtocol protocol) {
        int decodedBefore = decoded, handledBefore = handled.size();
        assertThrows(IllegalStateException.class,
                () -> c.handle(c.decode(new FriendlyByteBuf(Unpooled.wrappedBuffer(new byte[] {4, 0, 0, 0, 1}))), context(flow, protocol)));
        assertThrows(IllegalStateException.class, () -> c.handle(c.wrap(new Msg(5)), context(flow, protocol)));
        assertEquals(decodedBefore, decoded, "refused before the mod's decoder runs");
        assertEquals(handledBefore, handled.size());
        assertEquals(2, disconnects.size());
        disconnects.clear();
    }

    private static final ConnectionProtocol PLAY = ConnectionProtocol.PLAY, LOGIN = ConnectionProtocol.CONFIGURATION;

    @Test
    void aMessageArrivesInItsOwnDirectionOnly() {
        for (SimpleChannel c : List.of(registered("reg_client", Optional.of(NetworkDirection.PLAY_TO_CLIENT)), built("build_client", NetworkDirection.PLAY_TO_CLIENT))) {
            arrives(c, PacketFlow.CLIENTBOUND, PLAY);
            refused(c, PacketFlow.SERVERBOUND, PLAY);
            refused(c, PacketFlow.CLIENTBOUND, LOGIN);
        }
        for (SimpleChannel c : List.of(registered("reg_server", Optional.of(NetworkDirection.PLAY_TO_SERVER)), built("build_server", NetworkDirection.PLAY_TO_SERVER))) {
            arrives(c, PacketFlow.SERVERBOUND, PLAY);
            refused(c, PacketFlow.CLIENTBOUND, PLAY);
        }
    }

    @Test
    void aMessageWithoutADirectionArrivesInAny() {
        for (SimpleChannel c : List.of(registered("reg_any", Optional.empty()), registered("reg_null", null), built("build_any", null))) {
            for (PacketFlow flow : PacketFlow.values()) for (ConnectionProtocol p : List.of(PLAY, LOGIN)) arrives(c, flow, p);
        }
    }

    @Test
    void loginMessagesAndTheirAnswersKeepTheirDirections() {
        SimpleChannel sync = built("login_sync", NetworkDirection.LOGIN_TO_CLIENT);
        SimpleChannel answer = built("login_answer", NetworkDirection.LOGIN_TO_SERVER);
        FriendlyByteBuf wire = new FriendlyByteBuf(Unpooled.wrappedBuffer(new byte[] {4, 0, 0, 0, 9}));
        sync.receiveLogin(new FriendlyByteBuf(wire.duplicate()), 0, context(PacketFlow.CLIENTBOUND, LOGIN));
        answer.receiveLogin(new FriendlyByteBuf(wire.duplicate()), 0, context(PacketFlow.SERVERBOUND, LOGIN));
        assertEquals(List.of(9, 9), handled);
        assertThrows(IllegalStateException.class, () -> sync.receiveLogin(new FriendlyByteBuf(wire.duplicate()), 0, context(PacketFlow.SERVERBOUND, LOGIN)));
        assertEquals(List.of(9, 9), handled);
        assertEquals(1, disconnects.size());
    }

    @Test
    void channelsThatShareANameCheckTheDirectionToo() {
        SimpleChannel first = registered("shared", Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        registered("shared", Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        byte[] wire = {4, 0, 0, 0, 3};
        first.handle(first.decode(new FriendlyByteBuf(Unpooled.wrappedBuffer(wire))), context(PacketFlow.CLIENTBOUND, PLAY));
        assertEquals(List.of(3, 3), handled);
        assertThrows(IllegalStateException.class,
                () -> first.handle(first.decode(new FriendlyByteBuf(Unpooled.wrappedBuffer(wire))), context(PacketFlow.SERVERBOUND, PLAY)));
        assertEquals(List.of(3, 3), handled);
    }
}
