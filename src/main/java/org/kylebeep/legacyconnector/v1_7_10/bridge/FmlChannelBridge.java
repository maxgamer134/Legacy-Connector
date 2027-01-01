package org.kylebeep.legacyconnector.v1_7_10.bridge;

import io.netty.buffer.Unpooled;
import java.util.EnumMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import legacyconnector.v1_7_10.cpw.mods.fml.common.network.FMLEmbeddedChannel;
import legacyconnector.v1_7_10.cpw.mods.fml.common.network.FMLOutboundHandler;
import legacyconnector.v1_7_10.cpw.mods.fml.common.network.NetworkRegistry;
import legacyconnector.v1_7_10.cpw.mods.fml.common.network.internal.FMLProxyPacket;
import legacyconnector.v1_7_10.cpw.mods.fml.relauncher.Side;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayerMP;
import legacyconnector.v1_7_10.net.minecraft.client.network.NetHandlerPlayClient;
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
 * Raw FML 7.10 channels ({@code NetworkRegistry.newChannel}) over {@link LegacyPayload}. Outbound packets leave the
 * legacy pipeline as {@link FMLProxyPacket}s; inbound bytes are injected into the receiving side's pipeline, where
 * the mod's own codec and handlers process them exactly as on FML.
 */
public final class FmlChannelBridge {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/FmlChannels");
    static final String FAMILY = "1.7.10-fml";
    private static final Map<String, EnumMap<Side, FMLEmbeddedChannel>> CHANNELS = new ConcurrentHashMap<>();

    /** What a mod's netty handler before the game's gets of a channel message ({@code NetworkDispatcher} made it there). */
    static final org.kylebeep.legacyconnector.core.network.FmlPipeline.Form FORM = new org.kylebeep.legacyconnector.core.network.FmlPipeline.Form() {
        @Override
        public Object packet(io.netty.channel.Channel channel, boolean toClient, String name, byte[] data) {
            if (!has(name) && !NetworkBridge.has(name)) return payloadPacket(toClient, name, data);
            FMLProxyPacket packet = new FMLProxyPacket(org.kylebeep.legacyconnector.core.network.LegacyBuffers.wrap(data), name);
            packet.setTarget(toClient ? Side.CLIENT : Side.SERVER);
            packet.setDispatcher(channel.attr(legacyconnector.v1_7_10.cpw.mods.fml.common.network.handshake.NetworkDispatcher.FML_DISPATCHER).get());
            return packet;
        }

        @Override
        public Object payloadPacket(boolean toClient, String name, byte[] data) {
            try {
                return toClient ? new legacyconnector.v1_7_10.net.minecraft.network.play.server.S3FPacketCustomPayload(name, data.clone()) : new legacyconnector.v1_7_10.net.minecraft.network.play.client.C17PacketCustomPayload(name, data.clone());
            } catch (IllegalArgumentException tooLong) {
                return null;
            }
        }

        /** NetworkManager.channelRead0: a packet with priority does its work at once, any other in the game's next round. */
        @Override
        public boolean process(net.minecraft.network.Connection connection, Object packet) {
            if (!(packet instanceof legacyconnector.v1_7_10.net.minecraft.network.Packet legacy)) return false;
            if (!connection.isConnected()) return true;
            Runnable work = () -> {
                var handler = legacyconnector.v1_7_10.net.minecraft.network.NetworkManager.mcc$of(connection).getNetHandler();
                if (handler == null) return;
                try {
                    legacy.processPacket(handler);
                } catch (RuntimeException | LinkageError e) {
                    if (org.kylebeep.legacyconnector.core.network.PacketFailures.failed(org.kylebeep.legacyconnector.core.network.PacketFailures.Step.HANDLE, null, legacy.getClass(), "none", e))
                        LOG.error("Legacy packet {} failed to do its work", legacy.getClass().getName(), e);
                }
            };
            if (legacy.hasPriority()) work.run();
            else net.neoforged.neoforge.common.util.LogicalSidedProvider.WORKQUEUE.get(connection.getReceiving() == net.minecraft.network.protocol.PacketFlow.CLIENTBOUND
                    ? net.neoforged.fml.LogicalSide.CLIENT : net.neoforged.fml.LogicalSide.SERVER).execute(work);
            return true;
        }

        @Override
        public byte[] data(Object packet) {
            if (packet instanceof legacyconnector.v1_7_10.net.minecraft.network.play.server.S3FPacketCustomPayload s) return s.func_149168_d();
            if (packet instanceof legacyconnector.v1_7_10.net.minecraft.network.play.client.C17PacketCustomPayload c) return c.getData();
            return packet instanceof FMLProxyPacket p ? p.mcc$bytes() : null;
        }

        @Override
        public LegacyPayload payload(Object packet) {
            if (packet instanceof legacyconnector.v1_7_10.net.minecraft.network.play.server.S3FPacketCustomPayload s) return FmlChannelBridge.payload(new FMLProxyPacket(s));
            if (packet instanceof legacyconnector.v1_7_10.net.minecraft.network.play.client.C17PacketCustomPayload c) return FmlChannelBridge.payload(new FMLProxyPacket(c));
            return FmlChannelBridge.payload((FMLProxyPacket) packet);
        }

        @Override
        public boolean toClient(Object packet) {
            return packet instanceof FMLProxyPacket p ? p.getTarget() != Side.SERVER : packet instanceof legacyconnector.v1_7_10.net.minecraft.network.play.server.S3FPacketCustomPayload;
        }
    };

    static {
        LegacyNetwork.registerReceiver(FAMILY, FmlChannelBridge::receive);
        org.kylebeep.legacyconnector.core.network.FmlPipeline.form(FAMILY, false, FORM);
    }

    private FmlChannelBridge() {}

    private static final org.kylebeep.legacyconnector.core.network.PeerNames UNKNOWN_CHANNELS = new org.kylebeep.legacyconnector.core.network.PeerNames();

    public static void register(String name, EnumMap<Side, FMLEmbeddedChannel> channels) {
        CHANNELS.put(name, channels);
    }

    /** Forge's own two channels; mods write its messages into them (the registration of a dimension before a player is sent there). */
    private static final java.util.Set<String> OWN = java.util.Set.of("FML", "FORGE");

    /** Pipelines of channels FML listed that have none of their own here: message and event channels, and Forge's. Nothing arrives in them. */
    private static final Map<String, EnumMap<Side, FMLEmbeddedChannel>> LISTED = new ConcurrentHashMap<>();

    /** The channels the log was told of (once each). */
    private static final java.util.Set<String> UNSENT = ConcurrentHashMap.newKeySet();

    private static EnumMap<Side, FMLEmbeddedChannel> listed(String name) {
        var made = new EnumMap<Side, FMLEmbeddedChannel>(Side.class);
        for (Side side : Side.values()) made.put(side, new FMLEmbeddedChannel(name, side, new Sink()));
        return made;
    }

    /** What no codec turned into a packet ends here; the host does the work of Forge's own messages itself. */
    private static final class Sink extends io.netty.channel.ChannelOutboundHandlerAdapter {
        @Override
        public void write(io.netty.channel.ChannelHandlerContext ctx, Object msg, io.netty.channel.ChannelPromise promise) {
            if (msg instanceof FMLProxyPacket) {
                ctx.write(msg, promise);
                return;
            }
            String name = ctx.channel().attr(legacyconnector.v1_7_10.cpw.mods.fml.common.network.NetworkRegistry.FML_CHANNEL).get();
            if (!OWN.contains(name) && UNSENT.add(name)) {
                LOG.warn("A mod wrote a {} straight into the pipeline of its channel {}, which only sends packets: it was not sent", msg.getClass().getName(), name);
            }
            io.netty.util.ReferenceCountUtil.release(msg);
            promise.setSuccess();
        }
    }

    public static FMLEmbeddedChannel channel(String name, Side side) {
        EnumMap<Side, FMLEmbeddedChannel> channels = CHANNELS.get(name);
        if (channels == null) channels = NetworkBridge.pipelines(name);
        if (channels == null && has(name)) channels = LISTED.computeIfAbsent(name, FmlChannelBridge::listed);
        return channels == null ? null : channels.get(side);
    }

    /**
     * A connection finished its handshake on {@code side}: as FML, every channel pipeline of that side gets the connection's
     * handler and a {@code NetworkHandshakeEstablished} user event (mods send their initial sync from it, OpenMods' id maps).
     */
    public static void fireHandshake(Side side, legacyconnector.v1_7_10.cpw.mods.fml.common.network.handshake.NetworkDispatcher dispatcher,
            legacyconnector.v1_7_10.net.minecraft.network.INetHandler handler) {
        var event = new legacyconnector.v1_7_10.cpw.mods.fml.common.network.NetworkHandshakeEstablished(dispatcher, handler, side);
        for (var e : CHANNELS.entrySet()) {
            FMLEmbeddedChannel channel = e.getValue().get(side);
            if (channel == null) continue;
            try {
                channel.attr(legacyconnector.v1_7_10.cpw.mods.fml.common.network.NetworkRegistry.NET_HANDLER).set(handler);
                // handlers of this event find the connection in the outbound target's argument (CodeChickenLib casts it to the dispatcher)
                var target = channel.attr(legacyconnector.v1_7_10.cpw.mods.fml.common.network.FMLOutboundHandler.FML_MESSAGETARGETARGS);
                Object before = target.get();
                target.set(dispatcher);
                try {
                    channel.pipeline().fireUserEventTriggered(event);
                } finally {
                    if (target.get() == dispatcher) target.set(before);
                }
            } catch (RuntimeException | LinkageError ex) {
                LOG.error("The handshake handler of channel {} failed", e.getKey(), ex);
            }
        }
        for (HandshakeListener l : HANDSHAKES) {
            try {
                l.action().accept(side, handler);
            } catch (RuntimeException | LinkageError ex) {
                LOG.error("The handshake handler of channel {} failed", l.channel(), ex);
            }
        }
    }

    private record HandshakeListener(String channel, java.util.function.BiConsumer<Side, legacyconnector.v1_7_10.net.minecraft.network.INetHandler> action) {
    }

    private static final java.util.List<HandshakeListener> HANDSHAKES = new java.util.concurrent.CopyOnWriteArrayList<>();

    /** Runs the action with every {@link #fireHandshake}, for a channel that has no FML pipeline to hear of it. */
    public static void onHandshake(String channel, java.util.function.BiConsumer<Side, legacyconnector.v1_7_10.net.minecraft.network.INetHandler> action) {
        HANDSHAKES.add(new HandshakeListener(channel, action));
    }

    public static boolean has(String name) {
        return hasPipeline(name) || NetworkBridge.has(name) || OWN.contains(name);
    }

    /** Receives the bytes of a channel as they arrived (1.6.4's {@code IPacketHandler}s: no pipeline, the handler decodes). */
    @FunctionalInterface
    public interface RawReceiver {
        void receive(String channel, byte[] data, Side side, Object netHandler);
    }

    private static final Map<String, RawReceiver> RAW = new ConcurrentHashMap<>(Map.of(Maps1710.CHANNEL, Maps1710::receive));

    /** Routes the bytes arriving on {@code channel} to {@code receiver} instead of an FML pipeline. */
    public static void registerRaw(String channel, RawReceiver receiver) {
        RAW.put(channel, receiver);
    }

    private static final Map<String, legacyconnector.v1_7_10.cpw.mods.fml.common.network.FMLEventChannel> EVENT_CHANNELS = new ConcurrentHashMap<>();

    /** The monitor of the mod that created each event channel ({@link org.kylebeep.legacyconnector.core.LegacyModLocks}). */
    private static final Map<String, java.util.concurrent.locks.ReentrantLock> EVENT_CHANNEL_LOCKS = new ConcurrentHashMap<>();

    public static void registerEventChannel(legacyconnector.v1_7_10.cpw.mods.fml.common.network.FMLEventChannel channel) {
        EVENT_CHANNELS.put(channel.mcc$name(), channel);
        var mod = org.kylebeep.legacyconnector.v1_7_10.LegacyModContainer1710.active();
        if (mod != null && mod.getMod() != null) EVENT_CHANNEL_LOCKS.put(channel.mcc$name(), org.kylebeep.legacyconnector.core.LegacyModLocks.of(mod.getMod()));
    }

    /** Whether the other end has a pipeline of its own for the channel; a message channel has its messages instead. */
    private static boolean hasPipeline(String name) {
        return CHANNELS.containsKey(name) || EVENT_CHANNELS.containsKey(name) || RAW.containsKey(name);
    }

    private static LegacyPayload payload(FMLProxyPacket packet) {
        LegacyPayload simple = hasPipeline(packet.channel()) && !NetworkBridge.piped(packet.channel()) ? null : NetworkBridge.simple(packet.channel(), packet.mcc$bytes());
        return simple != null ? simple : new LegacyPayload(FAMILY, packet.channel(), 0, packet.mcc$bytes());
    }

    /** The number of the entity a packet of FML's own channel spawns, or null when it is no such packet. */
    public static Integer spawned(String channel, byte[] data) {
        return "FML".equals(channel) && data.length >= 5 && data[0] == 2 ? java.nio.ByteBuffer.wrap(data).getInt(1) : null;
    }

    /**
     * FML's spawn message sent by a mod: the player gets the game's own spawn of that entity again, with the mod's data (a client that has it replaces it, so
     * nothing is there twice).
     */
    private static void spawnAgain(int entity, ServerPlayer player) {
        var there = player.level().getEntity(entity);
        var packet = there == null ? null : org.kylebeep.legacyconnector.core.network.SpawnAgain.packet(there, player);
        if (packet != null) player.connection.send(packet);
    }

    public static void send(FMLProxyPacket packet, FMLOutboundHandler.OutboundTarget target, Object args) {
        Integer entity = args instanceof EntityPlayerMP && target == FMLOutboundHandler.OutboundTarget.PLAYER ? spawned(packet.channel(), packet.mcc$bytes()) : null;
        if (entity != null) {
            spawnAgain(entity, ((EntityPlayerMP) args).mcc$serverPlayer());
            return;
        }
        LegacyPayload p = payload(packet);
        var server = ServerLifecycleHooks.getCurrentServer();
        switch (target) {
            case TOSERVER -> LegacyClientPayloads.send(p);
            case ALL -> LegacyServerSends.toAll(p);
            case PLAYER -> {
                if (args instanceof EntityPlayerMP player) LegacyServerSends.toPlayer(player.mcc$serverPlayer(), p);
            }
            case DIMENSION -> {
                ServerLevel level = server == null || !(args instanceof Integer dim) ? null : DimensionBridge.loaded(server, dim);
                if (level != null) PacketDistributor.sendToPlayersInDimension(level, p);
            }
            case ALLAROUNDPOINT -> {
                if (args instanceof NetworkRegistry.TargetPoint t && server != null) {
                    ServerLevel level = DimensionBridge.loaded(server, t.dimension);
                    if (level != null) PacketDistributor.sendToPlayersNear(level, null, t.x, t.y, t.z, t.range, p);
                }
            }
            case DISPATCHER, REPLY -> {
                if (args instanceof legacyconnector.v1_7_10.cpw.mods.fml.common.network.handshake.NetworkDispatcher d) d.sendProxy(packet);
                else LOG.debug("Legacy outbound target {} on channel {} without a dispatcher", target, packet.channel());
            }
            default -> LOG.debug("Unsupported legacy outbound target {} on channel {}", target, packet.channel());
        }
    }

    /** A packet to every player who has the chunk loaded. */
    public static void sendToChunkWatchers(FMLProxyPacket packet, ServerLevel level, net.minecraft.world.level.ChunkPos chunk) {
        PacketDistributor.sendToPlayersTrackingChunk(level, chunk, payload(packet));
    }

    private static void receive(LegacyPayload payload, IPayloadContext context) {
        boolean server = context.player() instanceof ServerPlayer;
        var dispatcher = legacyconnector.v1_7_10.cpw.mods.fml.common.network.handshake.NetworkDispatcher.get(
                legacyconnector.v1_7_10.net.minecraft.network.NetworkManager.mcc$of(context.connection()));
        // the player's own handler, as in 1.7.10 (one per connection): what a mod or coremod keeps on it (added fields) is there for the next packet
        Runnable delivery = () -> deliver(payload.channel(), payload.data(), server ? Side.SERVER : Side.CLIENT,
                server ? EntityPlayerMP.mcc$get$playerNetServerHandler((EntityPlayerMP) EntityBridge.wrap(context.player())) : NetHandlerPlayClient.INSTANCE,
                dispatcher);
        // a player's packet is one explicit action: server-side handlers' reads load chunks as in 1.7.10 (World.MCC_LOAD_ON_READ)
        context.enqueueWork(server ? () -> legacyconnector.v1_7_10.net.minecraft.world.World.mcc$request(context.player(), delivery) : delivery);
    }

    /** Feeds raw bytes into a side's pipeline (also used for tile entity description packets). */
    public static void deliver(String channelName, byte[] data, Side side, Object netHandler) {
        deliver(channelName, data, side, netHandler, null);
    }

    /** A received packet, as FML handed it on: carrying the connection's handler and dispatcher. */
    private static FMLProxyPacket inbound(byte[] data, String channelName, Side side, Object netHandler,
            legacyconnector.v1_7_10.cpw.mods.fml.common.network.handshake.NetworkDispatcher dispatcher) {
        FMLProxyPacket packet = new FMLProxyPacket(org.kylebeep.legacyconnector.core.network.LegacyBuffers.wrap(data), channelName);
        packet.setTarget(side);
        if (netHandler instanceof legacyconnector.v1_7_10.net.minecraft.network.INetHandler h) packet.mcc$setHandler(h);
        packet.setDispatcher(dispatcher);
        return packet;
    }

    public static void deliver(String channelName, byte[] data, Side side, Object netHandler,
            legacyconnector.v1_7_10.cpw.mods.fml.common.network.handshake.NetworkDispatcher dispatcher) {
        RawReceiver raw = RAW.get(channelName);
        if (raw != null) {
            try {
                raw.receive(channelName, data, side, netHandler);
            } catch (RuntimeException | LinkageError e) {
                if (org.kylebeep.legacyconnector.core.network.PacketFailures.failed(org.kylebeep.legacyconnector.core.network.PacketFailures.Step.HANDLE, null, null, channelName, e))
                    LOG.error("Legacy channel {} failed to handle a packet", channelName, e);
            }
            return;
        }
        var eventChannel = EVENT_CHANNELS.get(channelName);
        if (eventChannel != null) {
            FMLProxyPacket packet = inbound(data, channelName, side, netHandler, dispatcher);
            var event = side == Side.SERVER
                    ? new legacyconnector.v1_7_10.cpw.mods.fml.common.network.FMLNetworkEvent.ServerCustomPacketEvent(null, packet,
                            (legacyconnector.v1_7_10.net.minecraft.network.INetHandler) netHandler)
                    : new legacyconnector.v1_7_10.cpw.mods.fml.common.network.FMLNetworkEvent.ClientCustomPacketEvent(null, packet);
            try {
                // server-side handlers may touch what the mod's world generators use (CustomOreGen's debug wireframes)
                org.kylebeep.legacyconnector.core.LegacyModLocks.serverSide(side == Side.SERVER ? EVENT_CHANNEL_LOCKS.get(channelName) : null,
                        () -> eventChannel.mcc$bus().post(event));
                if (event.reply != null) {
                    if (netHandler instanceof NetHandlerPlayServer s) send(event.reply, FMLOutboundHandler.OutboundTarget.PLAYER, s.playerEntity);
                    else send(event.reply, FMLOutboundHandler.OutboundTarget.TOSERVER, null);
                }
            } catch (RuntimeException | LinkageError | AssertionError e) {
                if (org.kylebeep.legacyconnector.core.network.PacketFailures.failed(org.kylebeep.legacyconnector.core.network.PacketFailures.Step.HANDLE, null, null, channelName, e))
                    LOG.error("Legacy event channel {} failed to handle a packet", channelName, e);
            }
            return;
        }
        EnumMap<Side, FMLEmbeddedChannel> channels = CHANNELS.get(channelName);
        if (channels == null) {
            if (coremodPayload(channelName, data, side, netHandler)) return;
            if (side == Side.SERVER && channelName.startsWith("MC|") && netHandler instanceof NetHandlerPlayServer s) {
                VanillaPayloads1710.handleServer(channelName, data, s.playerEntity);
                return;
            }
            if (side == Side.CLIENT && VanillaPayloads1710.handleClient(channelName, data)) return;
            org.kylebeep.legacyconnector.core.degraded.Ledgers.packetDropped("channel no mod registered", channelName, String.valueOf(side));
            if (UNKNOWN_CHANNELS.first(side + "/" + channelName)) {
                LOG.warn("A {}-side custom payload arrived for legacy channel '{}' that no mod registered (logged once per channel; its data is dropped)", side,
                        org.kylebeep.legacyconnector.core.network.PeerNames.shown(channelName));
            }
            return;
        }
        FMLEmbeddedChannel channel = channels.get(side);
        try {
            channel.attr(NetworkRegistry.NET_HANDLER).set(netHandler);
            channel.attr(legacyconnector.v1_7_10.cpw.mods.fml.common.network.handshake.NetworkDispatcher.FML_DISPATCHER).set(dispatcher);
            channel.writeInbound(inbound(data, channelName, side, netHandler, dispatcher));
            // Messages nobody consumed would accumulate in the embedded channel.
            while (channel.readInbound() != null) {
                // drop
            }
        } catch (RuntimeException | LinkageError | AssertionError e) {
            if (org.kylebeep.legacyconnector.core.network.PacketFailures.failed(org.kylebeep.legacyconnector.core.network.PacketFailures.Step.HANDLE, null, null, channelName, e))
                LOG.error("Legacy channel {} failed to handle a message", channelName, e);
        }
    }

    /**
     * A payload of a channel no mod registered with FML reached the game's own handler in 1.7.10 ({@code handleCustomPayload} on the client,
     * {@code processVanilla250Packet} on the server), where coremods put hooks first; a hook answering true took the packet.
     */
    private static boolean coremodPayload(String channelName, byte[] data, Side side, Object netHandler) {
        if (side == Side.SERVER) {
            if (!(netHandler instanceof NetHandlerPlayServer) || !CoremodSites.SERVER_PAYLOAD.active()) return false;
            return CoremodSites.SERVER_PAYLOAD.cancels(
                    new legacyconnector.v1_7_10.net.minecraft.network.play.client.C17PacketCustomPayload(channelName, data), netHandler);
        }
        if (!(netHandler instanceof NetHandlerPlayClient) || !CoremodSites.Client.CUSTOM_PAYLOAD.active()) return false;
        return CoremodSites.Client.CUSTOM_PAYLOAD.cancels(
                new legacyconnector.v1_7_10.net.minecraft.network.play.server.S3FPacketCustomPayload(channelName, data), netHandler);
    }
}
