package org.kylebeep.legacyconnector.v1_20_1.migrate;

import io.netty.buffer.Unpooled;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.Packet;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.fml.loading.FMLEnvironment;

/**
 * The instance methods of Architectury 9's {@code NetworkChannel}, for 1.20.1 mods. Architectury 13 still has the class, but its {@code register} asks its own
 * {@code NetworkManager} for a receiver on each side of one id, which 13 refuses on a client, and its sends to players need a type a dedicated server never
 * declares. The same steps go through {@link ArchitecturyNetCompat} here. The channel is Architectury's own object, passed as Object.
 */
public final class ArchitecturyChannelCompat {
    /** One message class of a channel. */
    record Message(ResourceLocation id, BiConsumer<Object, FriendlyByteBuf> encoder) {}

    /** Per channel object (the class has no equals of its own). */
    private static final Map<Object, Map<Class<?>, Message>> CHANNELS = Collections.synchronizedMap(new WeakHashMap<>());

    private ArchitecturyChannelCompat() {}

    private static Map<Class<?>, Message> messages(Object channel) {
        return CHANNELS.computeIfAbsent(channel, c -> new ConcurrentHashMap<>());
    }

    private static ResourceLocation idOf(Object channel) {
        try {
            Field id = channel.getClass().getDeclaredField("id");
            id.setAccessible(true);
            return (ResourceLocation) id.get(channel);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Architectury's NetworkChannel has no id", e);
        }
    }

    public static void register(Object channel, Class<?> type, BiConsumer<Object, FriendlyByteBuf> encoder, Function<FriendlyByteBuf, Object> decoder,
            BiConsumer<Object, Supplier<Object>> consumer) {
        register(channel, type, encoder, decoder, consumer, FMLEnvironment.dist.isClient());
    }

    static void register(Object channel, Class<?> type, BiConsumer<Object, FriendlyByteBuf> encoder, Function<FriendlyByteBuf, Object> decoder,
            BiConsumer<Object, Supplier<Object>> consumer, boolean client) {
        String name = UUID.nameUUIDFromBytes(type.getName().getBytes(StandardCharsets.UTF_8)).toString().replace("-", "");
        ResourceLocation id = ResourceLocation.parse(idOf(channel) + "/" + name);
        messages(channel).put(type, new Message(id, encoder));
        ArchitecturyNetCompat.own(true, id, (buf, context) -> consumer.accept(decoder.apply(buf), () -> context));
        if (client) ArchitecturyNetCompat.own(false, id, (buf, context) -> consumer.accept(decoder.apply(buf), () -> context));
    }

    private static Message messageOf(Object channel, Object message) {
        return Objects.requireNonNull(messages(channel).get(message.getClass()), "Unknown message type! " + message);
    }

    private static FriendlyByteBuf encode(Message type, Object message) {
        FriendlyByteBuf buf = Round3Compat.registryBuffer(new FriendlyByteBuf(Unpooled.buffer()));
        type.encoder().accept(message, buf);
        return buf;
    }

    public static Packet<?> toPacket(Object channel, Object side, Object message) {
        Message type = messageOf(channel, message);
        return ArchitecturyNetCompat.toPacket(side, type.id(), encode(type, message));
    }

    public static void sendToPlayer(Object channel, ServerPlayer player, Object message) {
        Objects.requireNonNull(player, "Unable to send packet to a 'null' player!");
        Message type = messageOf(channel, message);
        ArchitecturyNetCompat.sendToPlayer(player, type.id(), encode(type, message));
    }

    public static void sendToPlayers(Object channel, Iterable<ServerPlayer> players, Object message) {
        Message type = messageOf(channel, message);
        ArchitecturyNetCompat.sendToPlayers(players, type.id(), encode(type, message));
    }

    public static void sendToServer(Object channel, Object message) {
        Message type = messageOf(channel, message);
        ArchitecturyNetCompat.sendToServer(type.id(), encode(type, message));
    }

    public static boolean canServerReceive(Object channel, Class<?> type) {
        return ArchitecturyNetCompat.canServerReceive(messages(channel).get(type).id());
    }

    public static boolean canPlayerReceive(Object channel, ServerPlayer player, Class<?> type) {
        return ArchitecturyNetCompat.canPlayerReceive(player, messages(channel).get(type).id());
    }
}
