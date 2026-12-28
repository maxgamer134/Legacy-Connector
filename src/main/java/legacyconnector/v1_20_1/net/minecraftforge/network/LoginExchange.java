package legacyconnector.v1_20_1.net.minecraftforge.network;

import io.netty.buffer.Unpooled;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.IntFunction;
import net.minecraft.network.Connection;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.configuration.ServerConfigurationPacketListener;
import net.minecraft.resources.Identifier;
import net.minecraft.server.network.ConfigurationTask;
import net.neoforged.neoforge.network.configuration.ICustomConfigurationTask;
import net.neoforged.neoforge.network.event.RegisterConfigurationTasksEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * The login payloads of legacy channels (Forge 36-47): a {@code SimpleChannel}'s login messages and what {@code GatherLoginPayloadsEvent} listeners add.
 * Forge sent each as a login query whose transaction id was its index ({@code fml:loginwrapper}: index, channel, bytes); the client's answer came back
 * under the same index, a message decoded from it got that index ({@code loginIndex}), and the server's handshake ended only when every index it waited
 * for had been acknowledged ({@code HandshakeHandler.handleIndexedMessage}, reached through {@code indexFirst} or the client's {@code C2SAcknowledge} on
 * {@code fml:handshake}). NeoForge 1.21.1 has no login queries; the configuration phase took their role. This class is Forge's login wrapper there: one
 * configuration task per connection sends every payload wrapped with its index and finishes once every answer it waits for has come.
 */
public final class LoginExchange {
    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger("LegacyConnector");
    public static final CustomPacketPayload.Type<Wrapped> TYPE = new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath("legacyconnector", "login_wrapper"));
    static final ConfigurationTask.Type TASK = new ConfigurationTask.Type("legacyconnector:legacy_login_payloads");
    /** Forge's own handshake channel; a message with discriminator 99 on it is the client's {@code C2SAcknowledge}. */
    static final Identifier FML_HANDSHAKE = Identifier.fromNamespaceAndPath("fml", "handshake");
    static final int C2S_ACKNOWLEDGE = 99;
    /**
     * How long the server waits for the answers, in server ticks: Forge's handshake had no limit of its own; the login listener's tick ended the whole
     * login after 600 ticks with vanilla's {@link #SLOW_LOGIN} (checked in the Forge 47.4.0 jars: {@code HandshakeHandler.tickServer},
     * {@code ServerLoginPacketListenerImpl.tick}). 1.21.1's configuration phase has no such count, so the exchange keeps one.
     */
    static final int TIMEOUT_TICKS = 600;
    /** The reason Forge's server disconnected a client whose login took longer than that ("Took too long to log in"). */
    static final String SLOW_LOGIN = "multiplayer.disconnect.slow_login";
    /** The timeouts waiting for their tick: {@link #serverTick} counts them down. */
    private static final List<Pending> PENDING = new ArrayList<>();

    private static final class Pending {
        int ticksLeft;
        final Runnable run;

        Pending(int ticks, Runnable run) {
            this.ticksLeft = ticks;
            this.run = run;
        }
    }

    /** An executor that runs a task after {@code ticks} server ticks (counted by {@link #serverTick}). */
    static java.util.concurrent.Executor afterTicks(int ticks) {
        return r -> {
            synchronized (PENDING) {
                PENDING.add(new Pending(ticks, r));
            }
        };
    }

    /** Called by the runtime at the end of every server tick. */
    public static void serverTick() {
        List<Runnable> due = null;
        synchronized (PENDING) {
            if (PENDING.isEmpty()) return;
            for (java.util.Iterator<Pending> it = PENDING.iterator(); it.hasNext(); ) {
                Pending p = it.next();
                if (--p.ticksLeft > 0) continue;
                it.remove();
                if (due == null) due = new ArrayList<>();
                due.add(p.run);
            }
        }
        if (due != null) due.forEach(Runnable::run);
    }

    /** One payload a channel sends while a client connects; {@code encode} gets the payload's index first (the {@code loginIndex} setter runs there). */
    public record Outgoing(Identifier channel, String context, boolean needsResponse, IntFunction<byte[]> encode) {}

    /** A channel with login payloads, asked in channel creation order (Forge asked its network instances in registration order). */
    public interface Source {
        boolean active();

        List<Outgoing> payloads(boolean isLocal);
    }

    /** A channel's handling of a wrapped payload: the payload's bytes in the channel's wire format and the index it travelled with. */
    public interface Receiver {
        void receive(FriendlyByteBuf data, int index, IPayloadContext context);
    }

    private static final List<Source> SOURCES = new ArrayList<>();
    private static final Map<Identifier, Receiver> RECEIVERS = new ConcurrentHashMap<>();
    private static final Map<Connection, Exchange> EXCHANGES = Collections.synchronizedMap(new java.util.WeakHashMap<>());
    private static volatile boolean registered;

    private LoginExchange() {
    }

    public static void source(Source source) {
        synchronized (SOURCES) {
            SOURCES.add(source);
        }
    }

    /** The channel that handles wrapped payloads of {@code name}; the first one of a name (the one NeoForge registers) keeps it. */
    public static void receiver(Identifier name, Receiver receiver) {
        RECEIVERS.putIfAbsent(name, receiver);
    }

    /** One wrapped payload: Forge's {@code fml:loginwrapper} (the index was the query's transaction id). */
    public record Wrapped(int index, Identifier channel, byte[] data) implements CustomPacketPayload {
        static final StreamCodec<FriendlyByteBuf, Wrapped> CODEC = StreamCodec.of((buf, w) -> {
            buf.writeVarInt(w.index);
            buf.writeResourceLocation(w.channel);
            buf.writeBytes(w.data);
        }, buf -> {
            int index = buf.readVarInt();
            Identifier channel = buf.readResourceLocation();
            byte[] data = new byte[buf.readableBytes()];
            buf.readBytes(data);
            return new Wrapped(index, channel, data);
        });

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /**
     * Called by the runtime on {@link RegisterPayloadHandlersEvent}, after the channels: the wrapper is registered (an optional configuration channel) only
     * when a channel has login payloads, so a join through a proxy or from a client without legacy mods sees no extra channel otherwise.
     */
    public static void register(RegisterPayloadHandlersEvent event) {
        if (registered || !anyActive()) return;
        registered = true;
        event.registrar("1").optional().configurationBidirectional(TYPE, Wrapped.CODEC, LoginExchange::handle);
    }

    static boolean anyActive() {
        synchronized (SOURCES) {
            for (Source s : SOURCES) if (s.active()) return true;
        }
        return false;
    }

    /** Called by the runtime on {@link RegisterConfigurationTasksEvent} (once per connecting client). */
    public static void registerTask(RegisterConfigurationTasksEvent event) {
        ServerConfigurationPacketListener listener = event.getListener();
        // a client without the wrapper (no legacy mods) gets nothing, as Forge skipped channels a client did not have
        if (registered && listener.hasChannel(TYPE)) event.register(new Task(listener));
    }

    /** The payloads of one connection in Forge's order, each with its index. */
    static List<Wrapped> collect(boolean isLocal, java.util.function.Predicate<Identifier> clientHas, Set<Integer> awaited) {
        List<Source> sources;
        synchronized (SOURCES) {
            sources = new ArrayList<>(SOURCES);
        }
        List<Wrapped> out = new ArrayList<>();
        int index = 0;
        for (Source s : sources) {
            if (!s.active()) continue;
            for (Outgoing o : s.payloads(isLocal)) {
                if (!clientHas.test(o.channel())) {
                    LOG.debug("Login payload {} on channel {} was not sent: the client has no such channel", o.context(), o.channel());
                    continue;
                }
                int i = index;
                byte[] data;
                try {
                    data = o.encode().apply(i);
                } catch (RuntimeException | LinkageError e) {
                    // one mod's payload that cannot be written leaves the others (and the login) going, as an absent channel does
                    LOG.warn("Login payload {} on channel {} was not sent: writing it failed: {}", o.context(), o.channel(), e.toString());
                    continue;
                }
                index++;
                out.add(new Wrapped(i, o.channel(), data));
                if (o.needsResponse()) awaited.add(i);
            }
        }
        return out;
    }

    /** A wrapped payload received on either side: handed to its channel; on the server Forge's acknowledgement ends the wait for its index. */
    static void handle(Wrapped payload, IPayloadContext context) {
        if (FML_HANDSHAKE.equals(payload.channel())) {
            if (context.flow().isServerbound() && payload.data().length > 0 && (payload.data()[0] & 0xFF) == C2S_ACKNOWLEDGE) {
                acknowledge(context.connection(), payload.index());
            } else {
                LOG.debug("Handshake message {} with index {} ignored", payload.data().length > 0 ? payload.data()[0] & 0xFF : -1, payload.index());
            }
            return;
        }
        Receiver receiver = RECEIVERS.get(payload.channel());
        if (receiver == null) {
            // Forge's login wrapper dropped a payload for a channel it did not know, without an answer
            LOG.debug("Login payload with index {} for unknown channel {} dropped", payload.index(), payload.channel());
            return;
        }
        receiver.receive(new FriendlyByteBuf(Unpooled.wrappedBuffer(payload.data())), payload.index(), context);
    }

    /** Sends {@code buffer} on {@code channel} as the answer to the login payload {@code index} (Forge replied under the same transaction id). */
    public static void reply(IPayloadContext context, int index, Identifier channel, FriendlyByteBuf buffer) {
        byte[] data = new byte[buffer.readableBytes()];
        buffer.getBytes(buffer.readerIndex(), data);
        reply(context, index, channel, data);
    }

    public static void reply(IPayloadContext context, int index, Identifier channel, byte[] data) {
        context.reply(new Wrapped(index, channel, data));
    }

    /** {@code HandshakeHandler.handleIndexedMessage}: the answer with this index has come. Nothing on the client, as Forge's client had no pending list. */
    public static void acknowledge(Connection connection, int index) {
        Exchange e = connection == null ? null : EXCHANGES.get(connection);
        if (e == null) return;
        e.acknowledge(index);
    }

    /** The indices the server still waits for on this connection (empty when it waits for none). */
    static Set<Integer> awaiting(Connection connection) {
        Exchange e = EXCHANGES.get(connection);
        if (e == null) return Set.of();
        synchronized (e) {
            return Set.copyOf(e.awaited);
        }
    }

    /** One connection's login payloads on the server: what was sent, and the answers still awaited. */
    static final class Exchange {
        final Connection connection;
        final Runnable finish;
        final java.util.function.Consumer<net.minecraft.network.chat.Component> disconnect;
        final Set<Integer> awaited = new TreeSet<>();
        final Map<Integer, String> names = new java.util.HashMap<>();
        private boolean sent;
        private boolean finished;

        Exchange(Connection connection, Runnable finish, java.util.function.Consumer<net.minecraft.network.chat.Component> disconnect) {
            this.connection = connection;
            this.finish = finish;
            this.disconnect = disconnect;
        }

        synchronized void acknowledge(int index) {
            if (!awaited.remove(index)) LOG.debug("Unexpected login answer index {}", index);
            finishIfDone();
        }

        synchronized void allSent() {
            sent = true;
            finishIfDone();
        }

        /** The answers did not all come in time: the client is disconnected the way Forge's login was ended, and the task does not finish. */
        synchronized void timeOut() {
            if (finished) return;
            List<String> missing = new ArrayList<>();
            for (int i : awaited) missing.add(i + " (" + names.get(i) + ")");
            LOG.warn("The client did not answer login payloads {} within {} ticks: disconnecting it ({}), as Forge's login did", missing, TIMEOUT_TICKS, SLOW_LOGIN);
            awaited.clear();
            finished = true;
            EXCHANGES.remove(connection, this);
            disconnect.accept(net.minecraft.network.chat.Component.translatable(SLOW_LOGIN));
        }

        synchronized void abort() {
            awaited.clear();
            sent = true;
            finishIfDone();
        }

        private void finishIfDone() {
            if (finished || !sent || !awaited.isEmpty()) return;
            finished = true;
            EXCHANGES.remove(connection, this);
            finish.run();
        }
    }

    /**
     * Sends one connection's payloads and waits for the answers: {@code finish} runs once every awaited index is acknowledged (at once when none is);
     * when {@code timeout} runs the check after the wait and an answer is still missing, {@code disconnect} gets the reason instead.
     */
    static Exchange begin(Connection connection, boolean isLocal, java.util.function.Predicate<Identifier> clientHas,
            java.util.function.Consumer<CustomPacketPayload> sender, Runnable finish, java.util.concurrent.Executor timeout,
            java.util.function.Consumer<net.minecraft.network.chat.Component> disconnect) {
        Exchange exchange = new Exchange(connection, finish, disconnect);
        EXCHANGES.put(connection, exchange);
        try {
            Set<Integer> awaited = new TreeSet<>();
            List<Wrapped> payloads = collect(isLocal, clientHas, awaited);
            synchronized (exchange) {
                exchange.awaited.addAll(awaited);
                for (Wrapped w : payloads) exchange.names.put(w.index(), w.channel().toString());
            }
            for (Wrapped w : payloads) sender.accept(w);
            exchange.allSent();
            if (!awaiting(connection).isEmpty()) timeout.execute(exchange::timeOut);
        } catch (RuntimeException | LinkageError e) {
            LOG.warn("Login payloads could not be sent: {}", e.toString());
            exchange.abort();
        }
        return exchange;
    }

    private static final class Task implements ICustomConfigurationTask {
        private final ServerConfigurationPacketListener listener;

        Task(ServerConfigurationPacketListener listener) {
            this.listener = listener;
        }

        @Override
        public void run(java.util.function.Consumer<CustomPacketPayload> sender) {
            Connection connection = listener.getConnection();
            begin(connection, connection.isMemoryConnection(), id -> net.neoforged.neoforge.network.registration.NetworkRegistry.hasChannel(connection, null, ChannelIds.payloadId(id)),
                    sender, () -> listener.finishCurrentTask(TASK), afterTicks(TIMEOUT_TICKS), reason -> {
                        // the listener sends the reason to the client before closing, as Forge's login listener did
                        if (listener instanceof net.minecraft.server.network.ServerCommonPacketListenerImpl common) common.disconnect(reason);
                        else connection.disconnect(reason);
                    });
        }

        @Override
        public ConfigurationTask.Type type() {
            return TASK;
        }
    }

    static {
        // timeouts of logins into the closed world
        org.kylebeep.legacyconnector.core.WorldStateReset.onServerStopped(() -> {
            synchronized (PENDING) {
                PENDING.clear();
            }
        });
    }
}
