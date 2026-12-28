package org.kylebeep.legacyconnector.fabric.v1_20_1;

import io.netty.util.concurrent.Future;
import io.netty.util.concurrent.GenericFutureListener;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.Packet;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.thread.BlockableEventLoop;
import net.minecraft.world.entity.player.Player;

/** Fabric API's {@code ServerSidePacketRegistry} of networking v0, over {@link FabricNetworking}. */
public interface LegacyServerPacketRegistry extends LegacyPacketRegistry {
    LegacyServerPacketRegistry INSTANCE = new Impl();

    boolean canPlayerReceive(Player player, Identifier id);

    void sendToPlayer(Player player, Packet<?> packet, GenericFutureListener<? extends Future<? super Void>> listener);

    default void sendToPlayer(Player player, Identifier id, FriendlyByteBuf buf, GenericFutureListener<? extends Future<? super Void>> listener) {
        sendToPlayer(player, toPacket(id, buf), listener);
    }

    default void sendToPlayer(Player player, Packet<?> packet) {
        sendToPlayer(player, packet, null);
    }

    default void sendToPlayer(Player player, Identifier id, FriendlyByteBuf buf) {
        sendToPlayer(player, id, buf, null);
    }

    /** The registry. */
    final class Impl implements LegacyServerPacketRegistry {
        private Impl() {}

        private record Context(MinecraftServer server, ServerPlayer player) implements LegacyPacketContext {
            @Override
            public Player getPlayer() {
                return player;
            }

            @Override
            public BlockableEventLoop<?> getTaskQueue() {
                return server;
            }
        }

        @Override
        public Packet<?> toPacket(Identifier id, FriendlyByteBuf buf) {
            return FabricNetworking.createS2CPacket(id, buf);
        }

        @Override
        public void register(Identifier id, LegacyPacketConsumer consumer) {
            FabricNetworking.registerGlobalReceiver(id, (server, player, connection, buf, sender) -> consumer.accept(new Context(server, player), buf));
        }

        @Override
        public void unregister(Identifier id) {
            FabricNetworking.unregisterGlobalReceiver(id);
        }

        @Override
        public boolean canPlayerReceive(Player player, Identifier id) {
            return player instanceof ServerPlayer server && FabricNetworking.canSend(server, id);
        }

        @Override
        public void sendToPlayer(Player player, Packet<?> packet, GenericFutureListener<? extends Future<? super Void>> listener) {
            if (!(player instanceof ServerPlayer server)) throw new IllegalArgumentException("Can only send to ServerPlayers!"); // as Fabric API did
            FabricNetworking.sendPacket(server.connection, packet, listener);
        }
    }
}
