package org.kylebeep.legacyconnector.fabric.v1_20_1;

import java.util.Set;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketSender;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyRawPayload;

/** {@code ClientPlayNetworking} by channel id, see {@link FabricNetworking}. */
public final class FabricClientNetworking {
    private static final ChannelReceivers<Identifier, ClientChannelHandler> RECEIVERS = new ChannelReceivers<>();
    /** A client has one connection; mods register for it from {@code ClientPlayConnectionEvents.INIT}, before the game knows it. */
    private static final Object CONNECTION = new Object();
    private static boolean installed;

    private FabricClientNetworking() {}

    private static synchronized void install() {
        if (installed) return;
        installed = true;
        LegacyRawPayload.addReceiver(FabricClientNetworking::receive);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> RECEIVERS.forget(CONNECTION));
    }

    private static boolean receive(LegacyRawPayload payload, IPayloadContext context) {
        if (!context.flow().isClientbound() || !(context.listener() instanceof ClientPacketListener listener)) return false;
        ClientChannelHandler handler = RECEIVERS.get(CONNECTION, payload.id());
        if (handler == null) return false;
        try {
            var buf = FabricNetworking.read(payload, listener.registryAccess());
            org.kylebeep.legacyconnector.core.network.ReceiverTasks.run(() ->
                    handler.receive(Minecraft.getInstance(), listener, buf, ClientPlayNetworking.getSender()));
        } catch (RuntimeException | Error e) {
            org.kylebeep.legacyconnector.core.network.PacketFailures.failed(org.kylebeep.legacyconnector.core.network.PacketFailures.Step.HANDLE, null,
                    handler instanceof TypedReceiver<?> typed ? typed.handler().getClass() : handler.getClass(), payload.id().toString(), e);
            throw e;
        }
        return true;
    }

    private static ClientPacketListener connection() {
        ClientPacketListener connection = Minecraft.getInstance().getConnection();
        if (connection == null) throw new IllegalStateException("Cannot send packets when not in game!");
        return connection;
    }

    public static boolean registerGlobalReceiver(Identifier channel, ClientChannelHandler handler) {
        install();
        return RECEIVERS.register(channel, handler);
    }

    public static <T extends LegacyFabricPacket> boolean registerGlobalReceiver(LegacyPacketType<T> type, ClientPacketHandler<T> handler) {
        return registerGlobalReceiver(type.getId(), new TypedReceiver<>(type, handler));
    }

    public static ClientChannelHandler unregisterGlobalReceiver(Identifier channel) {
        return RECEIVERS.unregister(channel);
    }

    public static ClientPacketHandler<?> unregisterGlobalReceiver(LegacyPacketType<?> type) {
        return RECEIVERS.unregister(type.getId()) instanceof TypedReceiver<?> typed ? typed.handler() : null;
    }

    public static boolean registerReceiver(Identifier channel, ClientChannelHandler handler) {
        install();
        return RECEIVERS.register(CONNECTION, channel, handler);
    }

    public static <T extends LegacyFabricPacket> boolean registerReceiver(LegacyPacketType<T> type, ClientPacketHandler<T> handler) {
        return registerReceiver(type.getId(), new TypedReceiver<>(type, handler));
    }

    public static ClientChannelHandler unregisterReceiver(Identifier channel) {
        return RECEIVERS.unregister(CONNECTION, channel);
    }

    public static ClientPacketHandler<?> unregisterReceiver(LegacyPacketType<?> type) {
        return RECEIVERS.unregister(CONNECTION, type.getId()) instanceof TypedReceiver<?> typed ? typed.handler() : null;
    }

    public static Set<Identifier> getGlobalReceivers() {
        Set<Identifier> out = RECEIVERS.channels();
        out.addAll(ClientPlayNetworking.getGlobalReceivers());
        return out;
    }

    public static Set<Identifier> getReceived() {
        Set<Identifier> out = RECEIVERS.channels(CONNECTION);
        out.addAll(ClientPlayNetworking.getReceived());
        return out;
    }

    /** False outside a world, as before. */
    public static boolean canSend(Identifier channel) {
        ClientPacketListener connection = Minecraft.getInstance().getConnection();
        return connection != null && (FabricNetworking.reaches(connection) || ClientPlayNetworking.canSend(channel));
    }

    public static boolean canSend(LegacyPacketType<?> type) {
        return canSend(type.getId());
    }

    public static Packet<?> createC2SPacket(Identifier channel, FriendlyByteBuf buf) {
        return new ServerboundCustomPayloadPacket(FabricNetworking.payload(channel, buf));
    }

    public static void send(Identifier channel, FriendlyByteBuf buf) {
        send(FabricNetworking.payload(channel, buf));
    }

    public static void send(LegacyFabricPacket packet) {
        send(FabricNetworking.payload(packet));
    }

    private static void send(LegacyRawPayload payload) {
        ClientPacketListener connection = connection();
        if (FabricNetworking.reaches(connection)) connection.send(new ServerboundCustomPayloadPacket(payload));
        else FabricNetworking.unreachable(payload.id());
    }

    private record TypedReceiver<T extends LegacyFabricPacket>(LegacyPacketType<T> type, ClientPacketHandler<T> handler) implements ClientChannelHandler {
        @Override
        public void receive(Minecraft client, ClientPacketListener connection, FriendlyByteBuf buf, PacketSender responseSender) {
            handler.receive(type.read(buf), client.player, responseSender);
        }
    }
}
