package legacyconnector.v1_20_4.net.neoforged.neoforge.network;

import java.util.function.BiConsumer;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

/** NeoForge 20.4's targets ({@code PacketDistributor.PLAYER.with(player).send(payload)}) over 1.21.1's send methods. */
public class PacketDistributor<T> {
    private static final CustomPacketPayload[] NONE = new CustomPacketPayload[0];

    public static final PacketDistributor<ServerPlayer> PLAYER = new PacketDistributor<>(
            (player, payload) -> net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(player, payload, NONE),
            (player, packet) -> player.connection.send(packet));
    public static final PacketDistributor<ResourceKey<Level>> DIMENSION = new PacketDistributor<>(
            (key, payload) -> net.neoforged.neoforge.network.PacketDistributor.sendToPlayersInDimension(level(key), payload, NONE),
            (key, packet) -> ServerLifecycleHooks.getCurrentServer().getPlayerList().broadcastAll(packet, key));
    public static final PacketDistributor<TargetPoint> NEAR = new PacketDistributor<>(
            (p, payload) -> net.neoforged.neoforge.network.PacketDistributor.sendToPlayersNear(level(p.dimension), p.excluded, p.x, p.y, p.z, p.radius, payload, NONE),
            (p, packet) -> ServerLifecycleHooks.getCurrentServer().getPlayerList().broadcast(p.excluded, p.x, p.y, p.z, p.radius, p.dimension, packet));
    public static final PacketDistributor<Void> ALL = new PacketDistributor<>(
            (none, payload) -> net.neoforged.neoforge.network.PacketDistributor.sendToAllPlayers(payload, NONE),
            (none, packet) -> ServerLifecycleHooks.getCurrentServer().getPlayerList().broadcastAll(packet));
    public static final PacketDistributor<Void> SERVER = new PacketDistributor<>(
            (none, payload) -> net.neoforged.neoforge.network.PacketDistributor.sendToServer(payload, NONE),
            (none, packet) -> Client.send(packet));
    public static final PacketDistributor<Entity> TRACKING_ENTITY = new PacketDistributor<>(
            (entity, payload) -> net.neoforged.neoforge.network.PacketDistributor.sendToPlayersTrackingEntity(entity, payload, NONE),
            (entity, packet) -> ((ServerLevel) entity.level()).getChunkSource().broadcast(entity, packet));
    public static final PacketDistributor<Entity> TRACKING_ENTITY_AND_SELF = new PacketDistributor<>(
            (entity, payload) -> net.neoforged.neoforge.network.PacketDistributor.sendToPlayersTrackingEntityAndSelf(entity, payload, NONE),
            (entity, packet) -> ((ServerLevel) entity.level()).getChunkSource().broadcastAndSend(entity, packet));
    public static final PacketDistributor<LevelChunk> TRACKING_CHUNK = new PacketDistributor<>(
            (chunk, payload) -> net.neoforged.neoforge.network.PacketDistributor.sendToPlayersTrackingChunk((ServerLevel) chunk.getLevel(), chunk.getPos(), payload, NONE),
            (chunk, packet) -> ((ServerLevel) chunk.getLevel()).getChunkSource().chunkMap.getPlayers(chunk.getPos(), false).forEach(p -> p.connection.send(packet)));

    private final BiConsumer<T, CustomPacketPayload> payloads;
    private final BiConsumer<T, Packet<?>> packets;

    private PacketDistributor(BiConsumer<T, CustomPacketPayload> payloads, BiConsumer<T, Packet<?>> packets) {
        this.payloads = payloads;
        this.packets = packets;
    }

    public PacketTarget with(T input) {
        return new PacketTarget(this, input);
    }

    public PacketTarget noArg() {
        return new PacketTarget(this, null);
    }

    private static ServerLevel level(ResourceKey<Level> key) {
        return ServerLifecycleHooks.getCurrentServer().getLevel(key);
    }

    /** Its own class so that a dedicated server never loads the client's. */
    private static final class Client {
        static void send(Packet<?> packet) {
            var connection = Minecraft.getInstance().getConnection();
            if (connection != null) connection.send(packet);
        }
    }

    public static class PacketTarget {
        private final Consumer payloads;
        private final Consumer packets;

        @FunctionalInterface
        private interface Consumer {
            void accept(Object value);
        }

        <T> PacketTarget(PacketDistributor<T> distributor, T input) {
            this.payloads = payload -> distributor.payloads.accept(input, (CustomPacketPayload) payload);
            this.packets = packet -> distributor.packets.accept(input, (Packet<?>) packet);
        }

        public void send(Packet<?> packet) {
            packets.accept(packet);
        }

        public void send(CustomPacketPayload... sent) {
            for (CustomPacketPayload payload : sent) payloads.accept(payload);
        }
    }

    public static final class TargetPoint {
        final ServerPlayer excluded;
        final double x, y, z, radius;
        final ResourceKey<Level> dimension;

        public TargetPoint(ServerPlayer excluded, double x, double y, double z, double radius, ResourceKey<Level> dimension) {
            this.excluded = excluded;
            this.x = x;
            this.y = y;
            this.z = z;
            this.radius = radius;
            this.dimension = dimension;
        }

        public TargetPoint(double x, double y, double z, double radius, ResourceKey<Level> dimension) {
            this(null, x, y, z, radius, dimension);
        }

        public static Supplier<TargetPoint> p(double x, double y, double z, double radius, ResourceKey<Level> dimension) {
            TargetPoint point = new TargetPoint(x, y, z, radius, dimension);
            return () -> point;
        }
    }
}
