package org.kylebeep.legacyconnector.v1_12_2.bridge;

import java.util.EnumMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayerMP;
import legacyconnector.v1_12_2.net.minecraft.network.INetHandler;
import legacyconnector.v1_12_2.net.minecraft.network.NetHandlerPlayServer;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.network.FMLEmbeddedChannel;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.network.FMLEventChannel;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.network.FMLNetworkEvent;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.network.FMLOutboundHandler;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.network.NetworkRegistry;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.network.internal.FMLProxyPacket;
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
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 1.12.2 raw FML channels ({@code NetworkRegistry.newChannel}, {@code newEventDrivenChannel}) over {@link LegacyPayload}: outbound
 * packets leave the mod's pipeline as {@link FMLProxyPacket}s; received bytes are fed into the receiving side's pipeline (or posted
 * on the event channel's bus), where the mod's own codecs and handlers process them as on FML.
 */
public final class FmlChannelBridge1122 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/FmlChannels");
    static final String FAMILY = "1.12.2-fml";
    private static final Map<String, EnumMap<Side, FMLEmbeddedChannel>> CHANNELS = new ConcurrentHashMap<>();
    private static final Map<String, FMLEventChannel> EVENT_CHANNELS = new ConcurrentHashMap<>();

    /** What a mod's netty handler before the game's gets of a channel message ({@code NetworkDispatcher} made it there). */
    static final org.kylebeep.legacyconnector.core.network.FmlPipeline.Form FORM = new org.kylebeep.legacyconnector.core.network.FmlPipeline.Form() {
        @Override
        public Object packet(io.netty.channel.Channel channel, boolean toClient, String name, byte[] data) {
            if (!legacyconnector.v1_12_2.net.minecraftforge.fml.common.network.NetworkRegistry.INSTANCE.hasChannel(name, toClient ? Side.CLIENT : Side.SERVER) && !NetworkBridge1122.has(name)) return payloadPacket(toClient, name, data);
            FMLProxyPacket packet = new FMLProxyPacket(new legacyconnector.v1_12_2.net.minecraft.network.PacketBuffer(org.kylebeep.legacyconnector.core.network.LegacyBuffers.wrap(data)), name);
            packet.setTarget(toClient ? Side.CLIENT : Side.SERVER);
            packet.setDispatcher(channel.attr(legacyconnector.v1_12_2.net.minecraftforge.fml.common.network.handshake.NetworkDispatcher.FML_DISPATCHER).get());
            return packet;
        }

        @Override
        public Object payloadPacket(boolean toClient, String name, byte[] data) {
            var buffer = new legacyconnector.v1_12_2.net.minecraft.network.PacketBuffer(org.kylebeep.legacyconnector.core.network.LegacyBuffers.wrap(data));
            try {
                return toClient ? new legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketCustomPayload(name, buffer) : new legacyconnector.v1_12_2.net.minecraft.network.play.client.CPacketCustomPayload(name, buffer);
            } catch (IllegalArgumentException tooLong) {
                return null;
            }
        }

        /** NetworkManager.channelRead0: the packet does its work at once, on the network's thread; it goes to the game's thread itself when it has to. */
        @Override
        @SuppressWarnings({"unchecked", "rawtypes"})
        public boolean process(net.minecraft.network.Connection connection, Object packet) {
            if (!(packet instanceof legacyconnector.v1_12_2.net.minecraft.network.Packet legacy)) return false;
            if (!connection.isConnected()) return true;
            try {
                legacy.processPacket(legacyconnector.v1_12_2.net.minecraft.network.NetworkManager.mcc$of(connection).getNetHandler());
            } catch (legacyconnector.v1_12_2.net.minecraft.network.ThreadQuickExitException toTheGamesThread) {
                // its work is queued there
            } catch (RuntimeException | LinkageError e) {
                if (org.kylebeep.legacyconnector.core.network.PacketFailures.failed(org.kylebeep.legacyconnector.core.network.PacketFailures.Step.HANDLE, null, legacy.getClass(), "none", e))
                    LOG.error("Legacy packet {} failed to do its work", legacy.getClass().getName(), e);
            }
            return true;
        }

        @Override
        public byte[] data(Object packet) {
            if (packet instanceof legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketCustomPayload s) return new FMLProxyPacket(s).mcc$bytes();
            if (packet instanceof legacyconnector.v1_12_2.net.minecraft.network.play.client.CPacketCustomPayload c) return new FMLProxyPacket(c).mcc$bytes();
            return packet instanceof FMLProxyPacket p ? p.mcc$bytes() : null;
        }

        @Override
        public LegacyPayload payload(Object packet) {
            if (packet instanceof legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketCustomPayload s) return FmlChannelBridge1122.payload(new FMLProxyPacket(s));
            if (packet instanceof legacyconnector.v1_12_2.net.minecraft.network.play.client.CPacketCustomPayload c) return FmlChannelBridge1122.payload(new FMLProxyPacket(c));
            return FmlChannelBridge1122.payload((FMLProxyPacket) packet);
        }

        @Override
        public boolean toClient(Object packet) {
            return packet instanceof FMLProxyPacket p ? p.getTarget() != Side.SERVER : packet instanceof legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketCustomPayload;
        }
    };

    static {
        LegacyNetwork.registerReceiver(FAMILY, FmlChannelBridge1122::receive);
        org.kylebeep.legacyconnector.core.network.FmlPipeline.form(FAMILY, false, FORM);
    }

    private FmlChannelBridge1122() {}

    public static void register(String name, EnumMap<Side, FMLEmbeddedChannel> channels) {
        CHANNELS.put(name, channels);
    }

    public static void registerEventChannel(FMLEventChannel channel) {
        EVENT_CHANNELS.put(channel.mcc$name(), channel);
    }

    public static LegacyPayload payload(FMLProxyPacket packet) {
        LegacyPayload simple = NetworkBridge1122.simple(packet.channel(), packet.mcc$bytes());
        return simple != null ? simple : new LegacyPayload(FAMILY, packet.channel(), 0, packet.mcc$bytes());
    }

    private static ServerLevel level(int dimension) {
        var server = ServerLifecycleHooks.getCurrentServer();
        return server == null ? null : legacyconnector.v1_12_2.net.minecraftforge.common.DimensionManager.mcc$level(dimension);
    }

    public static void send(FMLProxyPacket packet, FMLOutboundHandler.OutboundTarget target, Object args) {
        if (target == FMLOutboundHandler.OutboundTarget.DISPATCHER) {
            if (args instanceof legacyconnector.v1_12_2.net.minecraftforge.fml.common.network.handshake.NetworkDispatcher d) {
                LegacyPayload simple = NetworkBridge1122.simple(packet.channel(), packet.mcc$bytes());
                if (simple != null) d.mcc$send(simple);
                else d.sendProxy(packet);
            }
            return;
        }
        send(payload(packet), target, args);
    }

    public static void send(LegacyPayload p, FMLOutboundHandler.OutboundTarget target, Object args) {
        switch (target) {
            case TOSERVER -> LegacyClientPayloads.send(p);
            case ALL, DISPATCHER_REPLY_TO_ALL -> LegacyServerSends.toAll(p);
            case PLAYER -> {
                if (args instanceof EntityPlayerMP player) LegacyServerSends.toPlayer(player.mcc$serverPlayer(), p);
            }
            case DIMENSION -> {
                ServerLevel level = args instanceof Integer dim ? level(dim) : null;
                if (level != null) PacketDistributor.sendToPlayersInDimension(level, p);
            }
            case ALLAROUNDPOINT -> {
                if (args instanceof NetworkRegistry.TargetPoint t) {
                    ServerLevel level = level(t.dimension);
                    if (level != null) PacketDistributor.sendToPlayersNear(level, null, t.x, t.y, t.z, t.range, p);
                }
            }
            case TRACKING_POINT -> {
                if (args instanceof NetworkRegistry.TargetPoint t) {
                    ServerLevel level = level(t.dimension);
                    if (level != null) {
                        PacketDistributor.sendToPlayersTrackingChunk(level, new net.minecraft.world.level.ChunkPos(net.minecraft.util.Mth.floor(t.x) >> 4,
                                net.minecraft.util.Mth.floor(t.z) >> 4), p);
                    }
                }
            }
            case TRACKING_ENTITY -> {
                if (args instanceof legacyconnector.v1_12_2.net.minecraft.entity.Entity e && e.mcc$modern() != null) {
                    LegacyServerSends.toTracking(e.mcc$modern(), p, false);
                }
            }
            case REPLY -> {
                if (args instanceof NetHandlerPlayServer h && h.player != null && h.player.mcc$serverPlayer() != null) {
                    LegacyServerSends.toPlayer(h.player.mcc$serverPlayer(), p);
                } else if (args != null) {
                    LegacyClientPayloads.send(p);
                }
            }
            case DISPATCHER -> {
                if (args instanceof legacyconnector.v1_12_2.net.minecraftforge.fml.common.network.handshake.NetworkDispatcher d) d.mcc$send(p);
            }
            default -> LOG.debug("Unsupported legacy outbound target {} on channel {}", target, p.channel());
        }
    }

    private static void receive(LegacyPayload payload, IPayloadContext context) {
        boolean server = context.player() instanceof ServerPlayer;
        Runnable deliver = () -> PacketThread1122.handle(() -> deliver(payload.channel(), payload.data(), server ? Side.SERVER : Side.CLIENT,
                server ? EntityPlayerMP.mcc$get$connection((EntityPlayerMP) EntityBridge1122.wrap(context.player())) : MessageContext.clientHandler(),
                legacyconnector.v1_12_2.net.minecraft.network.NetworkManager.mcc$of(context.connection())));
        // a player's packet: what its handler reads is loaded, as in 1.12
        context.enqueueWork(server ? () -> org.kylebeep.legacyconnector.core.worldgen.LegacySearches.request(context.player(), deliver) : deliver);
    }

    public static void deliver(String channelName, byte[] data, Side side, Object netHandler) {
        deliver(channelName, data, side, netHandler, null);
    }

    /** The channel names of a REGISTER payload: UTF-8, a zero byte between two names. */
    static java.util.Set<String> channelNames(byte[] data) {
        return com.google.common.collect.ImmutableSet.copyOf(new String(data, java.nio.charset.StandardCharsets.UTF_8).split("\0"));
    }

    private static void deliver(String channelName, byte[] data, Side side, Object netHandler, legacyconnector.v1_12_2.net.minecraft.network.NetworkManager manager) {
        FMLProxyPacket packet = new FMLProxyPacket(org.kylebeep.legacyconnector.core.network.LegacyBuffers.wrap(data), channelName);
        if (netHandler instanceof INetHandler h) {
            packet.mcc$setHandler(h);
            packet.setDispatcher(new legacyconnector.v1_12_2.net.minecraftforge.fml.common.network.handshake.NetworkDispatcher(h, side));
        }
        packet.setTarget(side);
        if (manager != null && (channelName.equals("REGISTER") || channelName.equals("UNREGISTER"))) {
            try {
                legacyconnector.v1_12_2.net.minecraftforge.fml.common.FMLCommonHandler.instance().fireNetRegistrationEvent(manager, channelNames(data), channelName, side);
            } catch (RuntimeException | LinkageError e) {
                LOG.error("A mod failed on the other side's channel names", e);
            }
            return;
        }
        FMLEventChannel eventChannel = EVENT_CHANNELS.get(channelName);
        if (eventChannel != null) {
            FMLNetworkEvent.CustomPacketEvent<?> event = side == Side.SERVER ? new FMLNetworkEvent.ServerCustomPacketEvent(manager, packet)
                    : new FMLNetworkEvent.ClientCustomPacketEvent(manager, packet);
            try {
                eventChannel.mcc$bus().post(event);
                FMLProxyPacket reply = event.getReply();
                if (reply != null) {
                    if (netHandler instanceof NetHandlerPlayServer s) send(reply, FMLOutboundHandler.OutboundTarget.PLAYER, s.player);
                    else send(reply, FMLOutboundHandler.OutboundTarget.TOSERVER, null);
                }
            } catch (legacyconnector.v1_12_2.net.minecraft.network.ThreadQuickExitException e) {
                throw e; // the handler scheduled its work
            } catch (RuntimeException | LinkageError e) {
                if (org.kylebeep.legacyconnector.core.network.PacketFailures.failed(org.kylebeep.legacyconnector.core.network.PacketFailures.Step.HANDLE, null, null, channelName, e))
                    LOG.error("Legacy event channel {} failed to handle a packet", channelName, e);
            }
            return;
        }
        EnumMap<Side, FMLEmbeddedChannel> channels = CHANNELS.get(channelName);
        FMLEmbeddedChannel channel = channels == null ? null : channels.get(side);
        if (channel == null && channels == null && VanillaPayloads1122.handle(channelName, data, side, netHandler)) return;
        if (channel == null) {
            LOG.debug("Message for unknown legacy channel {}", org.kylebeep.legacyconnector.core.network.PeerNames.shown(channelName));
            return;
        }
        try {
            channel.attr(NetworkRegistry.NET_HANDLER).set(netHandler instanceof INetHandler h ? h : null);
            channel.writeInbound(packet);
            while (channel.readInbound() != null) {
                // messages nobody consumed would pile up in the embedded channel
            }
        } catch (legacyconnector.v1_12_2.net.minecraft.network.ThreadQuickExitException e) {
            throw e;
        } catch (RuntimeException | LinkageError e) {
            if (org.kylebeep.legacyconnector.core.network.PacketFailures.failed(org.kylebeep.legacyconnector.core.network.PacketFailures.Step.HANDLE, null, null, channelName, e))
                LOG.error("Legacy channel {} failed to handle a message", channelName, e);
        }
    }
}
