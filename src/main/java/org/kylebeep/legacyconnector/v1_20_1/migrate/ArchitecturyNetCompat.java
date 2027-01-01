package org.kylebeep.legacyconnector.v1_20_1.migrate;

import io.netty.buffer.Unpooled;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.kylebeep.legacyconnector.core.network.LegacyNetwork;
import org.kylebeep.legacyconnector.core.network.LegacyPayload;
import org.kylebeep.legacyconnector.util.Declared;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Packets of 1.20.1 Architectury mods. Architectury 9 sent every packet over one channel with its id inside, so a server never declared
 * the ids it sends; a mod registers its receivers in client code only. Architectury 13 gives each id a payload type of its own, which the server must
 * register too ({@code NetworkManager.registerS2CPayloadType}): a dedicated server running a 1.20.1 mod knows none of its ids, and every send failed
 * ({@code NetworkAggregator.collectPackets}: the type is null).
 * <p>
 * One id could also have a receiver on each side: Architectury 9 kept two maps, and its own {@code NetworkChannel} registers every message for both. As
 * payload types the second one is refused ("already registered") and the mod's container fails.
 * <p>
 * So a legacy mod's receivers are kept here, one map per direction as in Architectury 9, and its packets are carried by the layer's own payload
 * ({@link LegacyPayload}, family {@value #FAMILY}, the id as its channel). An id Architectury itself knows (a receiver with packet transformers, which cut
 * large packets up; the messages of its {@code SimpleNetworkManager}) still goes through Architectury. When both directions of one id bring transformers,
 * the second one is kept here without them. Each side tells the other the ids it takes when a player joins, as Architectury 9 did, for
 * {@code canServerReceive} and {@code canPlayerReceive}. Architectury is no compile dependency: it is reached by reflection.
 */
public final class ArchitecturyNetCompat {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/ArchitecturyNet");
    static final String FAMILY = "arch_s2c";
    /** The discriminator of the message that lists the ids a side takes. */
    static final int SYNC = 1;
    /** The legacy mods' receivers per direction; the value takes the packet's buffer and Architectury's {@code PacketContext}. */
    static final Map<ResourceLocation, BiConsumer<RegistryFriendlyByteBuf, Object>> C2S = new ConcurrentHashMap<>(), S2C = new ConcurrentHashMap<>();
    /** Client: what the server takes. */
    private static final Set<ResourceLocation> SERVER_TAKES = ConcurrentHashMap.newKeySet();
    /** Server: what each player's client takes. */
    private static final Map<UUID, Set<ResourceLocation>> CLIENTS_TAKE = new ConcurrentHashMap<>();
    private static volatile boolean installed;
    private static volatile Api api;
    private static volatile boolean apiFailed;

    private ArchitecturyNetCompat() {}

    /** The reflective handles, found once. */
    record Api(Map<?, ?> c2sTypes, Map<?, ?> s2cTypes, Map<?, ?> c2sReceivers, Map<?, ?> s2cReceivers, Field adaptor, Class<?> manager, Class<?> side,
            Class<?> receiver, java.lang.reflect.Constructor<?> payload, Method receive) {
        Method call(String name, Class<?>... parameters) {
            try {
                return manager.getMethod(name, parameters);
            } catch (NoSuchMethodException e) {
                throw new IllegalStateException("Architectury's NetworkManager has no " + name, e);
            }
        }
    }

    /** For tests: the Architectury the class works with. */
    static void use(Api tested) {
        api = tested;
    }

    private static Api api() {
        Api a = api;
        if (a != null || apiFailed) return a;
        synchronized (ArchitecturyNetCompat.class) {
            if (api != null || apiFailed) return api;
            try {
                ClassLoader cl = Thread.currentThread().getContextClassLoader();
                Class<?> aggregator = Class.forName("dev.architectury.impl.NetworkAggregator", true, cl);
                Class<?> manager = Class.forName("dev.architectury.networking.NetworkManager", true, cl);
                Class<?> buf = Class.forName("dev.architectury.impl.NetworkAggregator$BufCustomPacketPayload", true, cl);
                Class<?> receiver = Class.forName("dev.architectury.networking.NetworkManager$NetworkReceiver", true, cl);
                Class<?> context = Class.forName("dev.architectury.networking.NetworkManager$PacketContext", true, cl);
                Class<?> side = Class.forName("dev.architectury.networking.NetworkManager$Side", true, cl);
                Field adaptor = aggregator.getField("ADAPTOR");
                api = new Api((Map<?, ?>) aggregator.getField("C2S_TYPE").get(null), (Map<?, ?>) aggregator.getField("S2C_TYPE").get(null),
                        (Map<?, ?>) aggregator.getField("C2S_RECEIVER").get(null), (Map<?, ?>) aggregator.getField("S2C_RECEIVER").get(null), adaptor,
                        manager, side, receiver, buf.getConstructor(CustomPacketPayload.Type.class, byte[].class), receiver.getMethod("receive", Object.class, context));
            } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                apiFailed = true;
                LOG.warn("Architectury networking not found or changed ({}); 1.20.1 mods' packets cannot be sent", e.toString());
            }
            return api;
        }
    }

    /** Registers the receiving side of the layer's carrier and the exchange of the ids at a join (run on both sides). */
    public static synchronized void install() {
        if (installed) return;
        installed = true;
        LegacyNetwork.registerReceiver(FAMILY, ArchitecturyNetCompat::receive);
        if (!net.neoforged.fml.ModList.get().isLoaded("architectury")) return;
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer p && p.connection.hasChannel(LegacyPayload.TYPE)) PacketDistributor.sendToPlayer(p, ids(true));
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> CLIENTS_TAKE.remove(e.getEntity().getUUID()));
        if (FMLEnvironment.dist.isClient()) ArchitecturyNetClient.install();
    }

    static boolean toServer(Object side) {
        return ((Enum<?>) side).name().equals("C2S");
    }

    /** {@code NetworkManager.registerReceiver(side, id, receiver)} of Architectury 9. */
    public static void registerReceiver(Object side, ResourceLocation id, Object receiver) {
        registerReceiver(side, id, List.of(), receiver);
    }

    /** {@code NetworkManager.registerReceiver(side, id, transformers, receiver)} of Architectury 9. */
    public static void registerReceiver(Object side, ResourceLocation id, List<?> transformers, Object receiver) {
        Objects.requireNonNull(id, "Cannot register receiver with a null ID!");
        Objects.requireNonNull(receiver, "Cannot register a null receiver!");
        Api a = api();
        if (a == null) throw new IllegalStateException("Architectury networking is not available to register " + id);
        boolean server = toServer(side);
        boolean otherWay = server ? a.s2cTypes().containsKey(id) || S2C.containsKey(id) : a.c2sTypes().containsKey(id) || C2S.containsKey(id);
        if (transformers != null && !transformers.isEmpty() && !otherWay) {
            invokeStatic(a.call("registerReceiver", a.side(), ResourceLocation.class, List.class, a.receiver()), side, id, transformers, receiver);
            return;
        }
        own(server, id, (buf, context) -> invoke(a.receive(), receiver, buf, context));
    }

    static void own(boolean server, ResourceLocation id, BiConsumer<RegistryFriendlyByteBuf, Object> receiver) {
        (server ? C2S : S2C).put(id, receiver);
    }

    /** {@code NetworkManager.sendToPlayer(player, id, buf)} of Architectury 9. */
    public static void sendToPlayer(ServerPlayer player, ResourceLocation id, FriendlyByteBuf buf) {
        Api a = api();
        if (a != null && a.s2cTypes().containsKey(id)) {
            invokeStatic(a.call("sendToPlayer", ServerPlayer.class, ResourceLocation.class, RegistryFriendlyByteBuf.class), player, id, Round3Compat.registryBuffer(buf));
            return;
        }
        PacketDistributor.sendToPlayer(player, carrier(id, buf));
    }

    /** {@code NetworkManager.sendToPlayers(players, id, buf)} of Architectury 9. */
    public static void sendToPlayers(Iterable<ServerPlayer> players, ResourceLocation id, FriendlyByteBuf buf) {
        Api a = api();
        if (a != null && a.s2cTypes().containsKey(id)) {
            invokeStatic(a.call("sendToPlayers", Iterable.class, ResourceLocation.class, RegistryFriendlyByteBuf.class), players, id, Round3Compat.registryBuffer(buf));
            return;
        }
        LegacyPayload payload = carrier(id, buf);
        for (ServerPlayer p : players) PacketDistributor.sendToPlayer(p, payload);
    }

    /** {@code NetworkManager.sendToServer(id, buf)} of Architectury 9. */
    public static void sendToServer(ResourceLocation id, FriendlyByteBuf buf) {
        Api a = api();
        if (a != null && a.c2sTypes().containsKey(id))
            invokeStatic(a.call("sendToServer", ResourceLocation.class, RegistryFriendlyByteBuf.class), id, Round3Compat.registryBuffer(buf));
        else ArchitecturyNetClient.send(carrier(id, buf));
    }

    /** {@code NetworkManager.toPacket(side, id, buf)} of Architectury 9. */
    public static Packet<?> toPacket(Object side, ResourceLocation id, FriendlyByteBuf buf) {
        Api a = api();
        boolean server = toServer(side);
        if (a != null && (server ? a.c2sTypes() : a.s2cTypes()).containsKey(id))
            return (Packet<?>) invokeStatic(a.call("toPacket", a.side(), ResourceLocation.class, RegistryFriendlyByteBuf.class), side, id, Round3Compat.registryBuffer(buf));
        LegacyPayload payload = carrier(id, buf);
        return server ? new ServerboundCustomPayloadPacket(payload) : new ClientboundCustomPayloadPacket(payload);
    }

    /** {@code NetworkManager.toPackets(side, id, buf)} of Architectury 9. */
    public static List<Packet<?>> toPackets(Object side, ResourceLocation id, FriendlyByteBuf buf) {
        Api a = api();
        if (a != null && (toServer(side) ? a.c2sTypes() : a.s2cTypes()).containsKey(id)) {
            @SuppressWarnings("unchecked")
            List<Packet<?>> packets = (List<Packet<?>>) invokeStatic(a.call("toPackets", a.side(), ResourceLocation.class, RegistryFriendlyByteBuf.class), side, id,
                    Round3Compat.registryBuffer(buf));
            return packets;
        }
        List<Packet<?>> packets = new ArrayList<>();
        packets.add(toPacket(side, id, buf));
        return packets;
    }

    /** {@code NetworkManager.canServerReceive(id)} of Architectury 9. */
    public static boolean canServerReceive(ResourceLocation id) {
        Api a = api();
        return SERVER_TAKES.contains(id) || a != null && a.c2sTypes().containsKey(id) && (Boolean) invokeStatic(a.call("canServerReceive", ResourceLocation.class), id);
    }

    /** {@code NetworkManager.canPlayerReceive(player, id)} of Architectury 9. */
    public static boolean canPlayerReceive(ServerPlayer player, ResourceLocation id) {
        Set<ResourceLocation> takes = CLIENTS_TAKE.get(player.getUUID());
        Api a = api();
        return takes != null && takes.contains(id)
                || a != null && a.s2cTypes().containsKey(id) && (Boolean) invokeStatic(a.call("canPlayerReceive", ServerPlayer.class, ResourceLocation.class), player, id);
    }

    /** The message naming the ids this side takes: a server's C2S ones or a client's S2C ones. */
    static LegacyPayload ids(boolean server) {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        for (ResourceLocation id : (server ? C2S : S2C).keySet()) buf.writeResourceLocation(id);
        byte[] bytes = new byte[buf.readableBytes()];
        buf.readBytes(bytes);
        return new LegacyPayload(FAMILY, "", SYNC, bytes);
    }

    static Set<ResourceLocation> readIds(byte[] data) {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.wrappedBuffer(data));
        Set<ResourceLocation> ids = new HashSet<>();
        while (buf.isReadable()) ids.add(buf.readResourceLocation());
        return ids;
    }

    /** The client left its server. */
    static void leftServer() {
        SERVER_TAKES.clear();
    }

    static LegacyPayload carrier(ResourceLocation id, FriendlyByteBuf buf) {
        byte[] bytes = new byte[buf.readableBytes()];
        buf.getBytes(buf.readerIndex(), bytes);
        return new LegacyPayload(FAMILY, id.toString(), 0, bytes);
    }

    private static Object invokeStatic(Method method, Object... arguments) {
        return invoke(method, null, arguments);
    }

    private static Object invoke(Method method, Object target, Object... arguments) {
        try {
            return method.invoke(target, arguments);
        } catch (InvocationTargetException e) {
            Throwable t = e.getCause();
            if (t instanceof RuntimeException r) throw r;
            if (t instanceof Error err) throw err;
            throw new IllegalStateException(t);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }

    static void receive(LegacyPayload payload, IPayloadContext context) {
        boolean server = context.flow().isServerbound();
        if (payload.discriminator() == SYNC) {
            Set<ResourceLocation> ids = readIds(payload.data());
            if (server) {
                CLIENTS_TAKE.put(context.player().getUUID(), ids);
            } else {
                SERVER_TAKES.clear();
                SERVER_TAKES.addAll(ids);
                context.reply(ids(false));
            }
            return;
        }
        Api a = api();
        if (a == null) return;
        ResourceLocation id = ResourceLocation.tryParse(payload.channel());
        BiConsumer<RegistryFriendlyByteBuf, Object> own = id == null ? null : (server ? C2S : S2C).get(id);
        Object receiver = id == null || own != null ? null : (server ? a.c2sReceivers() : a.s2cReceivers()).get(id);
        if (own == null && receiver == null) {
            LOG.debug("No Architectury receiver for {} on this {}; packet dropped", payload.channel(), server ? "server" : "client");
            return;
        }
        try {
            Object adaptor = ((java.util.function.Supplier<?>) a.adaptor().get(null)).get();
            Method contextOf = Declared.publicMethod(adaptor.getClass(), "context", Player.class, IPayloadContext.class, boolean.class);
            contextOf.setAccessible(true);
            Object packetContext = contextOf.invoke(adaptor, context.player(), context, !server);
            if (own != null)
                own.accept(new RegistryFriendlyByteBuf(Unpooled.wrappedBuffer(payload.data()), context.player().registryAccess()), packetContext);
            else a.receive().invoke(receiver, a.payload().newInstance(new CustomPacketPayload.Type<>(id), payload.data()), packetContext);
        } catch (InvocationTargetException e) {
            LOG.error("Architectury receiver for {} failed", id, e.getCause());
        } catch (ReflectiveOperationException | RuntimeException e) {
            LOG.error("Could not hand the packet {} to its Architectury receiver", id, e);
        }
    }
}
