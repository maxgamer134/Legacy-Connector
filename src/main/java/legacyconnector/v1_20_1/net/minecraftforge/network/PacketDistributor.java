package legacyconnector.v1_20_1.net.minecraftforge.network;

import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;

/**
 * Forge 1.20.1's way to pick the receivers of a {@code SimpleChannel} message ({@code PacketDistributor.PLAYER.with(() -> player)}); each distributor
 * calls the matching {@code net.neoforged.neoforge.network.PacketDistributor} send method.
 */
public class PacketDistributor<T> {
    public static final PacketDistributor<ServerPlayer> PLAYER = new PacketDistributor<>((arg, payload) -> net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(arg, payload));
    public static final PacketDistributor<ResourceKey<Level>> DIMENSION = new PacketDistributor<>((dim, payload) -> {
        var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        ServerLevel level = server == null ? null : server.getLevel(dim);
        if (level != null) net.neoforged.neoforge.network.PacketDistributor.sendToPlayersInDimension(level, payload);
    });
    public static final PacketDistributor<TargetPoint> NEAR = new PacketDistributor<>((point, payload) -> {
        var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        ServerLevel level = server == null ? null : server.getLevel(point.dim);
        if (level != null) net.neoforged.neoforge.network.PacketDistributor.sendToPlayersNear(level, point.excluded, point.x, point.y, point.z, point.r, payload);
    });
    public static final PacketDistributor<Void> ALL = new PacketDistributor<>((arg, payload) -> net.neoforged.neoforge.network.PacketDistributor.sendToAllPlayers(payload));
    public static final PacketDistributor<Void> SERVER = new PacketDistributor<>((arg, payload) -> toServer(payload));
    public static final PacketDistributor<Entity> TRACKING_ENTITY = new PacketDistributor<>((e, payload) -> net.neoforged.neoforge.network.PacketDistributor.sendToPlayersTrackingEntity(e, payload));
    public static final PacketDistributor<Entity> TRACKING_ENTITY_AND_SELF = new PacketDistributor<>((e, payload) -> net.neoforged.neoforge.network.PacketDistributor.sendToPlayersTrackingEntityAndSelf(e, payload));
    /** Forge 36's {@code NMLIST}: the payload sent to each connection of a list (server to client). */
    public static final PacketDistributor<java.util.List<net.minecraft.network.Connection>> NMLIST = new PacketDistributor<>((connections, payload) -> {
        if (connections == null) return;
        var packet = new net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket(payload);
        for (net.minecraft.network.Connection c : connections) {
            if (!org.kylebeep.legacyconnector.core.network.OldModPayload.leftOut(packet, c, net.minecraft.network.ConnectionProtocol.PLAY)) c.send(packet);
        }
    });
    public static final PacketDistributor<LevelChunk> TRACKING_CHUNK = new PacketDistributor<>((chunk, payload) -> {
        if (chunk.getLevel() instanceof ServerLevel level) net.neoforged.neoforge.network.PacketDistributor.sendToPlayersTrackingChunk(level, chunk.getPos(), payload);
    });

    /** To the server; what a mod of 1.18.2 or older sends while a click runs goes after the game's own packet, as in its version ({@code AfterClick}). */
    public static void toServer(CustomPacketPayload payload) {
        if (payload instanceof RawChannels.WireBytes wire && org.kylebeep.legacyconnector.core.AfterClick.packetFirst(version(wire.channel()))
                && org.kylebeep.legacyconnector.core.AfterClick.later(() -> net.neoforged.neoforge.network.PacketDistributor.sendToServer(payload))) return;
        net.neoforged.neoforge.network.PacketDistributor.sendToServer(payload);
    }

    private static String version(net.minecraft.resources.ResourceLocation channel) {
        String mod = ChannelIds.mod(channel);
        return org.kylebeep.legacyconnector.v1_20_1.Forge1201Runtime.sourceVersion(mod == null ? channel.getNamespace() : mod);
    }

    private final BiConsumer<T, CustomPacketPayload> sender;
    /** Forge's public constructor: a mod's own distributor (Botania's ForgeXplatImpl builds one); null for the built-in ones. */
    private final java.util.function.BiFunction<PacketDistributor<T>, Supplier<T>, Consumer<net.minecraft.network.protocol.Packet<?>>> packetSender;
    private final NetworkDirection customDirection;

    private PacketDistributor(BiConsumer<T, CustomPacketPayload> sender) {
        this.sender = sender;
        this.packetSender = null;
        this.customDirection = null;
    }

    public PacketDistributor(java.util.function.BiFunction<PacketDistributor<T>, Supplier<T>, Consumer<net.minecraft.network.protocol.Packet<?>>> packetSender, NetworkDirection direction) {
        this.sender = null;
        this.packetSender = packetSender;
        this.customDirection = direction;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private PacketTarget customTarget(Supplier<T> input) {
        Consumer<net.minecraft.network.protocol.Packet<?>> raw = packetSender.apply(this, input);
        boolean toServer = customDirection == NetworkDirection.PLAY_TO_SERVER;
        return new PacketTarget(payload -> raw.accept(toServer
                ? new net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket(payload)
                : new net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket(payload)), raw, this);
    }

    public PacketTarget with(Supplier<T> input) {
        if (packetSender != null) return customTarget(input);
        if (this == DIMENSION) {
            Supplier<T> key = () -> levelKey(input);
            return new PacketTarget(payload -> sender.accept(key.get(), payload), packet -> sendRaw(key.get(), packet), this);
        }
        return new PacketTarget(payload -> sender.accept(input.get(), payload), packet -> sendRaw(input.get(), packet), this);
    }

    /** The level key a {@link #DIMENSION} argument names: Forge 25 to 31 (1.13.2 to 1.15.2) took the dimension type, which is the layer's class here. */
    @SuppressWarnings("unchecked")
    static <T> T levelKey(Supplier<?> input) {
        Object dimension = input.get();
        return (T) (dimension instanceof org.kylebeep.legacyconnector.v1_15_2.migrate.LegacyDimensionType1152 type ? type.key() : dimension);
    }

    /** Forge 48 (1.20.2) and later: the argument itself. */
    public PacketTarget with(T value) {
        Supplier<T> input = () -> value;
        return with(input);
    }

    public PacketTarget noArg() {
        if (packetSender != null) return customTarget(() -> null);
        return new PacketTarget(payload -> sender.accept(null, payload), packet -> sendRaw(null, packet), this);
    }

    /** Sends a vanilla packet (not a mod payload) to the receivers this distributor picks for the argument. */
    @SuppressWarnings("unchecked")
    private void sendRaw(Object arg, net.minecraft.network.protocol.Packet<?> packet) {
        var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        if (this == PLAYER) {
            ServerPlayer p = (ServerPlayer) arg;
            if (p != null && p.connection != null) p.connection.send(packet);
        } else if (this == SERVER) {
            var connection = net.minecraft.client.Minecraft.getInstance().getConnection();
            if (connection != null) connection.send(packet);
        } else if (server == null) {
            return;
        } else if (this == ALL) {
            server.getPlayerList().broadcastAll(packet);
        } else if (this == DIMENSION) {
            server.getPlayerList().broadcastAll(packet, (ResourceKey<Level>) arg);
        } else if (this == NEAR) {
            TargetPoint t = (TargetPoint) arg;
            server.getPlayerList().broadcast(t.excluded, t.x, t.y, t.z, t.r, t.dim, packet);
        } else if (this == TRACKING_ENTITY && arg instanceof Entity e && e.level() instanceof ServerLevel level) {
            level.getChunkSource().broadcast(e, packet);
        } else if (this == TRACKING_ENTITY_AND_SELF && arg instanceof Entity e && e.level() instanceof ServerLevel level) {
            level.getChunkSource().broadcastAndSend(e, packet);
        } else if (this == TRACKING_CHUNK && arg instanceof LevelChunk chunk && chunk.getLevel() instanceof ServerLevel level) {
            level.getChunkSource().chunkMap.getPlayers(chunk.getPos(), false).forEach(p -> p.connection.send(packet));
        }
    }

    /** Which way messages of this distributor travel. */
    public NetworkDirection direction() {
        if (customDirection != null) return customDirection;
        return this == SERVER ? NetworkDirection.PLAY_TO_SERVER : NetworkDirection.PLAY_TO_CLIENT;
    }

    /** Where a message goes. */
    public static final class PacketTarget {
        private final Consumer<CustomPacketPayload> send;
        private final Consumer<net.minecraft.network.protocol.Packet<?>> sendRaw;
        private final PacketDistributor<?> distributor;

        PacketTarget(Consumer<CustomPacketPayload> send, Consumer<net.minecraft.network.protocol.Packet<?>> sendRaw, PacketDistributor<?> distributor) {
            this.send = send;
            this.sendRaw = sendRaw;
            this.distributor = distributor;
        }

        public void send(CustomPacketPayload payload) {
            send.accept(payload);
        }

        /** Forge's targets also carried plain vanilla packets (a mod sending a ClientboundSetEntityMotionPacket through a distributor). */
        public void send(net.minecraft.network.protocol.Packet<?> packet) {
            sendRaw.accept(packet);
        }

        public NetworkDirection getDirection() {
            return distributor.direction();
        }
    }

    /** The centre and radius for {@link #NEAR}. */
    public static final class TargetPoint {
        public final double x;
        public final double y;
        public final double z;
        public final double r;
        public final ResourceKey<Level> dim;
        final ServerPlayer excluded;

        public TargetPoint(double x, double y, double z, double r, ResourceKey<Level> dim) {
            this(null, x, y, z, r, dim);
        }

        public TargetPoint(ServerPlayer excluded, double x, double y, double z, double r, ResourceKey<Level> dim) {
            this.excluded = excluded;
            this.x = x;
            this.y = y;
            this.z = z;
            this.r = r;
            this.dim = dim;
        }

        public static Supplier<TargetPoint> p(double x, double y, double z, double r, ResourceKey<Level> dim) {
            TargetPoint tp = new TargetPoint(x, y, z, r, dim);
            return () -> tp;
        }
    }
}
