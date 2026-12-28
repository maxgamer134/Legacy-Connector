package org.kylebeep.legacyconnector.fabric.v1_20_1;

import io.netty.util.concurrent.Future;
import io.netty.util.concurrent.GenericFutureListener;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.Packet;
import net.minecraft.resources.Identifier;
import net.minecraft.util.thread.BlockableEventLoop;
import net.minecraft.world.entity.player.Player;

/** Fabric API's {@code ClientSidePacketRegistry} of networking v0, over {@link FabricClientNetworking}. */
public interface LegacyClientPacketRegistry extends LegacyPacketRegistry {
    LegacyClientPacketRegistry INSTANCE = new Impl();

    boolean canServerReceive(Identifier id);

    void sendToServer(Packet<?> packet, GenericFutureListener<? extends Future<? super Void>> listener);

    default void sendToServer(Identifier id, FriendlyByteBuf buf, GenericFutureListener<? extends Future<? super Void>> listener) {
        sendToServer(toPacket(id, buf), listener);
    }

    default void sendToServer(Packet<?> packet) {
        sendToServer(packet, null);
    }

    default void sendToServer(Identifier id, FriendlyByteBuf buf) {
        sendToServer(id, buf, null);
    }

    /** The registry. */
    final class Impl implements LegacyClientPacketRegistry {
        private Impl() {}

        private record Context(Minecraft client) implements LegacyPacketContext {
            @Override
            public Player getPlayer() {
                return client.player;
            }

            @Override
            public BlockableEventLoop<?> getTaskQueue() {
                return client;
            }
        }

        @Override
        public Packet<?> toPacket(Identifier id, FriendlyByteBuf buf) {
            return FabricClientNetworking.createC2SPacket(id, buf);
        }

        @Override
        public void register(Identifier id, LegacyPacketConsumer consumer) {
            FabricClientNetworking.registerGlobalReceiver(id, (client, connection, buf, sender) -> consumer.accept(new Context(client), buf));
        }

        @Override
        public void unregister(Identifier id) {
            FabricClientNetworking.unregisterGlobalReceiver(id);
        }

        @Override
        public boolean canServerReceive(Identifier id) {
            return FabricClientNetworking.canSend(id);
        }

        /** Outside a world Fabric API only logged a warning. */
        @Override
        public void sendToServer(Packet<?> packet, GenericFutureListener<? extends Future<? super Void>> listener) {
            ClientPacketListener connection = Minecraft.getInstance().getConnection();
            if (connection == null) FabricNetworking.LOG.warn("Sending packet {} to server failed, not connected!", packet);
            else FabricNetworking.sendPacket(connection, packet, listener);
        }
    }
}
