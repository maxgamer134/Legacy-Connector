package legacyconnector.v1_20_1.net.minecraftforge.network;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.netty.buffer.Unpooled;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;
import legacyconnector.v1_20_1.net.minecraftforge.network.event.EventNetworkChannel;
import legacyconnector.v1_20_1.net.minecraftforge.network.simple.SimpleChannel;
import net.minecraft.network.Connection;
import net.minecraft.network.ConnectionProtocol;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.junit.jupiter.api.Test;

/**
 * Forge's login wrapper in the configuration phase: payloads travel with their index, answers come back under it, and the server's handshake ends only
 * when every payload it waits for has been acknowledged (Forge 36/47 {@code tickServer}: done when {@code sentMessages} is empty).
 */
class LoginExchange1201Test {
    private static final Identifier HANDSHAKE = Identifier.fromNamespaceAndPath("fml", "handshake");

    /** A login message with an index field the channel sets (Forge's IntSupplier). */
    public static final class Sync implements java.util.function.IntSupplier {
        int loginIndex = -1;
        final int value;

        Sync(int value) {
            this.value = value;
        }

        @Override
        public int getAsInt() {
            return loginIndex;
        }
    }

    public static final class Ack {
    }

    /** A payload context of one connection and direction that records replies. */
    static IPayloadContext context(Connection connection, PacketFlow flow, List<CustomPacketPayload> replies) {
        return (IPayloadContext) java.lang.reflect.Proxy.newProxyInstance(IPayloadContext.class.getClassLoader(), new Class<?>[] {IPayloadContext.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "connection" -> connection;
                    case "flow" -> flow;
                    case "protocol" -> ConnectionProtocol.CONFIGURATION;
                    case "reply" -> {
                        replies.add((CustomPacketPayload) args[0]);
                        yield null;
                    }
                    case "player" -> null;
                    case "toString" -> "test context";
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == args[0];
                    default -> throw new UnsupportedOperationException(method.getName());
                });
    }

    private static boolean ours(Identifier id, String namespace) {
        return id.getNamespace().equals(namespace);
    }

    @Test
    void theServerWaitsForEveryAnswerItAskedFor() {
        String ns = "lcexchange_wait";
        List<Sync> made = new ArrayList<>();
        SimpleChannel ch = new SimpleChannel(Identifier.fromNamespaceAndPath(ns, "simple"), () -> "1", v -> true, v -> true);
        ch.messageBuilder(Sync.class, 3)
                .encoder((m, b) -> b.writeInt(m.value))
                .decoder(b -> new Sync(b.readInt()))
                .loginIndex(Sync::getAsInt, (m, i) -> m.loginIndex = i)
                .buildLoginPacketList(isLocal -> {
                    made.clear();
                    made.add(new Sync(1));
                    made.add(new Sync(2));
                    return List.of(org.apache.commons.lang3.tuple.Pair.of("a", made.get(0)), org.apache.commons.lang3.tuple.Pair.of("b", made.get(1)));
                })
                .consumerNetworkThread(HandshakeHandler.indexFirst((handler, msg, ctx) -> {}))
                .add();
        EventNetworkChannel ev = new EventNetworkChannel(Identifier.fromNamespaceAndPath(ns, "event"));
        ev.<NetworkEvent.GatherLoginPayloadsEvent>addGatherListener(e -> {
            e.add(new FriendlyByteBuf(Unpooled.wrappedBuffer(new byte[] {7})), Identifier.fromNamespaceAndPath(ns, "event"), "asks");
            e.add(new FriendlyByteBuf(Unpooled.wrappedBuffer(new byte[] {8})), Identifier.fromNamespaceAndPath(ns, "event"), "tells", false);
        });

        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        List<CustomPacketPayload> sent = new ArrayList<>();
        int[] finished = {0};
        List<Runnable> timeouts = new ArrayList<>();
        List<net.minecraft.network.chat.Component> reasons = new ArrayList<>();
        LoginExchange.begin(connection, false, id -> ours(id, ns), sent::add, () -> finished[0]++, timeouts::add, reasons::add);

        assertEquals(4, sent.size());
        LoginExchange.Wrapped first = (LoginExchange.Wrapped) sent.get(0);
        assertEquals(0, first.index());
        assertEquals(Identifier.fromNamespaceAndPath(ns, "simple"), first.channel());
        assertArrayEquals(new byte[] {3, 0, 0, 0, 1}, first.data(), "Forge's wire format: message index, then the mod's encoding");
        assertEquals(0, made.get(0).loginIndex, "the server's copy gets its index before it is encoded");
        assertEquals(1, made.get(1).loginIndex);
        assertEquals(3, ((LoginExchange.Wrapped) sent.get(3)).index());
        assertEquals(Set.of(0, 1, 2), LoginExchange.awaiting(connection), "a payload added with needsResponse=false is not waited for");
        assertEquals(0, finished[0]);
        assertEquals(1, timeouts.size());

        List<CustomPacketPayload> replies = new ArrayList<>();
        IPayloadContext fromClient = context(connection, PacketFlow.SERVERBOUND, replies);
        // the client's answer to message 1, decoded with that index; its consumer (indexFirst) acknowledges it
        LoginExchange.handle(new LoginExchange.Wrapped(1, Identifier.fromNamespaceAndPath(ns, "simple"), new byte[] {3, 0, 0, 0, 9}), fromClient);
        // a raw channel's answer: Forge's C2SAcknowledge on the handshake channel
        LoginExchange.handle(new LoginExchange.Wrapped(0, HANDSHAKE, new byte[] {99}), fromClient);
        assertEquals(Set.of(2), LoginExchange.awaiting(connection));
        assertEquals(0, finished[0]);
        LoginExchange.handle(new LoginExchange.Wrapped(2, HANDSHAKE, new byte[] {99}), fromClient);
        assertEquals(1, finished[0], "the task ends with the last answer");
        LoginExchange.handle(new LoginExchange.Wrapped(2, HANDSHAKE, new byte[] {99}), fromClient);
        timeouts.get(0).run();
        assertEquals(1, finished[0], "once");
    }

    @Test
    void anAnswerGoesBackUnderItsPayloadsIndex() {
        String ns = "lcexchange_answer";
        List<Integer> seen = new ArrayList<>();
        EventNetworkChannel ev = new EventNetworkChannel(Identifier.fromNamespaceAndPath(ns, "raw"));
        ev.<NetworkEvent.LoginPayloadEvent>addListener(e -> {
            seen.add(e.getLoginIndex());
            seen.add((int) e.getPayload().readByte());
            e.getSource().get().getPacketDispatcher().sendPacket(HANDSHAKE, new FriendlyByteBuf(Unpooled.wrappedBuffer(new byte[] {99})));
        });
        SimpleChannel ch = new SimpleChannel(Identifier.fromNamespaceAndPath(ns, "simple"), () -> "1", v -> true, v -> true);
        ch.messageBuilder(Sync.class, 0).encoder((m, b) -> b.writeInt(m.value)).decoder(b -> new Sync(b.readInt()))
                .loginIndex(Sync::getAsInt, (m, i) -> m.loginIndex = i)
                .consumerNetworkThread((Sync m, Supplier<NetworkEvent.Context> c) -> {
                    seen.add(m.loginIndex);
                    ch.reply(new Ack(), c.get());
                }).add();
        ch.messageBuilder(Ack.class, 1).encoder((m, b) -> {}).decoder(b -> new Ack()).consumerNetworkThread((Ack m, Supplier<NetworkEvent.Context> c) -> {}).add();

        List<CustomPacketPayload> replies = new ArrayList<>();
        IPayloadContext fromServer = context(new Connection(PacketFlow.CLIENTBOUND), PacketFlow.CLIENTBOUND, replies);
        LoginExchange.handle(new LoginExchange.Wrapped(5, Identifier.fromNamespaceAndPath(ns, "raw"), new byte[] {42}), fromServer);
        LoginExchange.handle(new LoginExchange.Wrapped(6, Identifier.fromNamespaceAndPath(ns, "simple"), new byte[] {0, 0, 0, 0, 3}), fromServer);

        assertEquals(List.of(5, 42, 6), seen);
        assertEquals(2, replies.size());
        LoginExchange.Wrapped ack = (LoginExchange.Wrapped) replies.get(0);
        assertEquals(5, ack.index());
        assertEquals(HANDSHAKE, ack.channel());
        assertArrayEquals(new byte[] {99}, ack.data());
        LoginExchange.Wrapped reply = (LoginExchange.Wrapped) replies.get(1);
        assertEquals(6, reply.index());
        assertEquals(Identifier.fromNamespaceAndPath(ns, "simple"), reply.channel());
        assertArrayEquals(new byte[] {1}, reply.data());
    }

    @Test
    void anUnansweredPayloadDisconnectsTheClientAfterTheTimeout() {
        String ns = "lcexchange_timeout";
        EventNetworkChannel ev = new EventNetworkChannel(Identifier.fromNamespaceAndPath(ns, "raw"));
        ev.<NetworkEvent.GatherLoginPayloadsEvent>addGatherListener(e -> e.add(new FriendlyByteBuf(Unpooled.buffer()), Identifier.fromNamespaceAndPath(ns, "raw"), "x"));
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        int[] finished = {0};
        List<Runnable> timeouts = new ArrayList<>();
        List<net.minecraft.network.chat.Component> reasons = new ArrayList<>();
        LoginExchange.begin(connection, false, id -> ours(id, ns), p -> {}, () -> finished[0]++, timeouts::add, reasons::add);
        assertEquals(0, finished[0]);
        timeouts.get(0).run();
        // Forge's login ended there: the client is disconnected with vanilla's slow-login reason, the task does not finish
        assertEquals(0, finished[0]);
        assertEquals(1, reasons.size());
        assertEquals("multiplayer.disconnect.slow_login",
                ((net.minecraft.network.chat.contents.TranslatableContents) reasons.get(0).getContents()).getKey());
        assertTrue(LoginExchange.awaiting(connection).isEmpty());
        // an answer after that changes nothing
        timeouts.get(0).run();
        assertEquals(1, reasons.size());
    }

    @Test
    void theTimeoutCountsServerTicks() {
        int[] ran = {0};
        LoginExchange.afterTicks(3).execute(() -> ran[0]++);
        LoginExchange.serverTick();
        LoginExchange.serverTick();
        assertEquals(0, ran[0]);
        LoginExchange.serverTick();
        assertEquals(1, ran[0]);
        LoginExchange.serverTick();
        assertEquals(1, ran[0]);
        assertEquals(600, LoginExchange.TIMEOUT_TICKS, "vanilla's login timeout, which ended Forge's handshake");
    }

    @Test
    void nothingToWaitForFinishesAtOnce() {
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        int[] finished = {0};
        List<Runnable> timeouts = new ArrayList<>();
        List<net.minecraft.network.chat.Component> reasons = new ArrayList<>();
        LoginExchange.begin(connection, false, id -> false, p -> {}, () -> finished[0]++, timeouts::add, reasons::add);
        assertEquals(1, finished[0]);
        assertTrue(timeouts.isEmpty());
    }

    @Test
    void aPayloadThatCannotBeWrittenLeavesTheOthersAndTheLogin() {
        // a mod's payload whose writer fails (here a linkage error, as a call to an inaccessible member throws) is left out; the other payloads go
        // out and the login goes on, instead of the configuration task never finishing
        String ns = "lcexchange_broken";
        Identifier bad = Identifier.fromNamespaceAndPath(ns, "bad");
        Identifier good = Identifier.fromNamespaceAndPath(ns, "good");
        LoginExchange.source(new LoginExchange.Source() {
            @Override
            public boolean active() {
                return true;
            }

            @Override
            public List<LoginExchange.Outgoing> payloads(boolean isLocal) {
                return List.of(new LoginExchange.Outgoing(bad, "bad", true, i -> {
                    throw new IllegalAccessError("cannot write");
                }), new LoginExchange.Outgoing(good, "good", false, i -> new byte[] {7}));
            }
        });
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        int[] finished = {0};
        List<CustomPacketPayload> sent = new ArrayList<>();
        List<Runnable> timeouts = new ArrayList<>();
        List<net.minecraft.network.chat.Component> reasons = new ArrayList<>();
        LoginExchange.begin(connection, false, id -> ours(id, ns), sent::add, () -> finished[0]++, timeouts::add, reasons::add);
        assertEquals(1, sent.size());
        assertEquals(good, ((LoginExchange.Wrapped) sent.get(0)).channel());
        assertEquals(1, finished[0]);
        assertTrue(LoginExchange.awaiting(connection).isEmpty());
    }
}
