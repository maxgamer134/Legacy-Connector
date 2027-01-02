package legacyconnector.v1_20_1.net.minecraftforge.network;

import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.Event;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Forge 1.20.1's packet event; only its {@link Context} is used by mods (it is what a message consumer receives). */
public class NetworkEvent extends Event implements INetworkDirection.SuppliedSource {
    private final Context context;
    private final net.minecraft.network.FriendlyByteBuf payload;

    public NetworkEvent(Context context) {
        this(null, context);
    }

    public NetworkEvent(net.minecraft.network.FriendlyByteBuf payload, Context context) {
        this.context = context;
        this.payload = payload;
    }

    public net.minecraft.network.FriendlyByteBuf getPayload() {
        return payload;
    }

    /**
     * Forge 1.20.1 answered a supplier of the context, NeoForge 20.2 the context itself, under the same name. The context is its own supplier, so this one
     * method serves both: the compiler adds Forge's descriptor as the bridge of {@link INetworkDirection.SuppliedSource}.
     */
    @Override
    public Context getSource() {
        return context;
    }

    /** Forge's login transaction index of a login payload ({@link LoginPayloadEvent}); -1 for a play payload. */
    public int getLoginIndex() {
        return -1;
    }

    /** Forge's event for a custom payload SENT BY THE CLIENT (it reaches the server; Forge names these events after the sender): posted to the listeners of an {@code EventNetworkChannel} with the raw bytes. */
    public static class ClientCustomPayloadEvent extends NetworkEvent {
        public ClientCustomPayloadEvent(Context context) {
            super(context);
        }

        public ClientCustomPayloadEvent(net.minecraft.network.FriendlyByteBuf payload, Context context) {
            super(payload, context);
        }
    }

    /** A custom payload sent by the server (it reaches the client; see {@link ClientCustomPayloadEvent}). */
    public static class ServerCustomPayloadEvent extends NetworkEvent {
        public ServerCustomPayloadEvent(Context context) {
            super(context);
        }

        public ServerCustomPayloadEvent(net.minecraft.network.FriendlyByteBuf payload, Context context) {
            super(payload, context);
        }
    }

    /**
     * Forge's login-phase form of {@link ServerCustomPayloadEvent}. 1.21.1 has no custom payloads in the login phase (the configuration phase took that
     * role), so it is never posted; it exists because handlers test {@code event instanceof ServerCustomPayloadLoginEvent} on every payload.
     */
    public static class ServerCustomPayloadLoginEvent extends ServerCustomPayloadEvent {
        public ServerCustomPayloadLoginEvent(net.minecraft.network.FriendlyByteBuf payload, Context context) {
            super(payload, context);
        }
    }

    /** The login-phase form of {@link ClientCustomPayloadEvent}; never posted (see {@link ServerCustomPayloadLoginEvent}). */
    public static class ClientCustomPayloadLoginEvent extends ClientCustomPayloadEvent {
        public ClientCustomPayloadLoginEvent(net.minecraft.network.FriendlyByteBuf payload, Context context) {
            super(payload, context);
        }
    }

    /**
     * Forge's call for login payloads, posted on every event channel's bus while a client connects. 1.21.1 has no login payloads; the configuration phase
     * took their role, so {@link LoginExchange}'s configuration task posts this event and sends what the listeners add there, each to the channel it names
     * with its index (Forge's login wrapper).
     */
    public static class GatherLoginPayloadsEvent extends NetworkEvent {
        /** One payload a listener added: Forge's {@code NetworkRegistry.LoginPayload}. */
        public record Gathered(net.minecraft.network.FriendlyByteBuf data, net.minecraft.resources.ResourceLocation channel, String context, boolean needsResponse) {}

        private final java.util.List<Gathered> collected;
        private final boolean isLocal;

        public GatherLoginPayloadsEvent(Context context) {
            this(new java.util.ArrayList<>(), false);
        }

        public GatherLoginPayloadsEvent(java.util.List<Gathered> collected, boolean isLocal) {
            super(null);
            this.collected = collected;
            this.isLocal = isLocal;
        }

        /** {@code add(payload, channel, context)}: a login payload to send to the connecting client on {@code channel}. */
        public void add(net.minecraft.network.FriendlyByteBuf payload, net.minecraft.resources.ResourceLocation channel, String context) {
            add(payload, channel, context, true);
        }

        /** Forge 1.20.1's form: with {@code needsResponse} the server waits for the client's acknowledgement of this payload before play starts. */
        public void add(net.minecraft.network.FriendlyByteBuf payload, net.minecraft.resources.ResourceLocation channel, String context, boolean needsResponse) {
            collected.add(new Gathered(payload, channel, context, needsResponse));
        }

        /** Whether the client is the integrated one of this game (a memory connection). */
        public boolean isLocal() {
            return isLocal;
        }

        public java.util.List<Gathered> mcc$collected() {
            return collected;
        }
    }

    /**
     * A login payload received on a channel: on the client what a {@link GatherLoginPayloadsEvent} listener of the server sent, on the server the client's
     * answer to it, both with the index the payload travelled with.
     */
    public static class LoginPayloadEvent extends NetworkEvent {
        private final int loginIndex;

        public LoginPayloadEvent(Context context) {
            this(null, context, -1);
        }

        public LoginPayloadEvent(net.minecraft.network.FriendlyByteBuf payload, Context context, int loginIndex) {
            super(payload, context);
            this.loginIndex = loginIndex;
        }

        /** The payload's index among the login payloads of this connection (Forge's login transaction id); an answer carries its payload's index. */
        @Override
        public int getLoginIndex() {
            return loginIndex;
        }
    }

    /**
     * Forge's way to answer a login payload: {@code context.getPacketDispatcher().sendPacket(channel, buffer)} sends raw bytes back on a channel, under the
     * payload's index (an acknowledgement on {@code fml:handshake} ends the server's wait for it). Outside the login exchange the bytes go out on the
     * named channel of this layer as a reply on the same connection.
     */
    /** Forge's {@code RegistrationChangeType}: whether the other side registered or unregistered a channel. */
    public enum RegistrationChangeType {
        REGISTER, UNREGISTER;
    }

    /**
     * Forge's event when the other side registers or unregisters a channel at play time ({@code minecraft:register}). NeoForge has no such packet:
     * the layer posts a registration on an event channel the other side announced once the player has joined ({@code ConnectionExchange}).
     */
    public static class ChannelRegistrationChangeEvent extends NetworkEvent {
        private final RegistrationChangeType changeType;

        public ChannelRegistrationChangeEvent(Context context, RegistrationChangeType changeType) {
            super(context);
            this.changeType = changeType;
        }

        public RegistrationChangeType getRegistrationChangeType() {
            return changeType;
        }
    }

    public static class PacketDispatcher {
        /** Forge's own login handshake channel. */
        private static final net.minecraft.resources.ResourceLocation FML_HANDSHAKE = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("fml", "handshake");
        private static final java.util.Set<net.minecraft.resources.ResourceLocation> WARNED = java.util.concurrent.ConcurrentHashMap.newKeySet();

        private final java.util.function.BiConsumer<net.minecraft.resources.ResourceLocation, net.minecraft.network.FriendlyByteBuf> sink;

        public PacketDispatcher(java.util.function.BiConsumer<net.minecraft.resources.ResourceLocation, net.minecraft.network.FriendlyByteBuf> sink) {
            this.sink = sink;
        }

        public void sendPacket(net.minecraft.resources.ResourceLocation channel, net.minecraft.network.FriendlyByteBuf buffer) {
            sink.accept(channel, buffer);
        }

        /** The dispatcher of a received payload: replies through NeoForge's context, wrapped with the login index of a login payload. */
        static PacketDispatcher replyingTo(IPayloadContext context, int loginIndex) {
            if (loginIndex >= 0) return new PacketDispatcher((channel, buffer) -> LoginExchange.reply(context, loginIndex, channel, buffer));
            return new PacketDispatcher((channel, buffer) -> {
                // Forge's handshake channel only carried login answers: in play there is nothing to acknowledge
                if (FML_HANDSHAKE.equals(channel)) return;
                net.minecraft.network.protocol.common.custom.CustomPacketPayload payload = RawChannels.fromWire(channel, buffer);
                if (payload == null) {
                    if (WARNED.add(channel)) org.slf4j.LoggerFactory.getLogger("LegacyConnector").warn("A reply on channel {} was dropped: no channel of that name exists", channel);
                    return;
                }
                context.reply(payload);
            });
        }
    }

    /** What a message handler gets: the direction, the sending player, the main-thread queue. Backed by NeoForge's payload context. */
    public static class Context implements INetworkDirection.Source, Supplier<Context> {
        private final IPayloadContext delegate;
        private final NetworkDirection direction;
        /** The login index of the payload this context handles ({@link LoginExchange}), or -1. */
        private final int loginIndex;
        private boolean handled;

        public Context(IPayloadContext delegate) {
            this(delegate, -1);
        }

        public Context(IPayloadContext delegate, int loginIndex) {
            this.delegate = delegate;
            this.loginIndex = loginIndex;
            // the configuration phase carries what Forge sent while logging in (login messages of a SimpleChannel)
            boolean login = delegate.protocol() == net.minecraft.network.ConnectionProtocol.CONFIGURATION;
            this.direction = delegate.flow().isServerbound() ? (login ? NetworkDirection.LOGIN_TO_SERVER : NetworkDirection.PLAY_TO_SERVER)
                    : (login ? NetworkDirection.LOGIN_TO_CLIENT : NetworkDirection.PLAY_TO_CLIENT);
        }

        public NetworkDirection getDirection() {
            return direction;
        }

        /** The context itself, as what {@code getSource()} answers a Forge mod. */
        @Override
        public Context get() {
            return this;
        }

        /** The player who sent a serverbound message; null for clientbound ones. */
        public ServerPlayer getSender() {
            if (!delegate.flow().isServerbound()) return null;
            try {
                return delegate.player() instanceof ServerPlayer p ? p : null;
            } catch (UnsupportedOperationException e) {
                return null; // configuration phase: the player does not exist yet (Forge's login phase had none either)
            }
        }

        /**
         * Work for the main thread. A message's handler ran on the network thread in Forge (1.16.5 to 1.20.1), so this always was the event loop's
         * {@code submitAsync}, which is {@code CompletableFuture.supplyAsync(work, loop)}: what the work throws stays in the returned future, the rest
         * of the handler goes on and no error is logged. NeoForge calls the handler on the main thread and its context then runs the work inside this
         * call, so the exception left the handler and was logged with every message. The failure is kept in the future again; the layer notes it once.
         */
        public CompletableFuture<Void> enqueueWork(Runnable runnable) {
            Runnable work = runnable;
            if (legacyconnector.v1_20_1.net.minecraftforge.network.simple.SimpleChannel.netTraceOn()) {
                String queuedOn = Thread.currentThread().getName();
                work = () -> {
                    org.slf4j.LoggerFactory.getLogger("LegacyConnector/NetTrace").info("work queued on {} runs on {}: {}", queuedOn, Thread.currentThread().getName(),
                            runnable.getClass().getName());
                    runnable.run();
                };
            }
            Runnable queued = work;
            return submit(() -> {
                queued.run();
                return null;
            }, runnable);
        }

        public <T> CompletableFuture<T> enqueueWork(Supplier<T> supplier) {
            return submit(supplier, supplier);
        }

        private <T> CompletableFuture<T> submit(Supplier<T> work, Object legacy) {
            return CompletableFuture.supplyAsync(() -> {
                try {
                    return work.get();
                } catch (Throwable t) {
                    noteFailure(legacy, t);
                    throw t; // into the future, as supplyAsync did
                }
            }, delegate::enqueueWork);
        }

        private static void noteFailure(Object legacy, Throwable t) {
            // it stays in the returned future, as Forge kept it: nobody else tells
            org.kylebeep.legacyconnector.core.network.PacketFailures.failed(org.kylebeep.legacyconnector.core.network.PacketFailures.Step.HANDLE, null, legacy.getClass(), "(work of a packet)", t);
        }

        public void setPacketHandled(boolean handled) {
            this.handled = handled;
        }

        public boolean getPacketHandled() {
            return handled;
        }

        public net.minecraft.network.Connection getNetworkManager() {
            return delegate.connection();
        }

        public PacketDispatcher getPacketDispatcher() {
            return PacketDispatcher.replyingTo(delegate, loginIndex);
        }

        /** The login index of the payload being handled, or -1 (not part of Forge's API). */
        public int mcc$loginIndex() {
            return loginIndex;
        }

        /** The NeoForge context (not part of Forge's API). */
        public IPayloadContext mcc$delegate() {
            return delegate;
        }
    }
}
