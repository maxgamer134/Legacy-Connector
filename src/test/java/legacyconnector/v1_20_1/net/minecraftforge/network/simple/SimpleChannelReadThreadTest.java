package legacyconnector.v1_20_1.net.minecraftforge.network.simple;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.netty.buffer.Unpooled;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Queue;
import java.util.concurrent.CompletableFuture;
import legacyconnector.v1_20_1.net.minecraftforge.network.NetworkDirection;
import net.minecraft.network.ConnectionProtocol;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.junit.jupiter.api.Test;

/**
 * A message that comes over the network is read when it arrives where the mod's Forge did that (1.19.2, 1.20.1), and on the game's thread for older mods
 * (1.16.5 to 1.18.2); its handler waits for the game's thread.
 */
class SimpleChannelReadThreadTest {
    private record Msg(int value) {}

    /** What the game's thread has yet to do. */
    private final Queue<Runnable> game = new ArrayDeque<>();
    private final List<String> order = new ArrayList<>();
    private PacketFlow flow = PacketFlow.CLIENTBOUND;

    private IPayloadContext context() {
        return (IPayloadContext) java.lang.reflect.Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] {IPayloadContext.class}, (p, m, a) -> switch (m.getName()) {
            case "flow" -> flow;
            case "protocol" -> ConnectionProtocol.PLAY;
            case "disconnect" -> {
                order.add("disconnected");
                yield null;
            }
            case "enqueueWork" -> {
                game.add((Runnable) a[0]);
                yield new CompletableFuture<>();
            }
            default -> throw new UnsupportedOperationException(m.getName());
        });
    }

    private SimpleChannel channel(String path, Optional<NetworkDirection> direction) {
        return channel(path, direction, true);
    }

    private SimpleChannel channel(String path, Optional<NetworkDirection> direction, boolean onArrival) {
        SimpleChannel c = new SimpleChannel(ResourceLocation.fromNamespaceAndPath("readthread", path), () -> "1", v -> true, v -> true);
        c.registerMessage(0, Msg.class, (m, b) -> b.writeInt(m.value()), b -> {
            int value = b.readInt();
            order.add("read " + value);
            if (value < 0) throw new IllegalArgumentException("negative");
            return new Msg(value);
        }, (m, ctx) -> order.add("handled " + m.value()), direction).readOnArrival = onArrival;
        return c;
    }

    private void comes(SimpleChannel c, int value) {
        c.arrive(c.decode(new FriendlyByteBuf(Unpooled.wrappedBuffer(new byte[] {0, (byte) (value >> 24), (byte) (value >> 16), (byte) (value >> 8), (byte) value}))), context());
    }

    private void gameRuns() {
        while (!game.isEmpty()) game.remove().run();
    }

    private static final Optional<NetworkDirection> TO_CLIENT = Optional.of(NetworkDirection.PLAY_TO_CLIENT);

    @Test
    void allMessagesAreReadBeforeTheGameHandlesTheFirst() {
        for (SimpleChannel c : List.of(channel("directed", TO_CLIENT), channel("any", Optional.empty()))) {
            order.clear();
            comes(c, 1);
            comes(c, 2);
            assertEquals(List.of("read 1", "read 2"), order);
            gameRuns();
            assertEquals(List.of("read 1", "read 2", "handled 1", "handled 2"), order);
        }
    }

    @Test
    void channelsThatShareANameReadItThenToo() {
        SimpleChannel first = channel("shared", TO_CLIENT);
        channel("shared", TO_CLIENT);
        comes(first, 3);
        assertEquals(List.of("read 3", "read 3"), order);
        gameRuns();
        assertEquals(List.of("read 3", "read 3", "handled 3", "handled 3"), order);
    }

    /** A table filled by the first message's handler is asked by the decoder of the second: the answer is the one from before either was handled. */
    @Test
    void aDecoderSeesTheTablesAsTheyWereWhenTheMessageCame() {
        Map<String, String> table = new HashMap<>(Map.of("origin", "from the login"));
        List<String> found = new ArrayList<>();
        SimpleChannel c = new SimpleChannel(ResourceLocation.fromNamespaceAndPath("readthread", "table"), () -> "1", v -> true, v -> true);
        c.registerMessage(0, String.class, (m, b) -> b.writeUtf(m), b -> b.readUtf() + " " + table.get("origin"), (m, ctx) -> {
            table.put("origin", "replaced");
            found.add(m);
        }, TO_CLIENT);
        for (String name : List.of("layers", "origins")) {
            FriendlyByteBuf wire = new FriendlyByteBuf(Unpooled.buffer());
            wire.writeByte(0);
            wire.writeUtf(name);
            c.arrive(c.decode(wire), context());
        }
        gameRuns();
        assertEquals(List.of("layers from the login", "origins from the login"), found);
    }

    /** On the network thread, where the connection ends with it; nothing waits for the game. */
    @Test
    void aFailureToReadIsThrownWhereItWasRead() {
        SimpleChannel c = channel("failing", TO_CLIENT);
        assertThrows(IllegalArgumentException.class, () -> comes(c, -1));
        assertEquals(List.of("read -1"), order);
        assertEquals(0, game.size());
    }

    @Test
    void aMessageFromTheWrongSideIsNotRead() {
        SimpleChannel c = channel("wrong", TO_CLIENT);
        flow = PacketFlow.SERVERBOUND;
        assertThrows(IllegalStateException.class, () -> comes(c, 1));
        assertEquals(List.of("disconnected"), order);
        assertEquals(0, game.size());
    }

    @Test
    void anOlderModsMessageIsReadJustBeforeItsHandler() {
        for (SimpleChannel c : List.of(channel("old_directed", TO_CLIENT, false), channel("old_any", Optional.empty(), false))) {
            order.clear();
            comes(c, 1);
            comes(c, 2);
            assertEquals(List.of(), order);
            gameRuns();
            assertEquals(List.of("read 1", "handled 1", "read 2", "handled 2"), order);
        }
    }

    @Test
    void anOlderModsFailureToReadLeavesTheConnectionAlone() {
        SimpleChannel c = channel("old_failing", Optional.empty(), false);
        comes(c, -1);
        assertEquals(List.of(), order);
        assertThrows(IllegalArgumentException.class, this::gameRuns);
    }

    @Test
    void eachOfTheChannelsThatShareANameReadsWhereItsModDid() {
        SimpleChannel first = channel("mixed", TO_CLIENT);
        channel("mixed", TO_CLIENT, false);
        comes(first, 6);
        assertEquals(List.of("read 6"), order);
        gameRuns();
        assertEquals(List.of("read 6", "handled 6", "read 6", "handled 6"), order);
    }

    @Test
    void theVersionOfTheModDecides() {
        for (String v : List.of("1.13.2", "1.14.4", "1.15.2", "1.16.1", "1.16.5", "1.17.1", "1.18", "1.18.2")) assertFalse(SimpleChannel.readOnArrival(v), v);
        for (String v : List.of("1.19.2", "1.20.1")) assertTrue(SimpleChannel.readOnArrival(v), v);
    }

    @Test
    void overTheMemoryConnectionItIsReadJustBeforeItsHandler() {
        SimpleChannel c = channel("memory", TO_CLIENT);
        c.arrive(c.wrap(new Msg(4)), context());
        c.arrive(c.wrap(new Msg(5)), context());
        assertEquals(List.of(), order);
        gameRuns();
        assertEquals(List.of("read 4", "handled 4", "read 5", "handled 5"), order);
    }
}
