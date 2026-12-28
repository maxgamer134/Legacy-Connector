package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.function.IntSupplier;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Moonlight 1.20.1 {@code platform.network} over {@link LegacyLibChannel}: Moonlight's 1.21.1 build dropped {@code ChannelHandler}, {@code NetworkDir} and
 * the old {@code Message} (whose 1.21.1 namesake is a payload with a codec type), so the 1.20.1 classes live here under the old names (the loader renames
 * them, {@code lib-classes.tsv}). A mod registers each message class with a decoder over a {@code FriendlyByteBuf}; the message writes itself
 * ({@code writeToBuffer}) and handles itself with a context giving the direction and the sending player. All messages travel as the one legacy payload
 * type of {@link LegacyLibChannel}, handled on the main thread as Moonlight's 1.20.1 Forge channel did.
 */
public final class LegacyMoonlightNetwork {
    private LegacyMoonlightNetwork() {}

    /** The packet id of each registered message class, so a class registered twice (by two channels or both sides) keeps one id. */
    private static final Map<Class<?>, Identifier> IDS = new ConcurrentHashMap<>();
    private static final Map<Identifier, Class<?>> CLASSES = new ConcurrentHashMap<>();

    /** {@code network.Message} of 1.20.1. */
    public interface LegacyMlMessage {
        void writeToBuffer(FriendlyByteBuf buf);

        void handle(LegacyMlContext context);
    }

    /** {@code network.NetworkDir} of 1.20.1. */
    public enum LegacyMlDirection {
        PLAY_TO_SERVER,
        PLAY_TO_CLIENT,
        BOTH
    }

    /** {@code network.ChannelHandler.Context} of 1.20.1: the sender is the player who sent a server-bound message, null on the client (as Forge's was). */
    public interface LegacyMlContext {
        LegacyMlDirection getDirection();

        Player getSender();

        /** 1.19.2 contexts have no {@code disconnect}: they close the sender's connection (a client-bound message has no sender, nothing to close). */
        default void disconnect(Component reason) {
            if (getSender() instanceof ServerPlayer player && player.connection != null) player.connection.disconnect(reason);
        }
    }

    private record Context(LegacyMlDirection direction, ServerPlayer sender, IPayloadContext payload) implements LegacyMlContext {
        @Override
        public LegacyMlDirection getDirection() {
            return direction;
        }

        @Override
        public Player getSender() {
            return sender;
        }

        @Override
        public void disconnect(Component reason) {
            if (payload != null) payload.disconnect(reason);
            else if (sender != null) sender.connection.disconnect(reason);
        }
    }

    /** {@code network.ChannelHandler.Builder} of 1.20.1. */
    public static class LegacyMlBuilder {
        private final LegacyMlChannel channel;

        protected LegacyMlBuilder(String name) {
            this.channel = new LegacyMlChannel(name);
        }

        public <M extends LegacyMlMessage> LegacyMlBuilder register(LegacyMlDirection direction, Class<M> type, Function<FriendlyByteBuf, M> decoder) {
            channel.register(direction, type, decoder);
            return this;
        }

        /** The protocol version: all legacy library packets share one optional payload type, so it has nothing to check. */
        public LegacyMlBuilder version(int version) {
            return this;
        }

        public LegacyMlChannel build() {
            return channel;
        }
    }

    /** {@code network.ChannelHandler} of 1.20.1. */
    public static class LegacyMlChannel {
        protected final String name;

        protected LegacyMlChannel(String name) {
            this.name = name;
        }

        /** The constructor of the library's 1.18.2 builds: the subclass of a nested copy calls it. */
        protected LegacyMlChannel(Identifier id) {
            this(id.toString());
        }

        public static LegacyMlBuilder builder(String name) {
            return new LegacyMlBuilder(name);
        }

        public static LegacyMlChannel createChannel(Identifier id, int version) {
            return new LegacyMlChannel(id.toString());
        }

        public static LegacyMlChannel createChannel(Identifier id) {
            return new LegacyMlChannel(id.toString());
        }

        public static LegacyMlChannel createChannel(String modId) {
            return new LegacyMlChannel(modId);
        }

        public static LegacyMlChannel createChannel(String modId, IntSupplier version) {
            return new LegacyMlChannel(modId);
        }

        @SuppressWarnings("unchecked")
        public <M extends LegacyMlMessage> void register(LegacyMlDirection direction, Class<M> type, Function<FriendlyByteBuf, M> decoder) {
            Identifier id = idOf(name, type);
            boolean toClient = direction != LegacyMlDirection.PLAY_TO_SERVER;
            boolean toServer = direction != LegacyMlDirection.PLAY_TO_CLIENT;
            LegacyLibChannel.register(id, type, (msg, buf) -> ((LegacyMlMessage) msg).writeToBuffer(buf), buf -> decoder.apply(buf),
                    toClient ? (player, msg) -> ((LegacyMlMessage) msg).handle(new Context(LegacyMlDirection.PLAY_TO_CLIENT, null, LegacyLibChannel.current())) : null,
                    toServer ? (player, msg) -> ((LegacyMlMessage) msg).handle(new Context(LegacyMlDirection.PLAY_TO_SERVER, player, LegacyLibChannel.current())) : null);
        }

        private static LegacyLibChannel.Payload payload(LegacyMlMessage message) {
            return LegacyLibChannel.wrap(message);
        }

        public void sendToClientPlayer(ServerPlayer player, LegacyMlMessage message) {
            LegacyLibChannel.sendTo(player, payload(message));
        }

        public void sendToAllClientPlayers(LegacyMlMessage message) {
            PacketDistributor.sendToAllPlayers(payload(message));
        }

        /** Players of that level within {@code radius} of the position (Forge's {@code PacketDistributor.NEAR}); nothing on the client. */
        public void sendToAllClientPlayersInRange(Level level, BlockPos pos, double radius, LegacyMlMessage message) {
            if (level instanceof ServerLevel server) {
                PacketDistributor.sendToPlayersNear(server, null, pos.getX(), pos.getY(), pos.getZ(), radius, payload(message));
            }
        }

        public void sendToAllClientPlayersInDefaultRange(Level level, BlockPos pos, LegacyMlMessage message) {
            sendToAllClientPlayersInRange(level, pos, 64.0, message);
        }

        public void sendToAllClientPlayersInParticleRange(Level level, BlockPos pos, LegacyMlMessage message) {
            sendToAllClientPlayersInRange(level, pos, 32.0, message);
        }

        public void sendToAllClientPlayersInDistantParticleRange(Level level, BlockPos pos, LegacyMlMessage message) {
            sendToAllClientPlayersInRange(level, pos, 512.0, message);
        }

        public void sentToAllClientPlayersTrackingEntity(Entity entity, LegacyMlMessage message) {
            if (!entity.level().isClientSide()) PacketDistributor.sendToPlayersTrackingEntity(entity, payload(message));
        }

        public void sentToAllClientPlayersTrackingEntityAndSelf(Entity entity, LegacyMlMessage message) {
            if (!entity.level().isClientSide()) PacketDistributor.sendToPlayersTrackingEntityAndSelf(entity, payload(message));
        }

        public void sendToServer(LegacyMlMessage message) {
            LegacyLibChannel.sendToServer(payload(message));
        }
    }

    /**
     * The packet id of a message class: {@code legacyconnector:moonlight/<channel>/<class>}, lower case with every character an id cannot hold made
     * {@code _}. Two classes whose names fold to one id get a counter, in registration order (the same on both sides: the mod's own code registers).
     */
    static Identifier idOf(String channel, Class<?> type) {
        Identifier known = IDS.get(type);
        if (known != null) return known;
        synchronized (IDS) {
            known = IDS.get(type);
            if (known != null) return known;
            String base = "moonlight/" + clean(channel) + "/" + clean(type.getName());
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
