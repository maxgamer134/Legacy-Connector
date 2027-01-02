package legacyconnector.v1_20_1.net.minecraftforge.network.event;

import io.netty.buffer.Unpooled;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;
import legacyconnector.v1_20_1.net.minecraftforge.network.ChannelIds;
import legacyconnector.v1_20_1.net.minecraftforge.network.LoginExchange;
import legacyconnector.v1_20_1.net.minecraftforge.network.NetworkEvent;
import legacyconnector.v1_20_1.net.minecraftforge.network.RawChannels;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.BusBuilder;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.kylebeep.legacyconnector.util.Declared;

/**
 * Forge 1.20.1's raw event channel ({@code NetworkRegistry.newEventChannel}): a mod listens to the bytes of a channel by hand and builds its packets with
 * {@code NetworkDirection.buildPacket}. Over NeoForge 1.21.1: one payload type per channel name that carries the raw bytes in both directions; a received
 * payload is posted on the channel's own event bus as {@link NetworkEvent.ClientCustomPayloadEvent} (serverbound: sent by the client) or
 * {@link NetworkEvent.ServerCustomPayloadEvent} (clientbound: sent by the server), on the main thread (NeoForge runs payload handlers there; a listener that wants the old
 * network thread's timing needs nothing more, {@code enqueueWork} runs at once on the main thread).
 * <p>
 * Login payloads: Forge posted {@link NetworkEvent.GatherLoginPayloadsEvent} on every channel while a client logged in and sent what the listeners added,
 * each to the channel it names with its index, where it arrived as {@link NetworkEvent.LoginPayloadEvent}. The configuration phase took the login phase's
 * role: {@link LoginExchange} posts the gather event there and carries the payloads and the answers with their indices; a channel with login listeners is
 * registered for that phase too.
 */
public class EventNetworkChannel {
    private static final List<EventNetworkChannel> CHANNELS = new ArrayList<>();

    private final ResourceLocation name;
    private final String version;
    private final CustomPacketPayload.Type<Payload> type;
    private final IEventBus bus = BusBuilder.builder().build();
    private boolean registered;
    /** Whether a listener of the login events was added: the channel then also carries payloads in the configuration phase. */
    private volatile boolean login;
    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger("LegacyConnector");

    public EventNetworkChannel(ResourceLocation name) {
        this(name, () -> "1");
    }

    public EventNetworkChannel(ResourceLocation name, Supplier<String> version) {
        this.name = name;
        this.version = version.get();
        this.type = new CustomPacketPayload.Type<>(ChannelIds.payloadId(name));
        ChannelIds.created(name);
        RawChannels.register(name, (data, index) -> {
            byte[] bytes = new byte[data.readableBytes()];
            data.getBytes(data.readerIndex(), bytes);
            return new Payload(bytes);
        });
        RawChannels.registerWire(name, Payload::new);
        LoginExchange.receiver(name, this::receiveLogin);
        LoginExchange.source(new LoginExchange.Source() {
            @Override
            public boolean active() {
                return login;
            }

            @Override
            public List<LoginExchange.Outgoing> payloads(boolean isLocal) {
                return outgoing(gather(isLocal));
            }
        });
        synchronized (CHANNELS) {
            CHANNELS.add(this);
        }
    }

    public ResourceLocation getName() {
        return name;
    }

    /** The raw bytes of one packet. */
    public final class Payload implements CustomPacketPayload, RawChannels.WireBytes {
        final byte[] data;

        Payload(byte[] data) {
            this.data = data;
        }

        @Override
        public byte[] wireBytes() {
            return data.clone();
        }

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return type;
        }

        @Override
        public ResourceLocation channel() {
            return name;
        }
    }

    /** Adds every channel's name and version to {@code out}. */
    public static void versions(java.util.Map<ResourceLocation, String> out) {
        synchronized (CHANNELS) {
            for (EventNetworkChannel c : CHANNELS) out.putIfAbsent(c.name, c.version == null ? "" : c.version);
        }
    }

    /** Posts Forge's channel registration event on the bus of every channel named in {@code theirs}. */
    public static void registered(java.util.Set<ResourceLocation> theirs, IPayloadContext context) {
        List<EventNetworkChannel> channels;
        synchronized (CHANNELS) {
            channels = new ArrayList<>(CHANNELS);
        }
        for (EventNetworkChannel c : channels) {
            if (!theirs.contains(c.name)) continue;
            try {
                c.bus.post(new NetworkEvent.ChannelRegistrationChangeEvent(new NetworkEvent.Context(context), NetworkEvent.RegistrationChangeType.REGISTER));
            } catch (RuntimeException | Error e) {
                org.kylebeep.legacyconnector.core.network.PacketFailures.failed(org.kylebeep.legacyconnector.core.network.PacketFailures.Step.HANDLE,
                        ChannelIds.mod(c.name), null, c.name.toString(), e);
            }
        }
    }

    /** Called by the runtime on {@link RegisterPayloadHandlersEvent}: registers every event channel created so far. */
    public static void registerAll(RegisterPayloadHandlersEvent event) {
        List<EventNetworkChannel> channels;
        synchronized (CHANNELS) {
            channels = new ArrayList<>(CHANNELS);
        }
        for (EventNetworkChannel c : channels) ChannelIds.register(c.name, () -> c.register(event));
    }

    private void register(RegisterPayloadHandlersEvent event) {
        if (registered) return;
        registered = true;
        StreamCodec<FriendlyByteBuf, Payload> codec = StreamCodec.of((buf, p) -> buf.writeBytes(p.data), buf -> {
            byte[] bytes = new byte[buf.readableBytes()];
            buf.readBytes(bytes);
            return new Payload(bytes);
        });
        // only a channel with login listeners is registered for the configuration phase, as SimpleChannel does for its login messages
        var registrar = event.registrar(ChannelIds.version(version)).optional();
        if (login) registrar.commonBidirectional(type, codec, this::handle);
        else registrar.playBidirectional(type, codec, this::handle);
    }

    private void handle(Payload payload, IPayloadContext ctx) {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.wrappedBuffer(payload.data));
        NetworkEvent.Context context = new NetworkEvent.Context(ctx);
        if (ctx.protocol() == net.minecraft.network.ConnectionProtocol.CONFIGURATION) {
            // sent on the channel itself during login, outside the exchange (no index): still a login payload, as Forge posted it
            postLogin(buf, context, -1, ctx);
            return;
        }
        // Forge names the event after the SENDER: ClientCustomPayloadEvent = sent by the client (arrives at the server), ServerCustomPayloadEvent = sent by the server
        try {
            bus.post(ctx.flow().isServerbound() ? new NetworkEvent.ClientCustomPayloadEvent(buf, context) : new NetworkEvent.ServerCustomPayloadEvent(buf, context));
        } catch (RuntimeException | Error e) {
            org.kylebeep.legacyconnector.core.network.PacketFailures.failed(org.kylebeep.legacyconnector.core.network.PacketFailures.Step.HANDLE, ChannelIds.mod(name), null, name.toString(), e);
            throw e;
        }
    }

    /** A payload {@link LoginExchange} carried to this channel with its index. */
    private void receiveLogin(FriendlyByteBuf buf, int index, IPayloadContext ctx) {
        postLogin(buf, new NetworkEvent.Context(ctx, index), index, ctx);
    }

    private void postLogin(FriendlyByteBuf buf, NetworkEvent.Context context, int index, IPayloadContext ctx) {
        Runnable post = () -> bus.post(new NetworkEvent.LoginPayloadEvent(buf, context, index));
        // a client handler of Forge 36 saw the login listener as the connection's listener (LoginListener1165)
        if (ctx.flow().isServerbound()) post.run();
        else org.kylebeep.legacyconnector.v1_16_5.migrate.LoginListener1165.dispatching(ctx.connection(), post);
    }

    /** {@code registerObject(this)}: the {@code @SubscribeEvent} methods of the object (static ones for a class) listen to the channel's events. */
    public void registerObject(Object target) {
        bus.register(target);
        if (listensForLogin(target)) loginListenerAdded();
    }

    /** {@code addListener(this::onPacket)}: the listener's event type (client or server payload event) selects the packets it gets. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public <T> void addListener(Consumer<T> eventListener) {
        bus.addListener((Consumer) eventListener);
        Class<?> type = net.jodah.typetools.TypeResolver.resolveRawArgument(Consumer.class, eventListener.getClass());
        if (isLoginEvent(type)) loginListenerAdded();
    }

    /** {@code addGatherListener}: a listener of {@link NetworkEvent.GatherLoginPayloadsEvent}. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public <T> void addGatherListener(Consumer<T> eventListener) {
        bus.addListener(NetworkEvent.GatherLoginPayloadsEvent.class, (Consumer) eventListener);
        loginListenerAdded();
    }

    /** Whether a login listener was added (the channel takes part in the login exchange). */
    boolean loginChannel() {
        return login;
    }

    private void loginListenerAdded() {
        if (login) return;
        login = true;
        // the payload types are fixed once NeoForge has registered them (after mod loading); Forge mods add these listeners while they load
        if (registered) LOG.warn("Channel {} got a login listener after the network was set up: its login payloads cannot travel", name);
    }

    static boolean isLoginEvent(Class<?> type) {
        return type != null && (NetworkEvent.GatherLoginPayloadsEvent.class.isAssignableFrom(type) || NetworkEvent.LoginPayloadEvent.class.isAssignableFrom(type));
    }

    /** Whether an object (instance methods) or a class (static methods) given to {@link #registerObject} has a listener of a login event. */
    static boolean listensForLogin(Object target) {
        boolean statics = target instanceof Class<?>;
        for (Class<?> c = statics ? (Class<?>) target : target.getClass(); c != null && c != Object.class; c = c.getSuperclass()) {
            java.lang.reflect.Method[] methods;
            try {
                methods = Declared.methods(c);
            } catch (LinkageError e) {
                continue;
            }
            for (java.lang.reflect.Method m : methods) {
                if (java.lang.reflect.Modifier.isStatic(m.getModifiers()) != statics || m.getParameterCount() != 1) continue;
                if (m.isAnnotationPresent(net.neoforged.bus.api.SubscribeEvent.class) && isLoginEvent(m.getParameterTypes()[0])) return true;
            }
        }
        return false;
    }

    /** Posts the gather event on this channel (Forge asked its channels in registration order: {@link LoginExchange} asks them in creation order). */
    List<NetworkEvent.GatherLoginPayloadsEvent.Gathered> gather(boolean isLocal) {
        List<NetworkEvent.GatherLoginPayloadsEvent.Gathered> collected = new ArrayList<>();
        bus.post(new NetworkEvent.GatherLoginPayloadsEvent(collected, isLocal));
        return collected;
    }

    /** What the listeners added, as the exchange sends it: each payload to the channel it names. */
    static List<LoginExchange.Outgoing> outgoing(List<NetworkEvent.GatherLoginPayloadsEvent.Gathered> gathered) {
        List<LoginExchange.Outgoing> out = new ArrayList<>();
        for (NetworkEvent.GatherLoginPayloadsEvent.Gathered g : gathered) {
            FriendlyByteBuf data = g.data();
            byte[] bytes = new byte[data.readableBytes()];
            data.getBytes(data.readerIndex(), bytes);
            out.add(new LoginExchange.Outgoing(g.channel(), g.context(), g.needsResponse(), index -> bytes));
        }
        return out;
    }

    /** Forge 1.20.1's answer from the connection's channel list: whether the other side has this channel (NeoForge negotiates the payload types the same way). */
    public boolean isRemotePresent(net.minecraft.network.Connection manager) {
        return net.neoforged.neoforge.network.registration.NetworkRegistry.hasChannel(manager, null, ChannelIds.payloadId(name));
    }
}
