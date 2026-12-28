package org.kylebeep.legacyconnector.fabric.v1_20_1;

import io.netty.buffer.ByteBufUtil;
import io.netty.buffer.Unpooled;
import io.netty.util.concurrent.Future;
import io.netty.util.concurrent.GenericFutureListener;
import io.netty.util.concurrent.ImmediateEventExecutor;
import java.util.Set;
import net.fabricmc.fabric.api.networking.v1.LoginPacketSender;
import net.fabricmc.fabric.api.networking.v1.PacketSender;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.PacketSendListener;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.neoforged.neoforge.common.extensions.ICommonPacketListener;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.NetworkRegistry;
import org.kylebeep.legacyconnector.core.network.PacketFailures;
import org.kylebeep.legacyconnector.core.network.PeerNames;
import org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyRawPayload;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Fabric API's play networking by channel id ({@code ServerPlayNetworking.send(player, id, buf)}, receivers of a {@code PacketByteBuf}), which 1.20.5
 * replaced by typed payloads. A payload type has to be registered on both sides before anyone connects, and a 1.20.1 mod never names the ids it only sends
 * on that side, so its messages travel as {@link LegacyRawPayload} (channel id and bytes in the layer's own payload type) and find their receiver here by id.
 * <p>
 * Fabric called these receivers on the network thread and mods passed the work on with {@code server.execute}; here they run on the game thread, where that
 * call runs the work at once, in the same order. {@code canSend} asks whether the other side has the layer: the ids it listens to are not exchanged.
 */
public final class FabricNetworking {
    static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Fabric");
    /** What a client may send in one message: vanilla 1.20.1 took 32767 bytes; twice that, as in {@code LegacyNetwork}. */
    static final int SERVER_BOUND = 65536;
    private static final PeerNames TOO_LONG = new PeerNames();
    private static final PeerNames UNREACHABLE = new PeerNames();
    static final ChannelReceivers<Identifier, ServerChannelHandler> RECEIVERS = new ChannelReceivers<>();
    private static boolean installed;

    private FabricNetworking() {}

    private static synchronized void install() {
        if (installed) return;
        installed = true;
        LegacyRawPayload.addReceiver(FabricNetworking::receive);
    }

    private static boolean receive(LegacyRawPayload payload, IPayloadContext context) {
        if (!context.flow().isServerbound() || !(context.listener() instanceof ServerGamePacketListenerImpl listener)) return false;
        ServerChannelHandler handler = RECEIVERS.get(listener, payload.id());
        if (handler == null) return false;
        if (payload.data().length > SERVER_BOUND) {
            if (TOO_LONG.first(payload.id().toString()))
                LOG.warn("Dropped a message of {} bytes from a client on channel {}: more than a server takes", payload.data().length, PeerNames.shown(payload.id().toString()));
            return true;
        }
        ServerPlayer player = listener.player;
        try {
            var buf = read(payload, player.registryAccess());
            org.kylebeep.legacyconnector.core.network.ReceiverTasks.run(() ->
                    handler.receive(player.level().getServer(), player, listener, buf, ServerPlayNetworking.getSender(listener)));
        } catch (RuntimeException | Error e) {
            PacketFailures.failed(PacketFailures.Step.HANDLE, null, handler instanceof TypedReceiver<?> typed ? typed.handler().getClass() : handler.getClass(), payload.id().toString(), e);
            throw e;
        }
        return true;
    }

    static FriendlyByteBuf read(LegacyRawPayload payload, RegistryAccess registries) {
        return new RegistryFriendlyByteBuf(Unpooled.wrappedBuffer(payload.data()), registries);
    }

    /** The message; the buffer keeps its reader index and stays the mod's, which may send it to several players. */
    static LegacyRawPayload payload(Identifier channel, FriendlyByteBuf buf) {
        return new LegacyRawPayload(java.util.Objects.requireNonNull(channel, "Channel cannot be null"), ByteBufUtil.getBytes(buf, buf.readerIndex(), buf.readableBytes()));
    }

    static LegacyRawPayload payload(LegacyFabricPacket packet) {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        try {
            packet.write(buf);
        } catch (RuntimeException | Error e) {
            PacketFailures.failed(PacketFailures.Step.WRITE, null, packet.getClass(), String.valueOf(packet.getType().getId()), e);
            throw e;
        }
        return payload(packet.getType().getId(), buf);
    }

    /** Whether the other side of a play connection takes the layer's raw messages (a fake player's connection has no channel). */
    static boolean reaches(ICommonPacketListener listener) {
        return listener.getConnection() != null && listener.getConnection().channel() != null && NetworkRegistry.hasChannel(listener, LegacyRawPayload.TYPE.id());
    }

    /** 1.20.1 sent whatever the other side knew, and a game without the mod ignored it; NeoForge throws for a payload that side did not agree to. */
    static void unreachable(Identifier channel) {
        if (UNREACHABLE.first(channel.toString())) LOG.debug("A message on channel {} was not sent: the other side has no Legacy Connector", channel);
    }

    // ---- ServerPlayNetworking

    public static boolean registerGlobalReceiver(Identifier channel, ServerChannelHandler handler) {
        install();
        return RECEIVERS.register(channel, handler);
    }

    public static <T extends LegacyFabricPacket> boolean registerGlobalReceiver(LegacyPacketType<T> type, ServerPacketHandler<T> handler) {
        return registerGlobalReceiver(type.getId(), new TypedReceiver<>(type, handler));
    }

    public static ServerChannelHandler unregisterGlobalReceiver(Identifier channel) {
        return RECEIVERS.unregister(channel);
    }

    public static ServerPacketHandler<?> unregisterGlobalReceiver(LegacyPacketType<?> type) {
        return RECEIVERS.unregister(type.getId()) instanceof TypedReceiver<?> typed ? typed.handler() : null;
    }

    public static boolean registerReceiver(ServerGamePacketListenerImpl connection, Identifier channel, ServerChannelHandler handler) {
        install();
        return RECEIVERS.register(connection, channel, handler);
    }

    public static <T extends LegacyFabricPacket> boolean registerReceiver(ServerGamePacketListenerImpl connection, LegacyPacketType<T> type, ServerPacketHandler<T> handler) {
        return registerReceiver(connection, type.getId(), new TypedReceiver<>(type, handler));
    }

    public static ServerChannelHandler unregisterReceiver(ServerGamePacketListenerImpl connection, Identifier channel) {
        return RECEIVERS.unregister(connection, channel);
    }

    public static ServerPacketHandler<?> unregisterReceiver(ServerGamePacketListenerImpl connection, LegacyPacketType<?> type) {
        return RECEIVERS.unregister(connection, type.getId()) instanceof TypedReceiver<?> typed ? typed.handler() : null;
    }

    public static Set<Identifier> getGlobalReceivers() {
        Set<Identifier> out = RECEIVERS.channels();
        out.addAll(ServerPlayNetworking.getGlobalReceivers());
        return out;
    }

    public static Set<Identifier> getReceived(ServerPlayer player) {
        return getReceived(player.connection);
    }

    public static Set<Identifier> getReceived(ServerGamePacketListenerImpl connection) {
        Set<Identifier> out = RECEIVERS.channels(connection);
        out.addAll(ServerPlayNetworking.getReceived(connection));
        return out;
    }

    public static boolean canSend(ServerPlayer player, Identifier channel) {
        return player.connection != null && canSend(player.connection, channel);
    }

    public static boolean canSend(ServerGamePacketListenerImpl connection, Identifier channel) {
        java.util.Objects.requireNonNull(channel, "Channel name cannot be null");
        return reaches(connection) || ServerPlayNetworking.canSend(connection, channel);
    }

    public static boolean canSend(ServerPlayer player, LegacyPacketType<?> type) {
        return canSend(player, type.getId());
    }

    public static boolean canSend(ServerGamePacketListenerImpl connection, LegacyPacketType<?> type) {
        return canSend(connection, type.getId());
    }

    public static Packet<?> createS2CPacket(Identifier channel, FriendlyByteBuf buf) {
        return new ClientboundCustomPayloadPacket(payload(channel, buf));
    }

    public static void send(ServerPlayer player, Identifier channel, FriendlyByteBuf buf) {
        send(player, payload(channel, buf));
    }

    public static void send(ServerPlayer player, LegacyFabricPacket packet) {
        send(player, payload(packet));
    }

    private static void send(ServerPlayer player, LegacyRawPayload payload) {
        if (reaches(player.connection)) player.connection.send(new ClientboundCustomPayloadPacket(payload));
        else unreachable(payload.id());
    }

    public static MinecraftServer getServer(ServerGamePacketListenerImpl connection) {
        return connection.player.level().getServer();
    }

    // ---- PacketSender: the sender of a play connection, or of the login phase (whose messages are still an id and bytes)

    public static Packet<?> createPacket(PacketSender sender, Identifier channel, FriendlyByteBuf buf) {
        return sender instanceof LoginPacketSender login ? login.createPacket(channel, buf) : sender.createPacket(payload(channel, buf));
    }

    public static void sendPacket(PacketSender sender, Identifier channel, FriendlyByteBuf buf) {
        sendPacket(sender, channel, buf, (PacketSendListener) null);
    }

    public static void sendPacket(PacketSender sender, Identifier channel, FriendlyByteBuf buf, GenericFutureListener<? extends Future<? super Void>> listener) {
        sendPacket(sender, channel, buf, listener(listener));
    }

    public static void sendPacket(PacketSender sender, Identifier channel, FriendlyByteBuf buf, PacketSendListener listener) {
        if (sender instanceof LoginPacketSender login) login.sendPacket(login.createPacket(channel, buf), listener);
        else send(sender, payload(channel, buf), listener);
    }

    public static void sendPacket(PacketSender sender, LegacyFabricPacket packet) {
        send(sender, payload(packet), null);
    }

    public static void sendPacket(PacketSender sender, LegacyFabricPacket packet, GenericFutureListener<? extends Future<? super Void>> listener) {
        send(sender, payload(packet), listener(listener));
    }

    public static void sendPacket(PacketSender sender, LegacyFabricPacket packet, PacketSendListener listener) {
        send(sender, payload(packet), listener);
    }

    public static void sendPacket(PacketSender sender, Packet<?> packet, GenericFutureListener<? extends Future<? super Void>> listener) {
        sender.sendPacket(packet, listener(listener));
    }

    private static void send(PacketSender sender, LegacyRawPayload payload, PacketSendListener listener) {
        try {
            sender.sendPacket(sender.createPacket(payload), listener);
        } catch (UnsupportedOperationException e) { // NetworkRegistry.checkPacket: the sender does not tell its connection, so it cannot be asked before
            unreachable(payload.id());
        }
    }

    /** Networking v0: a finished packet over a play connection; a raw message only where the other side takes it. */
    static void sendPacket(ICommonPacketListener connection, Packet<?> packet, GenericFutureListener<? extends Future<? super Void>> listener) {
        LegacyRawPayload raw = packet instanceof ClientboundCustomPayloadPacket down && down.payload() instanceof LegacyRawPayload p ? p
                : packet instanceof ServerboundCustomPayloadPacket up && up.payload() instanceof LegacyRawPayload p ? p : null;
        if (raw != null && !reaches(connection)) unreachable(raw.id());
        else connection.getConnection().send(packet, listener(listener));
    }

    /** A netty listener of the send as the game's own kind of listener. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    static PacketSendListener listener(GenericFutureListener<? extends Future<? super Void>> listener) {
        if (listener == null) return null;
        GenericFutureListener raw = listener;
        return new PacketSendListener() {
            @Override
            public void onSuccess() {
                complete(ImmediateEventExecutor.INSTANCE.newSucceededFuture(null));
            }

            @Override
            public Packet<?> onFailure() {
                complete(ImmediateEventExecutor.INSTANCE.newFailedFuture(new java.io.IOException("The packet was not sent")));
                return null;
            }

            private void complete(Future<Void> future) {
                try {
                    raw.operationComplete(future);
                } catch (Exception e) {
                    LOG.warn("A mod's listener for a sent packet failed", e);
                }
            }
        };
    }

    /** A receiver of {@code FabricPacket}s as one of bytes. */
    private record TypedReceiver<T extends LegacyFabricPacket>(LegacyPacketType<T> type, ServerPacketHandler<T> handler) implements ServerChannelHandler {
        @Override
        public void receive(MinecraftServer server, ServerPlayer player, ServerGamePacketListenerImpl connection, FriendlyByteBuf buf, PacketSender responseSender) {
            handler.receive(type.read(buf), player, responseSender);
        }
    }
}
