package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;
import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.kylebeep.legacyconnector.core.network.PacketFailures;

/**
 * One NeoForge payload type that carries every packet of the networking APIs of 1.20.1 libraries whose 1.21.1 build moved to payload types (Balm's
 * {@code registerClientboundPacket(id, class, encoder, decoder, handler)}, Resourceful Lib's {@code NetworkChannel}). A legacy mod registers packets by
 * id with encode/decode functions over a {@code FriendlyByteBuf}; the payload writes the id and the bytes the mod's own encoder produced and decodes with the
 * decoder registered under that id, so the mod's packet classes, codecs and handlers run as written. The library's own 1.21.1 networking is not involved
 * (its payload types have a different shape and the legacy classes are no {@code CustomPacketPayload}).
 */
public final class LegacyLibChannel {
    public static final CustomPacketPayload.Type<Payload> TYPE = new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath("legacyconnector", "lib_packets"));

    /** A registered packet: how to write, read and handle it; a handler is null in the direction the packet does not travel. */
    private record Reg(ResourceLocation id, Class<?> type, BiConsumer<Object, FriendlyByteBuf> encoder, Function<FriendlyByteBuf, Object> decoder,
            BiConsumer<Player, Object> onClient, BiConsumer<ServerPlayer, Object> onServer) {}

    private static final Map<ResourceLocation, Reg> BY_ID = new ConcurrentHashMap<>();
    private static final Map<Class<?>, Reg> BY_CLASS = new ConcurrentHashMap<>();
    private static final ThreadLocal<IPayloadContext> REPLY = new ThreadLocal<>();

    private LegacyLibChannel() {}

    /**
     * A packet in transit. {@code sent}: what the mod's encoder wrote when the packet was sent, or null for one that was received. The 1.20.1 builds of these
     * libraries sent over Forge's {@code SimpleChannel}, whose send encoded the message at once, on the sender's thread; the receiver always decoded
     * its own copy. 1.21.1 encodes a payload on the network thread: a stack held by a client in single player was written there with the server's
     * registries, which do not know the client's enchantment holders, and the connection was closed ("Failed to encode packet"). {@code message} is the
     * mod's packet object.
     */
    public record Payload(ResourceLocation id, Object message, byte[] sent) implements CustomPacketPayload, org.kylebeep.legacyconnector.core.network.OldModPayload {
        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }

        @Override
        public String shownChannel() {
            return id.getNamespace();
        }
    }

    // ---- registration ---------------------------------------------------------------------------------------------------

    /** Balm's {@code registerClientboundPacket(id, class, encoder, decoder, handler)}. */
    @SuppressWarnings("unchecked")
    public static <T> void registerClientbound(ResourceLocation id, Class<T> type, BiConsumer<T, FriendlyByteBuf> encoder, Function<FriendlyByteBuf, T> decoder,
            BiConsumer<Player, T> handler) {
        add(new Reg(id, type, (BiConsumer<Object, FriendlyByteBuf>) (BiConsumer<?, FriendlyByteBuf>) encoder, (Function<FriendlyByteBuf, Object>) decoder,
                (BiConsumer<Player, Object>) handler, null));
    }

    /** Balm's {@code registerServerboundPacket(id, class, encoder, decoder, handler)}. */
    @SuppressWarnings("unchecked")
    public static <T> void registerServerbound(ResourceLocation id, Class<T> type, BiConsumer<T, FriendlyByteBuf> encoder, Function<FriendlyByteBuf, T> decoder,
            BiConsumer<ServerPlayer, T> handler) {
        add(new Reg(id, type, (BiConsumer<Object, FriendlyByteBuf>) (BiConsumer<?, FriendlyByteBuf>) encoder, (Function<FriendlyByteBuf, Object>) decoder,
                null, (BiConsumer<ServerPlayer, Object>) handler));
    }

    /** A packet that travels either way (Resourceful Lib registers each direction on its own, with its own handler). */
    public static void register(ResourceLocation id, Class<?> type, BiConsumer<Object, FriendlyByteBuf> encoder, Function<FriendlyByteBuf, Object> decoder,
            BiConsumer<Player, Object> onClient, BiConsumer<ServerPlayer, Object> onServer) {
        Reg old = BY_ID.get(id);
        if (old != null) {
            onClient = onClient != null ? onClient : old.onClient;
            onServer = onServer != null ? onServer : old.onServer;
        }
        add(new Reg(id, type, encoder, decoder, onClient, onServer));
    }

    private static void add(Reg r) {
        Reg old = BY_ID.get(r.id);
        if (old != null && old.type == r.type) {
            r = new Reg(r.id, r.type, r.encoder, r.decoder, r.onClient != null ? r.onClient : old.onClient, r.onServer != null ? r.onServer : old.onServer);
        }
        BY_ID.put(r.id, r);
        BY_CLASS.put(r.type, r);
    }

    private static Reg regOf(Object message) {
        for (Class<?> c = message.getClass(); c != null; c = c.getSuperclass()) {
            Reg r = BY_CLASS.get(c);
            if (r != null) return r;
        }
        throw new IllegalArgumentException("Packet " + message.getClass().getName() + " was not registered on a legacy library network");
    }

    /** The payload of a packet object (for a packet that is registered by class). */
    public static Payload wrap(Object message) {
        return encoded(regOf(message), message);
    }

    /** The payload of a packet object registered under {@code id}. */
    public static Payload wrap(ResourceLocation id, Object message) {
        Reg r = BY_ID.get(id);
        if (r == null) throw new IllegalArgumentException("Packet " + id + " was not registered on a legacy library network");
        return encoded(r, message);
    }

    /** The packet with the bytes the mod's encoder writes now, on the sender's thread and with that side's registries (see {@link Payload}). */
    private static Payload encoded(Reg r, Object message) {
        RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(io.netty.buffer.Unpooled.buffer(), MigrateContext.registries());
        try {
            step(PacketFailures.Step.WRITE, r, () -> {
                r.encoder.accept(message, buf);
                return null;
            });
            byte[] bytes = new byte[buf.readableBytes()];
            buf.readBytes(bytes);
            return new Payload(r.id, message, bytes);
        } finally {
            buf.release();
        }
    }

    /** What the receiver gets: a packet object of its own, also where a memory connection hands over the sender's payload without writing it. */
    static Object received(Payload p, net.minecraft.core.RegistryAccess registries) {
        if (p.sent == null) return p.message;
        Reg r = BY_ID.get(p.id);
        return step(PacketFailures.Step.READ, r, () -> r.decoder.apply(new RegistryFriendlyByteBuf(io.netty.buffer.Unpooled.wrappedBuffer(p.sent), registries)));
    }

    /** The mod's own code for a packet; its failure is reported with the mod and the packet's class before it goes on. */
    private static Object step(PacketFailures.Step step, Reg r, java.util.function.Supplier<Object> work) {
        try {
            return work.get();
        } catch (RuntimeException | Error e) {
            PacketFailures.failed(step, null, r.type, r.id.toString(), e);
            throw e;
        }
    }

    // ---- sending --------------------------------------------------------------------------------------------------------

    public static void sendTo(Player player, Payload p) {
        if (player instanceof ServerPlayer sp) PacketDistributor.sendToPlayer(sp, p);
    }

    public static void sendToTracking(ServerLevel level, BlockPos pos, Payload p) {
        PacketDistributor.sendToPlayersTrackingChunk(level, new ChunkPos(pos), p);
    }

    public static void sendToTracking(Entity entity, Payload p) {
        PacketDistributor.sendToPlayersTrackingEntity(entity, p);
    }

    public static void sendToAll(MinecraftServer server, Payload p) {
        PacketDistributor.sendToAllPlayers(p);
    }

    public static void sendToServer(Payload p) {
        PacketDistributor.sendToServer(p);
    }

    /** The NeoForge context of the packet being handled on this thread, or null outside a handler (a library context's {@code disconnect}). */
    public static IPayloadContext current() {
        return REPLY.get();
    }

    /** The answer to the packet being handled (Balm's {@code reply}). */
    public static void reply(Payload p) {
        IPayloadContext ctx = REPLY.get();
        if (ctx == null) throw new IllegalStateException("reply() outside a packet handler");
        ctx.reply(p);
    }

    // ---- NeoForge ---------------------------------------------------------------------------------------------------------

    private static final StreamCodec<RegistryFriendlyByteBuf, Payload> CODEC = StreamCodec.of(LegacyLibChannel::encode, LegacyLibChannel::decode);

    private static void encode(RegistryFriendlyByteBuf buf, Payload p) {
        buf.writeResourceLocation(p.id);
        buf.writeBytes(p.sent);
    }

    private static Payload decode(RegistryFriendlyByteBuf buf) {
        ResourceLocation id = buf.readResourceLocation();
        Reg r = BY_ID.get(id);
        if (r == null) throw new IllegalStateException("Unknown legacy library packet " + id);
        // the 1.20.1 libraries handed the decoder the payload's own buffer: bytes it left unread were dropped with it, where 1.21.1 rejects the packet
        RegistryFriendlyByteBuf view = new RegistryFriendlyByteBuf(buf.readSlice(buf.readableBytes()), buf.registryAccess());
        return new Payload(id, step(PacketFailures.Step.READ, r, () -> r.decoder.apply(view)), null);
    }

    private static void handle(Payload p, IPayloadContext ctx) {
        Reg r = BY_ID.get(p.id);
        if (r == null) return;
        Object message = received(p, ctx.player().registryAccess());
        REPLY.set(ctx);
        try {
            if (ctx.flow().isServerbound()) {
                if (r.onServer != null && ctx.player() instanceof ServerPlayer sp) r.onServer.accept(sp, message);
            } else if (r.onClient != null) {
                r.onClient.accept(ctx.player(), message);
            }
        } catch (RuntimeException | Error e) {
            PacketFailures.failed(PacketFailures.Step.HANDLE, null, r.type, r.id.toString(), e);
            throw e;
        } finally {
            REPLY.remove();
        }
    }

    /** Called by the runtime on {@link RegisterPayloadHandlersEvent}. */
    public static void registerAll(RegisterPayloadHandlersEvent event) {
        event.registrar("1").optional().playBidirectional(TYPE, CODEC, LegacyLibChannel::handle);
    }
}
