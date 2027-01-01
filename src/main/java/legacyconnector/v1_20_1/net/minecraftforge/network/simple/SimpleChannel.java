package legacyconnector.v1_20_1.net.minecraftforge.network.simple;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import legacyconnector.v1_20_1.net.minecraftforge.network.ChannelIds;
import legacyconnector.v1_20_1.net.minecraftforge.network.NetworkDirection;
import legacyconnector.v1_20_1.net.minecraftforge.network.NetworkEvent;
import legacyconnector.v1_20_1.net.minecraftforge.network.LoginExchange;
import legacyconnector.v1_20_1.net.minecraftforge.network.PacketDistributor;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.kylebeep.legacyconnector.core.network.PacketFailures;

/**
 * Forge 1.20.1's {@code SimpleChannel} over NeoForge 1.21.1's payload system. A channel is one payload type (its id from the channel's name: {@link ChannelIds}); a message is
 * the message index plus whatever the mod's own encoder writes, so the mod's {@code encode}/{@code decode} methods work unchanged. The payload types are
 * registered when NeoForge fires {@link RegisterPayloadHandlersEvent} ({@link #registerAll}); messages may be added to a channel until then and after.
 */
public class SimpleChannel {
    private static final List<SimpleChannel> CHANNELS = new ArrayList<>();

    private final ResourceLocation name;
    private final String version;
    private final CustomPacketPayload.Type<Payload> type;
    private final Map<Integer, IndexedMessageCodec.MessageHandler<?>> byIndex = new ConcurrentHashMap<>();
    private final Map<Class<?>, IndexedMessageCodec.MessageHandler<?>> byClass = new ConcurrentHashMap<>();

    /** Forge's constructor from a network instance ({@code Optional.map(SimpleChannel::new)} after {@code NetworkRegistry.findTarget}). */
    public SimpleChannel(legacyconnector.v1_20_1.net.minecraftforge.network.NetworkInstance instance) {
        this(instance.getChannelName(), instance.networkProtocolVersion(), instance.clientAcceptedVersions(), instance.serverAcceptedVersions());
    }

    public SimpleChannel(ResourceLocation name, Supplier<String> version, Predicate<String> clientAccepts, Predicate<String> serverAccepts) {
        this.name = name;
        this.version = version.get();
        this.type = new CustomPacketPayload.Type<>(ChannelIds.payloadId(name));
        ChannelIds.created(name);
        // NetworkDirection.buildPacket: a buffer the mod filled itself (or with encodeMessage) is the packet's data as it stands, its first byte the message
        // index; the number beside it in the pair is the login index, no part of the data
        legacyconnector.v1_20_1.net.minecraftforge.network.RawChannels.register(name, (data, index) -> {
            byte[] bytes = new byte[data.readableBytes()];
            data.getBytes(data.readerIndex(), bytes);
            return ofWire(bytes);
        });
        // new ClientboundCustomPayloadPacket(name, buffer): Forge's wire format, the message index first
        legacyconnector.v1_20_1.net.minecraftforge.network.RawChannels.registerWire(name, this::ofWire);
        LoginExchange.receiver(name, this::receiveLogin);
        LoginExchange.source(new LoginExchange.Source() {
            @Override
            public boolean active() {
                return !loginMessages.isEmpty();
            }

            @Override
            public List<LoginExchange.Outgoing> payloads(boolean isLocal) {
                return loginPayloads(isLocal);
            }
        });
        synchronized (CHANNELS) {
            CHANNELS.add(this);
            for (SimpleChannel c : CHANNELS) if (c.name.equals(name)) c.siblings = null;
        }
    }

    /** What {@link #siblings()} found; null after a channel of this name was created. Every packet asks. */
    private volatile List<SimpleChannel> siblings;

    /** For {@link LibraryChannel}: a channel that carries nothing of its own and is announced nowhere. */
    SimpleChannel(ResourceLocation name) {
        this.name = name;
        this.version = "";
        this.type = new CustomPacketPayload.Type<>(name);
    }

    /**
     * The channels of one name, in creation order. Forge kept one {@code NetworkInstance} per name and a second {@code SimpleChannel} built on it (a library
     * shaded into another mod, relocated, asking {@code NetworkRegistry.findTarget} first: GeckoLib 3 in Ars Nouveau) listened on the same channel with its
     * own message indices; every packet reached every such channel, and each decoded the indices it knew. NeoForge takes one payload type per name, so
     * the first channel registers it and a packet goes to all of them ({@link #handle}).
     */
    private List<SimpleChannel> siblings() {
        List<SimpleChannel> known = siblings;
        if (known != null) return known;
        List<SimpleChannel> out = new ArrayList<>();
        synchronized (CHANNELS) {
            for (SimpleChannel c : CHANNELS) if (c.name.equals(name)) out.add(c);
            return siblings = List.copyOf(out);
        }
    }

    /** Adds every channel's name and version to {@code out}. */
    public static void versions(java.util.Map<ResourceLocation, String> out) {
        synchronized (CHANNELS) {
            for (SimpleChannel c : CHANNELS) out.putIfAbsent(c.name, c.version == null ? "" : c.version);
        }
    }

    /** The first channel created under this name, or null: {@code NetworkRegistry.findTarget}. */
    public static SimpleChannel existing(ResourceLocation name) {
        synchronized (CHANNELS) {
            for (SimpleChannel c : CHANNELS) if (c.name.equals(name)) return c;
        }
        return null;
    }

    /** The protocol version the channel was created with. */
    public String version() {
        return version;
    }

    public ResourceLocation getName() {
        return name;
    }

    private static final org.kylebeep.legacyconnector.core.network.PeerNames UNKNOWN_LOGIN = new org.kylebeep.legacyconnector.core.network.PeerNames();

    // ---- login messages ---------------------------------------------------------------------------------------------------

    /**
     * A message type Forge sent while the client logged in ({@code markAsLoginPacket} / {@code buildLoginPacketList}): the server built the messages with
     * the generator and the client's consumer (usually {@code HandshakeHandler.indexFirst}) answered them. NeoForge 1.21.1 has no login-phase custom
     * messages; the configuration phase is its counterpart, where {@link LoginExchange} sends them with their indices ({@link #loginPayloads}).
     * {@code needsResponse} is false for a type built with {@code noResponse()}: the server does not wait for an answer to it.
     */
    record LoginMessage(IndexedMessageCodec.MessageHandler<?> handler, Function<Boolean, ? extends List<?>> generator, boolean needsResponse) {}

    private final List<LoginMessage> loginMessages = new java.util.concurrent.CopyOnWriteArrayList<>();
    /** The {@code loginIndex} getters of the message types that have one ({@link #encodeMessage} answers it). */
    private final Map<IndexedMessageCodec.MessageHandler<?>, Function<Object, Integer>> loginIndexGetters = new ConcurrentHashMap<>();
    /** The {@code loginIndex} setters of the message types that have one: a decoded login message (or answer) gets the index it travelled with. */
    private final Map<IndexedMessageCodec.MessageHandler<?>, BiConsumer<Object, Integer>> loginIndexSetters = new ConcurrentHashMap<>();

    void addLoginMessage(IndexedMessageCodec.MessageHandler<?> handler, Function<Boolean, ? extends List<?>> generator, boolean needsResponse) {
        loginMessages.add(new LoginMessage(handler, generator, needsResponse));
    }

    @SuppressWarnings("unchecked")
    void addLoginIndexGetter(IndexedMessageCodec.MessageHandler<?> handler, Function<?, Integer> getter) {
        loginIndexGetters.put(handler, (Function<Object, Integer>) getter);
    }

    @SuppressWarnings("unchecked")
    void addLoginIndexSetter(IndexedMessageCodec.MessageHandler<?> handler, BiConsumer<?, Integer> setter) {
        loginIndexSetters.put(handler, (BiConsumer<Object, Integer>) setter);
    }

    /**
     * The login messages of one connection in Forge's order (message types by registration, each type's generated list in order). The index the exchange
     * gives a message is set with its {@code loginIndex} setter before it is encoded, as Forge's server copy got it.
     */
    List<LoginExchange.Outgoing> loginPayloads(boolean isLocal) {
        List<LoginExchange.Outgoing> out = new ArrayList<>();
        for (LoginMessage m : loginMessages) {
            List<?> generated = m.generator().apply(isLocal);
            if (generated == null) continue;
            for (Object o : generated) {
                Object message = loginMessageOf(o);
                if (message == null) continue;
                String context = o instanceof org.apache.commons.lang3.tuple.Pair<?, ?> p ? String.valueOf(p.getLeft())
                        : o instanceof com.mojang.datafixers.util.Pair<?, ?> p ? String.valueOf(p.getFirst()) : message.getClass().getName();
                IndexedMessageCodec.MessageHandler<?> handler = m.handler();
                out.add(new LoginExchange.Outgoing(name, context, m.needsResponse(), index -> {
                    BiConsumer<Object, Integer> setter = loginIndexSetters.get(handler);
                    if (setter != null) setter.accept(message, index);
                    return new Payload(handler, message).wireBytes();
                }));
            }
        }
        return out;
    }

    /** An element of a login packet list: Forge's {@code Pair<String, MSG>} (Apache Commons; DataFixerUpper's in some builds) or the message itself. */
    static Object loginMessageOf(Object element) {
        if (element instanceof org.apache.commons.lang3.tuple.Pair<?, ?> p) return p.getRight();
        if (element instanceof com.mojang.datafixers.util.Pair<?, ?> p) return p.getSecond();
        return element;
    }

    /**
     * A login message (or the answer to one) {@link LoginExchange} carried to this channel: decoded by every channel of the name that knows its index, given
     * the index it travelled with, and handled with a context that answers under that index.
     */
    void receiveLogin(FriendlyByteBuf buf, int loginIndex, IPayloadContext ctx) {
        int index = buf.readUnsignedByte();
        boolean known = false;
        for (SimpleChannel c : siblings()) {
            IndexedMessageCodec.MessageHandler<?> h = c.byIndex.get(index);
            if (h == null) continue;
            known = true;
            NetworkEvent.Context context = new NetworkEvent.Context(ctx, loginIndex);
            h.checkDirection(context);
            Object message = c.read(h, new FriendlyByteBuf(buf.duplicate()));
            BiConsumer<Object, Integer> setter = c.loginIndexSetters.get(h);
            if (setter != null) setter.accept(message, loginIndex);
            String direction = ctx.flow().isServerbound() ? "serverbound" : "clientbound";
            c.logFlightTrace("login-payload-received", message, direction);
            try {
                h.handle(message, context);
            } catch (RuntimeException | Error e) {
                c.failed(PacketFailures.Step.HANDLE, h, e);
                throw e;
            }
        }
        if (!known && UNKNOWN_LOGIN.first(name + " " + index)) org.slf4j.LoggerFactory.getLogger("LegacyConnector").warn("Login message with unknown index {} on channel {} dropped", index, name);
    }

    // ---- registration with NeoForge ---------------------------------------------------------------------------------------

    /** The payload of every message of the channel. */
    public final class Payload implements CustomPacketPayload, legacyconnector.v1_20_1.net.minecraftforge.network.RawChannels.WireBytes {
        final IndexedMessageCodec.MessageHandler<?> handler;
        final Object message;
        /** A message the mod encoded itself ({@code buildPacket}): index and bytes are written as they are. */
        final byte[] raw;
        final int rawIndex;
        /**
         * The message as {@code send} encoded it (without the index), or null: Forge 1.20.1 encoded a message once when it was sent and the receiver
         * always decoded its own copy, even in single player. A message that writes a buffer it holds ({@code writeBytes} drains the source) gave the
         * second encoder of the same message an empty buffer, and a message handed across a memory connection unencoded reached the client with the
         * buffer the encoder had drained (a machine screen whose open packet carries the machine's position did not open).
         */
        final byte[] sent;

        /** The registries of the packet buffer a message was left undecoded from ({@link #decode}), or null. */
        net.minecraft.core.RegistryAccess registries;

        /** The packet buffer kept alive for the handler, or null. */
        volatile io.netty.buffer.ByteBuf heldBuffer;

        Payload(IndexedMessageCodec.MessageHandler<?> handler, Object message) {
            this(handler, message, null);
        }

        Payload(IndexedMessageCodec.MessageHandler<?> handler, Object message, byte[] sent) {
            this.handler = handler;
            this.message = message;
            this.raw = null;
            this.rawIndex = 0;
            this.sent = sent;
        }

        Payload(int index, byte[] raw) {
            this.handler = null;
            this.message = null;
            this.raw = raw;
            this.rawIndex = index;
            this.sent = null;
        }

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return type;
        }

        @Override
        public ResourceLocation channel() {
            return name;
        }

        /** The bytes Forge's packet held: the message index, then the encoded message. */
        @Override
        public byte[] wireBytes() {
            FriendlyByteBuf buf = new FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
            try {
                if (raw != null) {
                    buf.writeByte(rawIndex);
                    buf.writeBytes(raw);
                } else {
                    buf.writeByte(handler.index);
                    if (sent != null) buf.writeBytes(sent);
                    else write(handler, message, buf);
                }
                byte[] out = new byte[buf.readableBytes()];
                buf.readBytes(out);
                return out;
            } finally {
                buf.release();
            }
        }
    }

    /** Called by the runtime on {@link RegisterPayloadHandlersEvent}: registers every channel created so far. */
    public static void registerAll(RegisterPayloadHandlersEvent event) {
        for (SimpleChannel c : toRegister()) ChannelIds.register(c.name, () -> c.register(event));
    }

    /**
     * The channels to register: the first of each name. Two copies of one library (a jar of its own and a copy shaded into another mod) each create
     * the library's channel; NeoForge refuses a payload type registered twice, and that refusal fails the whole network setup. The later copy's
     * channel is left out (its messages travel through the first one's type) and logged.
     */
    static List<SimpleChannel> toRegister() {
        List<SimpleChannel> channels;
        synchronized (CHANNELS) {
            channels = new ArrayList<>(CHANNELS);
        }
        List<SimpleChannel> out = new ArrayList<>();
        java.util.Set<ResourceLocation> names = new java.util.HashSet<>();
        for (SimpleChannel c : channels) {
            if (names.add(c.name)) out.add(c);
            else org.slf4j.LoggerFactory.getLogger("LegacyConnector").warn("Network channel {} was created twice (two copies of one library?); only the first is registered", c.name);
        }
        return out;
    }

    private boolean registered;

    private void register(RegisterPayloadHandlersEvent event) {
        if (registered) return;
        registered = true;
        // a second channel of the same name (see siblings): the first one's payload type carries its messages too
        List<SimpleChannel> siblings = siblings();
        if (siblings.get(0) != this) return;
        StreamCodec<FriendlyByteBuf, Payload> codec = StreamCodec.of(this::encode, this::decode);
        // A channel with login messages (markAsLoginPacket / buildLoginPacketList, on it or a sibling; added by then: NeoForge fires this event after the
        // setup events) is also registered for the configuration phase, where its login exchange happens (LoginExchange), as Forge sent them during login.
        // Every other channel stays play-only, so a join through a proxy or from a client without the mod sees no extra configuration-phase channel.
        var registrar = event.registrar(ChannelIds.version(version)).optional();
        if (siblings.stream().allMatch(c -> c.loginMessages.isEmpty())) registrar.playBidirectional(type, codec, this::handle);
        else registrar.commonBidirectional(type, codec, this::handle);
    }

    private void encode(FriendlyByteBuf buf, Payload payload) {
        if (payload.raw != null) {
            buf.writeByte(payload.rawIndex);
            buf.writeBytes(payload.raw);
            return;
        }
        buf.writeByte(payload.handler.index);
        if (payload.sent != null) buf.writeBytes(payload.sent);
        else write(payload.handler, payload.message, buf);
    }

    Payload decode(FriendlyByteBuf buf) {
        int index = buf.readByte() & 0xFF;
        // several channels share the name: the message stays bytes until each of them decodes it with its own index table (handle)
        if (siblings().size() > 1) {
            byte[] bytes = new byte[buf.readableBytes()];
            buf.readBytes(bytes);
            return new Payload(index, bytes);
        }
        IndexedMessageCodec.MessageHandler<?> h = byIndex.get(index);
        if (h == null) throw unknown(index);
        // a message with a direction stays bytes until the direction it came in is known (handle): Forge checked it before the mod's decoder ran
        if (h.direction != null) {
            byte[] bytes = new byte[buf.readableBytes()];
            buf.readBytes(bytes);
            Payload waiting = new Payload(h, null, bytes);
            if (buf instanceof net.minecraft.network.RegistryFriendlyByteBuf registry) waiting.registries = registry.registryAccess();
            return waiting;
        }
        // Forge decoded on the network thread with the buffer retained and released it after the handler: a decoder may keep the buffer and retain() it
        // later (SpectreLib's config sync does). NeoForge releases the buffer when this decode returns, so it is held until the handler is done.
        FriendlyByteBuf view = PacketBufferLifetime.payloadView(buf);
        boolean held = PacketBufferLifetime.hold(view);
        Payload payload;
        try {
            payload = new Payload(h, h.decode(view));
        } catch (RuntimeException | Error e) {
            failed(PacketFailures.Step.READ, h, e);
            PacketBufferLifetime.release(view, held);
            throw e;
        }
        PacketBufferLifetime.reportLeftover(view, String.valueOf(name), payload.message);
        logFlightTrace("decoded", payload.message, "inbound");
        payload.heldBuffer = held ? view : null;
        return payload;
    }

    void handle(Payload payload, IPayloadContext ctx) {
        org.kylebeep.legacyconnector.core.network.ReceiverTasks.run(() -> handleNow(payload, ctx));
    }

    private void handleNow(Payload payload, IPayloadContext ctx) {
        if (payload.handler == null && payload.raw != null) {
            handleShared(payload, ctx);
            return;
        }
        NetworkEvent.Context context = new NetworkEvent.Context(ctx);
        payload.handler.checkDirection(context);
        if (payload.sent != null) {
            // not decoded yet: the sender's own payload (a memory connection), or a message whose direction had to be known first
            payload = received(payload);
        }
        String direction = ctx.flow().isServerbound() ? "serverbound" : "clientbound";
        logFlightTrace("payload-received", payload.message, direction);
        try {
            payload.handler.handle(payload.message, context);
        } catch (RuntimeException | Error e) {
            failed(PacketFailures.Step.HANDLE, payload.handler, e);
            throw e;
        } finally {
            PacketBufferLifetime.release(payload.heldBuffer, payload.heldBuffer != null);
        }
        logFlightTrace("message-consumer-dispatched", payload.message, direction);
    }

    /** A packet of a name several channels share: each channel that knows the index decodes its own copy and handles it, as Forge's listeners did. */
    private void handleShared(Payload payload, IPayloadContext ctx) {
        boolean known = false;
        for (SimpleChannel c : siblings()) {
            IndexedMessageCodec.MessageHandler<?> h = c.byIndex.get(payload.rawIndex);
            if (h == null) continue;
            known = true;
            h.checkDirection(new NetworkEvent.Context(ctx));
            FriendlyByteBuf buf = new FriendlyByteBuf(io.netty.buffer.Unpooled.wrappedBuffer(payload.raw));
            c.handle(c.new Payload(h, c.read(h, buf)), ctx);
        }
        if (!known) throw unknown(payload.rawIndex);
    }

    private void logFlightTrace(String stage, Object message, String direction) {
        legacyconnector.v1_20_1.compat.PalladiumFlightDebugCompat.traceNetwork(stage, name, message, direction);
        if (!NET_TRACE.isEmpty() && message != null && (NET_TRACE.contains("*") || NET_TRACE.contains(name.getNamespace()))) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/NetTrace").info("{} {} {} {} thread={}", stage, name, direction, message.getClass().getName(),
                    Thread.currentThread().getName());
        }
    }

    public static boolean netTraceOn() {
        return !NET_TRACE.isEmpty();
    }

    /** {@code -Dlegacyconnector.netTrace=ns1,ns2} (or {@code *}): logs each send, receipt and handling of these channels' messages with the thread. */
    static final java.util.Set<String> NET_TRACE = java.util.Set.of(java.util.Objects.requireNonNullElse(org.kylebeep.legacyconnector.core.flags.Flags.NET_TRACE.get(), "").split(",")).stream()
            .filter(x -> !x.isBlank()).collect(java.util.stream.Collectors.toUnmodifiableSet());

    // ---- Forge's API --------------------------------------------------------------------------------------------------------

    public <MSG> IndexedMessageCodec.MessageHandler<MSG> registerMessage(int index, Class<MSG> messageType, BiConsumer<MSG, FriendlyByteBuf> encoder,
            Function<FriendlyByteBuf, MSG> decoder, BiConsumer<MSG, Supplier<NetworkEvent.Context>> consumer) {
        return registerMessage(index, messageType, encoder, decoder, consumer, Optional.empty());
    }

    public <MSG> IndexedMessageCodec.MessageHandler<MSG> registerMessage(int index, Class<MSG> messageType, BiConsumer<MSG, FriendlyByteBuf> encoder,
            Function<FriendlyByteBuf, MSG> decoder, BiConsumer<MSG, Supplier<NetworkEvent.Context>> consumer, Optional<NetworkDirection> direction) {
        logFlightTrace("message-registered-index-" + index, messageType, "registry");
        IndexedMessageCodec.MessageHandler<MSG> h = new IndexedMessageCodec.MessageHandler<>(index, messageType, encoder, decoder, consumer,
                direction == null ? null : direction.orElse(null));
        byIndex.put(index, h);
        byClass.put(messageType, h);
        return h;
    }

    public <MSG> MessageBuilder<MSG> messageBuilder(Class<MSG> type, int id) {
        return new MessageBuilder<>(this, type, id);
    }

    public <MSG> MessageBuilder<MSG> messageBuilder(Class<MSG> type, int id, NetworkDirection direction) {
        MessageBuilder<MSG> builder = new MessageBuilder<>(this, type, id);
        builder.direction = direction;
        return builder;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    Payload wrap(Object msg) {
        IndexedMessageCodec.MessageHandler<?> h = byClass.get(msg.getClass());
        if (h == null) throw new IllegalArgumentException("Message " + msg.getClass().getName() + " is not registered on channel " + name);
        // encoded once, now, as Forge's send did (see Payload.sent)
        FriendlyByteBuf buf = new FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
        try {
            write(h, msg, buf);
            byte[] bytes = new byte[buf.readableBytes()];
            buf.readBytes(bytes);
            return new Payload(h, msg, bytes);
        } finally {
            buf.release();
        }
    }

    /** The payload of a whole packet's bytes, Forge's message index first; a packet without any byte has no message. */
    private Payload ofWire(byte[] wire) {
        return wire.length == 0 ? null : new Payload(wire[0] & 0xFF, java.util.Arrays.copyOfRange(wire, 1, wire.length));
    }

    /** The message a receiver decodes from what {@link #wrap} encoded. */
    Payload received(Payload sent) {
        var bytes = io.netty.buffer.Unpooled.wrappedBuffer(sent.sent);
        FriendlyByteBuf buf = sent.registries == null ? new FriendlyByteBuf(bytes) : new net.minecraft.network.RegistryFriendlyByteBuf(bytes, sent.registries);
        Object message = read(sent.handler, buf);
        PacketBufferLifetime.reportLeftover(buf, String.valueOf(name), message);
        return new Payload(sent.handler, message);
    }

    /**
     * {@code channel.encodeMessage(msg, buffer)}: writes the whole packet, the message index as its first byte and then the message, as Forge's
     * {@code IndexedMessageCodec.build} did from 1.13.2 to 1.20.1. The answer is not that index: it is the message's login index, or
     * {@code Integer.MIN_VALUE} for a type without one. Mods hand the buffer to {@code PacketDispatcher.sendPacket} or {@code NetworkDirection.buildPacket}.
     */
    public <MSG> int encodeMessage(MSG message, FriendlyByteBuf buf) {
        IndexedMessageCodec.MessageHandler<?> h = byClass.get(message.getClass());
        if (h == null) throw new IllegalArgumentException("Message " + message.getClass().getName() + " is not registered on channel " + name);
        buf.writeByte(h.index & 0xFF);
        write(h, message, buf);
        Function<Object, Integer> loginIndex = loginIndexGetters.get(h);
        return loginIndex == null ? Integer.MIN_VALUE : loginIndex.apply(message);
    }

    private Object read(IndexedMessageCodec.MessageHandler<?> h, FriendlyByteBuf buf) {
        try {
            return h.decode(buf);
        } catch (RuntimeException | Error e) {
            failed(PacketFailures.Step.READ, h, e);
            throw e;
        }
    }

    private void write(IndexedMessageCodec.MessageHandler<?> h, Object message, FriendlyByteBuf buf) {
        try {
            h.encode(message, buf);
        } catch (RuntimeException | Error e) {
            failed(PacketFailures.Step.WRITE, h, e);
            throw e;
        }
    }

    /** One line, a runtime problem and a count: an exception here ends in the game's log without the mod, or as a disconnect without a reason. */
    private void failed(PacketFailures.Step step, IndexedMessageCodec.MessageHandler<?> h, Throwable t) {
        String mod = org.kylebeep.legacyconnector.core.degraded.DegradedOwners.ofMod(h.type);
        PacketFailures.failed(step, mod != null ? mod : ChannelIds.mod(name), h.type, name.toString(), t);
    }

    private IllegalStateException unknown(int index) {
        IllegalStateException e = new IllegalStateException("Unknown message index " + index + " on channel " + name);
        PacketFailures.failed(PacketFailures.Step.READ, ChannelIds.mod(name), null, name.toString(), e);
        return e;
    }

    public void sendToServer(Object message) {
        logFlightTrace("sendToServer", message, "client-to-server");
        if (ChannelIds.refused(name)) return;
        PacketDistributor.toServer(wrap(message));
    }

    public void send(PacketDistributor.PacketTarget target, Object message) {
        logFlightTrace("send-target", message, target.getClass().getName());
        if (ChannelIds.refused(name)) return;
        target.send(wrap(message));
    }

    /** {@code channel.sendTo(msg, connection, direction)}: straight to one connection. */
    public <MSG> void sendTo(MSG message, net.minecraft.network.Connection manager, NetworkDirection direction) {
        logFlightTrace("sendTo", message, direction.name());
        if (ChannelIds.refused(name)) return;
        manager.send(toVanillaPacket(message, direction));
    }

    public <MSG> void reply(MSG message, NetworkEvent.Context context) {
        logFlightTrace("reply", message, context.getDirection().name());
        // the answer to a login message travels under that message's index (Forge's login reply used its transaction id)
        if (context.mcc$loginIndex() >= 0) LoginExchange.reply(context.mcc$delegate(), context.mcc$loginIndex(), name, wrap(message).wireBytes());
        else context.mcc$delegate().reply(wrap(message));
    }

    public net.minecraft.network.protocol.Packet<?> toVanillaPacket(Object message, NetworkDirection direction) {
        Payload payload = wrap(message);
        return direction == NetworkDirection.PLAY_TO_SERVER || direction == NetworkDirection.LOGIN_TO_SERVER
                ? new net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket(payload)
                : new net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket(payload);
    }

    /** Forge 1.20.1's answer from the connection's channel list: whether the other side has this channel (NeoForge negotiates the payload types the same way). */
    public boolean isRemotePresent(net.minecraft.network.Connection manager) {
        return net.neoforged.neoforge.network.registration.NetworkRegistry.hasChannel(manager, null, ChannelIds.payloadId(name));
    }

    /** {@code channel.messageBuilder(Msg.class, id).encoder(..).decoder(..).consumerMainThread(..).add()}. */
    public static final class MessageBuilder<MSG> {
        private final SimpleChannel channel;
        private final Class<MSG> type;
        private final int id;
        private BiConsumer<MSG, FriendlyByteBuf> encoder;
        private Function<FriendlyByteBuf, MSG> decoder;
        private BiConsumer<MSG, Supplier<NetworkEvent.Context>> consumer;
        private Function<Boolean, ? extends List<?>> loginPackets;
        private Function<MSG, Integer> loginIndexGetter;
        private BiConsumer<MSG, Integer> loginIndexSetter;
        private boolean needsResponse = true;
        /** The direction the message may arrive in, or null for any. */
        private NetworkDirection direction;

        MessageBuilder(SimpleChannel channel, Class<MSG> type, int id) {
            this.channel = channel;
            this.type = type;
            this.id = id;
        }

        /** The direction as a step of the builder (the same as the third argument of {@code messageBuilder}). */
        public MessageBuilder<MSG> direction(NetworkDirection direction) {
            this.direction = direction;
            return this;
        }

        public MessageBuilder<MSG> encoder(BiConsumer<MSG, FriendlyByteBuf> encoder) {
            this.encoder = encoder;
            return this;
        }

        public MessageBuilder<MSG> decoder(Function<FriendlyByteBuf, MSG> decoder) {
            this.decoder = decoder;
            return this;
        }

        public MessageBuilder<MSG> consumerNetworkThread(BiConsumer<MSG, Supplier<NetworkEvent.Context>> consumer) {
            this.consumer = consumer;
            return this;
        }

        public MessageBuilder<MSG> consumerMainThread(BiConsumer<MSG, Supplier<NetworkEvent.Context>> consumer) {
            this.consumer = consumer;
            return this;
        }

        /** Forge's boolean-returning handler form: the result says whether the packet was handled (it always is here). */
        @FunctionalInterface
        public interface ToBooleanBiFunction<A, B> {
            boolean applyAsBool(A a, B b);

            /** Retain the older facade entry point while Forge's lambda SAM remains applyAsBool. */
            default boolean apply(A a, B b) {
                return applyAsBool(a, b);
            }
        }

        public MessageBuilder<MSG> consumerNetworkThread(ToBooleanBiFunction<MSG, Supplier<NetworkEvent.Context>> handler) {
            this.consumer = (msg, ctx) -> {
                if (handler.applyAsBool(msg, ctx)) ctx.get().setPacketHandled(true);
            };
            return this;
        }

        /**
         * A login message whose list is one instance made with the type's no-argument constructor (Forge's default generator). A list the mod gives with
         * {@link #buildLoginPacketList} is kept. Sent in the configuration phase ({@link LoginExchange}).
         */
        public MessageBuilder<MSG> markAsLoginPacket() {
            if (loginPackets == null) {
                loginPackets = isLocal -> {
                    try {
                        java.lang.reflect.Constructor<MSG> c = type.getDeclaredConstructor();
                        c.setAccessible(true);
                        return List.of(c.newInstance());
                    } catch (ReflectiveOperationException e) {
                        throw new RuntimeException("Inaccessible no-arg constructor for message " + type.getName(), e);
                    }
                };
            }
            return this;
        }

        /** The setter is called with the message's login index: on the server's copy before it is sent, on a decoded one with the index it came with. */
        public MessageBuilder<MSG> loginIndex(Function<MSG, Integer> getter, BiConsumer<MSG, Integer> setter) {
            this.loginIndexGetter = getter;
            this.loginIndexSetter = setter;
            return this;
        }

        /** The login messages of one connection ({@code isLocal}: the integrated server's own client): Forge's {@code List<Pair<String, MSG>>}. */
        public MessageBuilder<MSG> buildLoginPacketList(Function<Boolean, List<org.apache.commons.lang3.tuple.Pair<String, MSG>>> generator) {
            this.loginPackets = generator;
            return this;
        }

        /** Forge 1.20.1: the server does not wait for an answer to this type's login messages. */
        public MessageBuilder<MSG> noResponse() {
            this.needsResponse = false;
            return this;
        }

        public void add() {
            IndexedMessageCodec.MessageHandler<MSG> h = channel.registerMessage(id, type, encoder, decoder, consumer, Optional.ofNullable(direction));
            if (loginIndexGetter != null) channel.addLoginIndexGetter(h, loginIndexGetter);
            if (loginIndexSetter != null) channel.addLoginIndexSetter(h, loginIndexSetter);
            if (loginPackets != null) channel.addLoginMessage(h, loginPackets, needsResponse);
        }
    }
}
