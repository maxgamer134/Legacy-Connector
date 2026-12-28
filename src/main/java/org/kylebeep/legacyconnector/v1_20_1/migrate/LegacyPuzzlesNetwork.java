package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ServerGamePacketListener;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

/**
 * PuzzlesLib 8 (1.20.1) {@code network.v2} over {@link LegacyLibChannel}. PuzzlesLib's 1.21.1 build dropped {@code NetworkHandlerV2} and
 * {@code MessageDirection}, and its {@code MessageV2} no longer travels on its own, so the loader renames the three v2 types to the nested types here
 * ({@code lib-classes.tsv}). A message writes and reads itself and makes its own handler, which gets the receiving player and the game instance (the
 * client's {@code Minecraft} or the {@code MinecraftServer}), on the main thread as PuzzlesLib's Forge channel ran it.
 */
public final class LegacyPuzzlesNetwork {
    private LegacyPuzzlesNetwork() {}

    private static final Map<Class<?>, Identifier> IDS = new ConcurrentHashMap<>();
    private static final Map<Identifier, Class<?>> CLASSES = new ConcurrentHashMap<>();

    /** {@code network.v2.MessageV2}. */
    public interface MessageV2<T extends MessageV2<T>> {
        void write(FriendlyByteBuf buf);

        void read(FriendlyByteBuf buf);

        MessageHandler<T> makeHandler();

        /** {@code network.v2.MessageV2.MessageHandler}. */
        abstract class MessageHandler<T extends MessageV2<T>> {
            public MessageHandler() {}

            public abstract void handle(T message, Player player, Object gameInstance);
        }
    }

    /** {@code network.v2.MessageDirection}. */
    public enum MessageDirection {
        TO_CLIENT,
        TO_SERVER
    }

    /** {@code network.v2.NetworkHandlerV2}. */
    public interface NetworkHandlerV2 {
        static NetworkHandlerV2 build(String modId) {
            return build(modId, "play");
        }

        static NetworkHandlerV2 build(String modId, String context) {
            return new Handler(modId + "/" + context);
        }

        /** The two flags (clients and servers may lack the channel) mean nothing here: every legacy library packet is one optional payload type. */
        static NetworkHandlerV2 build(String modId, boolean clientAcceptsVanillaOrMissing, boolean serverAcceptsVanillaOrMissing) {
            return build(modId);
        }

        static NetworkHandlerV2 build(String modId, String context, boolean clientAcceptsVanillaOrMissing, boolean serverAcceptsVanillaOrMissing) {
            return build(modId, context);
        }

        <T extends MessageV2<T>> void register(Class<? extends T> type, Supplier<T> factory, MessageDirection direction);

        <T extends MessageV2<T>> NetworkHandlerV2 registerClientbound(Class<T> type);

        <T extends MessageV2<T>> NetworkHandlerV2 registerServerbound(Class<T> type);

        @SuppressWarnings({"unchecked", "rawtypes"})
        default Packet<ServerGamePacketListener> toServerboundPacket(MessageV2<?> message) {
            return (Packet) new ServerboundCustomPayloadPacket(LegacyLibChannel.wrap(message));
        }

        @SuppressWarnings({"unchecked", "rawtypes"})
        default Packet<ClientGamePacketListener> toClientboundPacket(MessageV2<?> message) {
            return (Packet) new ClientboundCustomPayloadPacket(LegacyLibChannel.wrap(message));
        }

        default void sendToServer(MessageV2<?> message) {
            LegacyLibChannel.sendToServer(LegacyLibChannel.wrap(message));
        }

        default void sendTo(MessageV2<?> message, ServerPlayer player) {
            LegacyLibChannel.sendTo(player, LegacyLibChannel.wrap(message));
        }

        default void sendToAll(MessageV2<?> message) {
            PacketDistributor.sendToAllPlayers(LegacyLibChannel.wrap(message));
        }

        default void sendToAllExcept(MessageV2<?> message, ServerPlayer exclude) {
            MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
            if (server == null) return;
            LegacyLibChannel.Payload payload = LegacyLibChannel.wrap(message);
            for (ServerPlayer player : server.getPlayerList().getPlayers()) if (player != exclude) PacketDistributor.sendToPlayer(player, payload);
        }

        default void sendToAllNear(MessageV2<?> message, BlockPos pos, Level level) {
            sendToAllNear(message, pos.getX(), pos.getY(), pos.getZ(), 64.0, level);
        }

        default void sendToAllNear(MessageV2<?> message, double x, double y, double z, double distance, Level level) {
            sendToAllNearExcept(message, null, x, y, z, distance, level);
        }

        default void sendToAllNearExcept(MessageV2<?> message, ServerPlayer exclude, double x, double y, double z, double distance, Level level) {
            if (level instanceof ServerLevel server) PacketDistributor.sendToPlayersNear(server, exclude, x, y, z, distance, LegacyLibChannel.wrap(message));
        }

        default void sendToAllTracking(MessageV2<?> message, Entity entity) {
            if (!entity.level().isClientSide()) PacketDistributor.sendToPlayersTrackingEntity(entity, LegacyLibChannel.wrap(message));
        }

        default void sendToAllTrackingAndSelf(MessageV2<?> message, Entity entity) {
            if (!entity.level().isClientSide()) PacketDistributor.sendToPlayersTrackingEntityAndSelf(entity, LegacyLibChannel.wrap(message));
        }

        default void sendToDimension(MessageV2<?> message, Level level) {
            if (level instanceof ServerLevel server) PacketDistributor.sendToPlayersInDimension(server, LegacyLibChannel.wrap(message));
        }

        default void sendToDimension(MessageV2<?> message, ResourceKey<Level> dimension) {
            MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
            ServerLevel level = server == null ? null : server.getLevel(dimension);
            if (level != null) sendToDimension(message, level);
        }
    }

    record Handler(String channel) implements NetworkHandlerV2 {
        @Override
        @SuppressWarnings({"unchecked", "rawtypes"})
        public <T extends MessageV2<T>> void register(Class<? extends T> type, Supplier<T> factory, MessageDirection direction) {
            Identifier id = idOf(channel, type);
            boolean toClient = direction == MessageDirection.TO_CLIENT;
            LegacyLibChannel.register(id, type, (message, buf) -> ((MessageV2) message).write(buf), buf -> {
                        MessageV2 message = factory.get();
                        message.read(buf);
                        return message;
                    },
                    toClient ? (player, message) -> handle((MessageV2) message, player, clientGame()) : null,
                    toClient ? null : (player, message) -> handle((MessageV2) message, player, player.level().getServer()));
        }

        @Override
        public <T extends MessageV2<T>> NetworkHandlerV2 registerClientbound(Class<T> type) {
            register(type, () -> newMessage(type), MessageDirection.TO_CLIENT);
            return this;
        }

        @Override
        public <T extends MessageV2<T>> NetworkHandlerV2 registerServerbound(Class<T> type) {
            register(type, () -> newMessage(type), MessageDirection.TO_SERVER);
            return this;
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void handle(MessageV2 message, Player player, Object gameInstance) {
        message.makeHandler().handle(message, player, gameInstance);
    }

    /** The client game; only reached in a client-bound handler, so a dedicated server never loads the client class. */
    private static Object clientGame() {
        return net.minecraft.client.Minecraft.getInstance();
    }

    private static <T> T newMessage(Class<T> type) {
        try {
            var constructor = type.getDeclaredConstructor();
            constructor.setAccessible(true);
            return constructor.newInstance();
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Message " + type.getName() + " has no constructor without arguments", e);
        }
    }

    /**
     * The packet id of a message class: {@code legacyconnector:puzzleslib/<mod>/<context>/<class>}, lower case with every character an id cannot hold
     * made {@code _}. Two classes whose names fold to one id get a counter, in registration order (the same on both sides: the mod's own code registers).
     */
    static Identifier idOf(String channel, Class<?> type) {
        Identifier known = IDS.get(type);
        if (known != null) return known;
        synchronized (IDS) {
            known = IDS.get(type);
            if (known != null) return known;
            String base = "puzzleslib/" + clean(channel) + "/" + clean(type.getName());
            Identifier id = Identifier.fromNamespaceAndPath("legacyconnector", base);
            for (int n = 2; CLASSES.containsKey(id); n++) id = Identifier.fromNamespaceAndPath("legacyconnector", base + "_" + n);
            IDS.put(type, id);
            CLASSES.put(id, type);
            return id;
        }
    }

    private static String clean(String s) {
        StringBuilder b = new StringBuilder(s.length());
        for (char c : s.toLowerCase(Locale.ROOT).toCharArray()) b.append(Identifier.validPathChar(c) ? c : '_');
        return b.toString();
    }
}
