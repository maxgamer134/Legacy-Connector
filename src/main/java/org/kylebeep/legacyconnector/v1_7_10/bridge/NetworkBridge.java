package org.kylebeep.legacyconnector.v1_7_10.bridge;

import org.kylebeep.legacyconnector.core.flags.Flags;
import org.kylebeep.legacyconnector.core.network.PacketFailures;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import legacyconnector.v1_7_10.cpw.mods.fml.common.network.simpleimpl.IMessage;
import legacyconnector.v1_7_10.cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import legacyconnector.v1_7_10.cpw.mods.fml.common.network.simpleimpl.MessageContext;
import legacyconnector.v1_7_10.cpw.mods.fml.relauncher.Side;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayerMP;
import legacyconnector.v1_7_10.net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.server.ServerLifecycleHooks;
import org.kylebeep.legacyconnector.core.network.LegacyClientPayloads;
import org.kylebeep.legacyconnector.core.network.LegacyNetwork;
import org.kylebeep.legacyconnector.core.network.LegacyServerSends;
import org.kylebeep.legacyconnector.core.network.LegacyPayload;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 1.7.10 SimpleNetworkWrapper channels over {@link LegacyPayload}. Legacy handlers ran on the Netty thread and
 * frequently touched the world from there; here they run on the main thread, which is what they should have done.
 */
public final class NetworkBridge {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Network");
    /** {@code -Dlegacyconnector.traceMessages=true}: log (the first 400) legacy messages as they arrive, to tell "never sent" from "handler did nothing". */
    public static volatile boolean TRACE = Flags.TRACE_MESSAGES.on();
    private static int traced;
    private static final String VERSION = "1.7.10";
    private static final Map<String, Channel> CHANNELS = new ConcurrentHashMap<>();

    static {
        LegacyNetwork.registerReceiver(VERSION, NetworkBridge::receive);
        org.kylebeep.legacyconnector.core.network.FmlPipeline.form(VERSION, true, FmlChannelBridge.FORM);
    }

    private NetworkBridge() {}

    /**
     * What a mod put into a packet of a simple channel itself, as the message it is (the first byte is its number): the other end knows the channel by its
     * messages, not by a pipeline. Null for any other channel.
     */
    static LegacyPayload simple(String name, byte[] data) {
        Channel channel = CHANNELS.get(name);
        if (channel == null || channel.ownCodec || data.length == 0) return null;
        for (int d : channel.types.keySet()) {
            if ((byte) d == data[0]) return new LegacyPayload(VERSION, name, d, java.util.Arrays.copyOfRange(data, 1, data.length));
        }
        return null;
    }

    /** The pipelines of a message channel, which are made when someone looks into them; null when there is no such channel. */
    static java.util.EnumMap<Side, legacyconnector.v1_7_10.cpw.mods.fml.common.network.FMLEmbeddedChannel> pipelines(String name) {
        Channel channel = CHANNELS.get(name);
        return channel == null ? null : channel.pipelines;
    }

    /** Whether the pipelines this name has are those of a message channel. */
    static boolean piped(String name) {
        Channel channel = CHANNELS.get(name);
        return channel != null && channel.piped;
    }

    public static Channel channel(String name) {
        return CHANNELS.computeIfAbsent(name, Channel::new);
    }

    /** Whether a mod made a message channel of this name. */
    public static boolean has(String name) {
        return CHANNELS.containsKey(name);
    }

    /**
     * A channel message a tile's description packet carried ({@code getDescriptionPacket} returning {@code wrapper.getPacketFrom(message)}: OpenModularTurrets'
     * turret bases, Minechem's decomposer): handled by the channel's client handler on the client thread, as FML did when that packet arrived. No reply.
     */
    public static void deliverToClient(String channelName, int discriminator, byte[] data) {
        Channel channel = CHANNELS.get(channelName);
        if (channel == null) {
            LOG.debug("Description message on unknown legacy channel {}", channelName);
            return;
        }
        channel.handleClient(new LegacyPayload(VERSION, channelName, discriminator, data));
    }

    private static void receive(LegacyPayload payload, IPayloadContext context) {
        Channel channel = CHANNELS.get(payload.channel());
        if (channel == null) {
            LOG.debug("Message on unknown legacy channel {}", org.kylebeep.legacyconnector.core.network.PeerNames.shown(payload.channel()));
            return;
        }
        context.enqueueWork(() -> channel.handle(payload, context));
    }

    public static final class Channel {
        private final String name;
        public volatile java.util.EnumMap<Side, legacyconnector.v1_7_10.cpw.mods.fml.common.network.FMLEmbeddedChannel> pipelines;
        /** The pipelines are made. */
        public volatile boolean piped;
        /** ... by a class of the mod's own, which may write its messages another way. */
        public volatile boolean ownCodec;
        private final Map<Integer, Class<? extends IMessage>> types = new ConcurrentHashMap<>();
        private final Map<Class<?>, Integer> discriminators = new ConcurrentHashMap<>();
        private final Map<Integer, IMessageHandler<IMessage, IMessage>> serverHandlers = new ConcurrentHashMap<>();
        private final Map<Integer, IMessageHandler<IMessage, IMessage>> clientHandlers = new ConcurrentHashMap<>();
        /**
         * The same handlers by message class. FML picked the handler of a message by its class and the side it arrives on; the discriminator only named the
         * class. A mod that registers one class for both sides ({@code registerMessage(C, C, 5, CLIENT)} and {@code (C, C, 6, SERVER)}, Legends'
         * {@code registerPacket}) gives the class two ids, and the message travels under one of them.
         */
        private final Map<Class<?>, IMessageHandler<IMessage, IMessage>> serverByType = new ConcurrentHashMap<>();
        private final Map<Class<?>, IMessageHandler<IMessage, IMessage>> clientByType = new ConcurrentHashMap<>();
        private final org.kylebeep.legacyconnector.core.network.PeerNames unhandled = new org.kylebeep.legacyconnector.core.network.PeerNames();

        Channel(String name) {
            this.name = name;
        }

        @SuppressWarnings("unchecked")
        public void register(int discriminator, Class<? extends IMessage> type, IMessageHandler<?, ?> handler, Side side) {
            types.put(discriminator, type);
            discriminators.putIfAbsent(type, discriminator);
            (side == Side.SERVER ? serverHandlers : clientHandlers).put(discriminator, (IMessageHandler<IMessage, IMessage>) handler);
            (side == Side.SERVER ? serverByType : clientByType).put(type, (IMessageHandler<IMessage, IMessage>) handler);
        }

        /** The number a message travels under, or null. A subclass of a registered message travels as the registered type (MCHeli registers W_PacketBase and sends its subclasses). */
        private Integer number(Class<?> type) {
            Integer d = null;
            for (Class<?> c = type; d == null && c != null && c != Object.class; c = c.getSuperclass()) d = discriminators.get(c);
            return d;
        }

        /** Whether {@code registerMessage} was told of the type. */
        public boolean knows(Class<? extends IMessage> type) {
            return number(type) != null;
        }

        private LegacyPayload encode(IMessage message) {
            Integer d = number(message.getClass());
            if (d == null) throw new IllegalArgumentException("Message " + message.getClass().getName() + " is not registered on channel " + name);
            ByteBuf buf = org.kylebeep.legacyconnector.core.network.LegacyBuffers.buffer();
            try {
                message.toBytes(buf);
            } catch (RuntimeException | Error e) {
                PacketFailures.failed(PacketFailures.Step.WRITE, null, message.getClass(), name, e);
                throw e;
            }
            byte[] data = new byte[buf.readableBytes()];
            buf.readBytes(data);
            return new LegacyPayload(VERSION, name, d, data);
        }

        /** The payload a message travels in (for {@code SimpleNetworkWrapper.getPacketFrom}). */
        public LegacyPayload payload(IMessage message) {
            return encode(message);
        }

        void handleClient(LegacyPayload payload) {
            var handler = clientHandlers.get(payload.discriminator());
            Class<? extends IMessage> type = types.get(payload.discriminator());
            if (handler == null && type != null) handler = clientByType.get(type);
            if (handler == null || type == null) {
                org.kylebeep.legacyconnector.core.degraded.Ledgers.packetDropped("no client handler", name, "#" + payload.discriminator());
                if (unhandled.first("false:" + payload.discriminator())) {
                    LOG.warn("Legacy message #{} ({}) in a tile description on channel {} has no client handler: dropped", payload.discriminator(),
                            type == null ? "unknown type" : type.getName(), name);
                }
                return;
            }
            org.kylebeep.legacyconnector.core.degraded.Gaps.trigger(org.kylebeep.legacyconnector.core.degraded.Gaps.Trigger.PACKET, handler.getClass(), org.kylebeep.legacyconnector.core.degraded.Gaps.label(type));
            try {
                var ctor = type.getDeclaredConstructor();
                ctor.setAccessible(true);
                IMessage message = ctor.newInstance();
                message.fromBytes(org.kylebeep.legacyconnector.core.network.LegacyBuffers.message(payload.discriminator(), payload.data()));
                handler.onMessage(message, new MessageContext(Side.CLIENT, null));
            } catch (Exception | LinkageError | AssertionError e) {
                if (PacketFailures.failed(PacketFailures.Step.HANDLE, null, type, name, e))
                    LOG.error("Legacy description message {} on channel {} failed", type.getName(), name, e);
            }
        }

        void handle(LegacyPayload payload, IPayloadContext context) {
            boolean toServer = context.player() instanceof ServerPlayer;
            var handler = (toServer ? serverHandlers : clientHandlers).get(payload.discriminator());
            Class<? extends IMessage> type = types.get(payload.discriminator());
            if (handler == null && type != null) handler = (toServer ? serverByType : clientByType).get(type);
            if (handler == null && type != null) {
                // the mod registered the message for the other side alone: FML's channel had no handler for it here either and let it go without a word
                if (unhandled.first(toServer + ":" + payload.discriminator())) {
                    LOG.info("Legacy message #{} ({}) arrived {} on channel {}: the mod handles it on the other side only, so it is ignored as in its own version (logged once)",
                            payload.discriminator(), type.getName(), toServer ? "at the server" : "at the client", name);
                }
                return;
            }
            if (type == null) {
                org.kylebeep.legacyconnector.core.degraded.Ledgers.packetDropped(toServer ? "no server handler" : "no client handler", name, "#" + payload.discriminator());
                if (unhandled.first(toServer + ":" + payload.discriminator())) {
                    LOG.warn("Legacy message #{} ({}) arrived {} on channel {}, which has no handler for it: dropped", payload.discriminator(),
                            "unknown type", toServer ? "at the server" : "at the client", name);
                }
                return;
            }
            org.kylebeep.legacyconnector.core.degraded.Gaps.trigger(org.kylebeep.legacyconnector.core.degraded.Gaps.Trigger.PACKET, handler.getClass(), org.kylebeep.legacyconnector.core.degraded.Gaps.label(type));
            try {
                var ctor = type.getDeclaredConstructor();
                ctor.setAccessible(true);
                IMessage message = ctor.newInstance();
                message.fromBytes(org.kylebeep.legacyconnector.core.network.LegacyBuffers.message(payload.discriminator(), payload.data()));
                MessageContext ctx = toServer
                        ? new MessageContext(Side.SERVER, EntityPlayerMP.mcc$get$playerNetServerHandler((EntityPlayerMP) EntityBridge.wrap(context.player())))
                        : new MessageContext(Side.CLIENT, null);
                if (TRACE && traced++ < 400) LOG.info("Legacy message {} on channel {} arrived {} (player {})", type.getName(), name, toServer ? "at the server" : "at the client", context.player().getName().getString());
                // a player's packet is one explicit action: the server-side handler's reads load chunks as in 1.7.10 (LOTR's map travel
                // reads the destination's surface height before it moves the player)
                IMessage[] reply0 = new IMessage[1];
                var h = handler;
                if (toServer) legacyconnector.v1_7_10.net.minecraft.world.World.mcc$request(context.player(), () -> reply0[0] = h.onMessage(message, ctx));
                else reply0[0] = handler.onMessage(message, ctx);
                IMessage reply = reply0[0];
                if (reply != null) context.reply(encode(reply));
            } catch (Exception | LinkageError | AssertionError e) {
                if (PacketFailures.failed(PacketFailures.Step.HANDLE, null, type, name, e))
                    LOG.error("Legacy message {} on channel {} failed", type.getName(), name, e);
            }
        }

        public void sendToServer(IMessage message) {
            if (TRACE && traced++ < 400) LOG.info("Legacy message {} on channel {} sent to the server", message.getClass().getName(), name);
            LegacyPayload payload = encode(message);
            // A mod's mob that "sends to the server" from its own server-side tick (Advanced Lightsabers' Sith ghost throwing its saber): FML's
            // integrated server looped such a message back through the client's channel; the modern client-to-server send throws on the server.
            var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
            if (server != null && server.isSameThread()) {
                // a dedicated server has no client connection: FML sent nothing. Handling it here would act as whichever player is first.
                if (server.isDedicatedServer()) return;
                for (ServerPlayer host : server.getPlayerList().getPlayers()) {
                    if (server.isSingleplayerOwner(host.getGameProfile())) {
                        handleLocally(payload, host);
                        return;
                    }
                }
                return;
            }
            LegacyClientPayloads.send(payload);
        }

        private void handleLocally(LegacyPayload payload, ServerPlayer player) {
            var handler = serverHandlers.get(payload.discriminator());
            Class<? extends IMessage> type = types.get(payload.discriminator());
            if (handler == null && type != null) handler = serverByType.get(type);
            if (handler == null || type == null) return;
            org.kylebeep.legacyconnector.core.degraded.Gaps.trigger(org.kylebeep.legacyconnector.core.degraded.Gaps.Trigger.PACKET, handler.getClass(), org.kylebeep.legacyconnector.core.degraded.Gaps.label(type));
            try {
                var ctor = type.getDeclaredConstructor();
                ctor.setAccessible(true);
                IMessage message = ctor.newInstance();
                message.fromBytes(org.kylebeep.legacyconnector.core.network.LegacyBuffers.message(payload.discriminator(), payload.data()));
                handler.onMessage(message, new MessageContext(Side.SERVER, EntityPlayerMP.mcc$get$playerNetServerHandler((EntityPlayerMP) EntityBridge.wrap(player))));
            } catch (Exception | LinkageError | AssertionError e) {
                if (PacketFailures.failed(PacketFailures.Step.HANDLE, null, type, name, e))
                    LOG.error("Legacy message {} on channel {} failed", type.getName(), name, e);
            }
        }

        public void sendTo(IMessage message, ServerPlayer player) {
            LegacyServerSends.toPlayer(player, encode(message));
        }

        public void sendToAll(IMessage message) {
            LegacyServerSends.toAll(encode(message));
        }

        public void sendToDimension(IMessage message, int dimension) {
            var server = ServerLifecycleHooks.getCurrentServer();
            ServerLevel level = server == null ? null : DimensionBridge.loaded(server, dimension);
            if (level != null) PacketDistributor.sendToPlayersInDimension(level, encode(message));
        }

        public void sendToAllAround(IMessage message, int dimension, double x, double y, double z, double range) {
            var server = ServerLifecycleHooks.getCurrentServer();
            ServerLevel level = server == null ? null : DimensionBridge.loaded(server, dimension);
            if (level != null) PacketDistributor.sendToPlayersNear(level, null, x, y, z, range, encode(message));
        }
    }
}
