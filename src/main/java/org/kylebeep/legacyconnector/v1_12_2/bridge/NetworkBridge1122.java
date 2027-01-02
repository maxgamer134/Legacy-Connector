package org.kylebeep.legacyconnector.v1_12_2.bridge;

import io.netty.buffer.ByteBuf;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayerMP;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.network.simpleimpl.MessageContext;
import legacyconnector.v1_12_2.net.minecraftforge.fml.relauncher.Side;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.server.ServerLifecycleHooks;
import org.kylebeep.legacyconnector.core.network.LegacyNetwork;
import org.kylebeep.legacyconnector.core.network.LegacyPayload;
import org.kylebeep.legacyconnector.core.network.LegacyServerSends;
import org.kylebeep.legacyconnector.core.network.LegacyClientPayloads;
import org.kylebeep.legacyconnector.core.network.PacketFailures;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** 1.12.2 SimpleNetworkWrapper channels over {@link LegacyPayload}; handlers run on the main thread. */
public final class NetworkBridge1122 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Network");
    private static final String VERSION = "1.12.2";
    private static final Map<String, Channel> CHANNELS = new ConcurrentHashMap<>();

    static {
        LegacyNetwork.registerReceiver(VERSION, NetworkBridge1122::receive);
        org.kylebeep.legacyconnector.core.network.FmlPipeline.form(VERSION, true, FmlChannelBridge1122.FORM);
    }

    private NetworkBridge1122() {}

    public static Channel channel(String name) {
        return CHANNELS.computeIfAbsent(name, Channel::new);
    }

    /** Whether a mod made a message channel of this name. */
    public static boolean has(String name) {
        return CHANNELS.containsKey(name);
    }

    private static void receive(LegacyPayload payload, IPayloadContext context) {
        Channel channel = CHANNELS.get(payload.channel());
        if (channel == null) {
            org.kylebeep.legacyconnector.core.degraded.Ledgers.packetDropped("channel no mod registered", payload.channel(), null);
            LOG.debug("Message on unknown legacy channel {}", org.kylebeep.legacyconnector.core.network.PeerNames.shown(payload.channel()));
            return;
        }
        context.enqueueWork(() -> PacketThread1122.handle(() -> channel.handle(payload, context)));
    }

    /**
     * What a mod wrote into a simple channel's pipeline itself, as the message it is (the first byte is its number): the other end knows the channel by its
     * messages, not by a pipeline. Null for any other channel, and for one whose class brought its own codec.
     */
    static LegacyPayload simple(String name, byte[] data) {
        Channel channel = CHANNELS.get(name);
        if (channel == null || channel.ownCodec || data.length == 0) return null;
        for (int d : channel.types.keySet()) {
            if ((byte) d == data[0]) return new LegacyPayload(VERSION, name, d, java.util.Arrays.copyOfRange(data, 1, data.length));
        }
        return null;
    }

    /** The end of a message channel as FML's list has it, made now that someone asks; null when there is no such channel. */
    public static legacyconnector.v1_12_2.net.minecraftforge.fml.common.network.FMLEmbeddedChannel pipeline(String name,
            legacyconnector.v1_12_2.net.minecraftforge.fml.relauncher.Side side) {
        Channel channel = CHANNELS.get(name);
        var pipelines = channel == null ? null : channel.pipelines;
        return pipelines == null ? null : pipelines.get(side);
    }

    public static final class Channel {
        private final String name;
        /** The wrapper's pipelines, which it makes when they are looked into. */
        public volatile Map<legacyconnector.v1_12_2.net.minecraftforge.fml.relauncher.Side, legacyconnector.v1_12_2.net.minecraftforge.fml.common.network.FMLEmbeddedChannel> pipelines;
        private volatile boolean ownCodec;
        private final Map<Integer, Class<? extends IMessage>> types = new ConcurrentHashMap<>();
        private final Map<Class<?>, Integer> discriminators = new ConcurrentHashMap<>();
        private final Map<Integer, IMessageHandler<IMessage, IMessage>> serverHandlers = new ConcurrentHashMap<>();
        private final Map<Integer, IMessageHandler<IMessage, IMessage>> clientHandlers = new ConcurrentHashMap<>();
        /** The same handlers by message class: FML picked the handler by the class and the receiving side, the discriminator only named the class (one class registered for both sides under two ids). */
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

        /** The wrapper is a class of the mod, which may write its messages another way. */
        public void ownCodec() {
            ownCodec = true;
        }

        /** Whether {@code registerMessage} was told of the type. */
        public boolean knows(Class<? extends IMessage> type) {
            return discriminators.containsKey(type);
        }

        /** The message as it travels. */
        public LegacyPayload payload(IMessage message) {
            return encode(message);
        }

        private LegacyPayload encode(IMessage message) {
            Integer d = discriminators.get(message.getClass());
            if (d == null) throw new IllegalArgumentException("Message " + message.getClass().getName() + " is not registered on channel " + name);
            // FML 1.12's indexed codec wrote into a PacketBuffer, and mods cast what they get (Refined Storage's tile data)
            ByteBuf buf = new legacyconnector.v1_12_2.net.minecraft.network.PacketBuffer(org.kylebeep.legacyconnector.core.network.LegacyBuffers.buffer());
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
                    LOG.warn("Legacy message #{} ({}) arrived {} on channel {}, which has no handler for it: dropped (logged once)", payload.discriminator(),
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
                        ? new MessageContext(Side.SERVER, EntityPlayerMP.mcc$get$connection((EntityPlayerMP) EntityBridge1122.wrap(context.player())))
                        : new MessageContext(Side.CLIENT, null);
                var answering = handler;
                // 1.12 loaded the chunks the handler of a player's packet read (a waypoint teleport looks for the ground far away)
                IMessage reply = toServer ? org.kylebeep.legacyconnector.core.worldgen.LegacySearches.request(
                        context.player(), () -> answering.onMessage(message, ctx)) : handler.onMessage(message, ctx);
                if (reply != null) context.reply(encode(reply));
            } catch (legacyconnector.v1_12_2.net.minecraft.network.ThreadQuickExitException e) {
                throw e; // the handler scheduled its work
            } catch (Exception | LinkageError | AssertionError e) {
                if (PacketFailures.failed(PacketFailures.Step.HANDLE, null, type, name, e))
                    LOG.error("Legacy message {} on channel {} failed", type.getName(), name, e);
            }
        }

        public void sendToServer(IMessage message) {
            LegacyClientPayloads.send(encode(message));
        }

        public void sendTo(IMessage message, ServerPlayer player) {
            LegacyServerSends.toPlayer(player, encode(message));
        }

        public void sendToAll(IMessage message) {
            LegacyServerSends.toAll(encode(message));
        }

        public void sendToDimension(IMessage message, int dimension) {
            var server = ServerLifecycleHooks.getCurrentServer();
            ServerLevel level = server == null ? null : legacyconnector.v1_12_2.net.minecraftforge.common.DimensionManager.mcc$level(dimension);
            if (level != null) PacketDistributor.sendToPlayersInDimension(level, encode(message));
        }

        /** To every player tracking the entity (and the entity itself when it is a player). */
        public void sendToAllTracking(IMessage message, net.minecraft.world.entity.Entity entity) {
            LegacyServerSends.toTracking(entity, encode(message), true);
        }

        /** To every player tracking the chunk the point is in. */
        public void sendToAllTracking(IMessage message, int dimension, double x, double z) {
            var server = ServerLifecycleHooks.getCurrentServer();
            ServerLevel level = server == null ? null : legacyconnector.v1_12_2.net.minecraftforge.common.DimensionManager.mcc$level(dimension);
            if (level != null) {
                PacketDistributor.sendToPlayersTrackingChunk(level, new net.minecraft.world.level.ChunkPos(net.minecraft.util.Mth.floor(x) >> 4,
                        net.minecraft.util.Mth.floor(z) >> 4), encode(message));
            }
        }

        /** The message as a modern packet (server to client). */
        public net.minecraft.network.protocol.Packet<?> packet(IMessage message) {
            return new net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket(encode(message));
        }

        public void sendToAllAround(IMessage message, int dimension, double x, double y, double z, double range) {
            var server = ServerLifecycleHooks.getCurrentServer();
            ServerLevel level = server == null ? null : legacyconnector.v1_12_2.net.minecraftforge.common.DimensionManager.mcc$level(dimension);
            if (level != null) PacketDistributor.sendToPlayersNear(level, null, x, y, z, range, encode(message));
        }
    }
}
