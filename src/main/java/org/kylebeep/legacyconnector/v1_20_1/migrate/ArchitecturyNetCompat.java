package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.Map;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.kylebeep.legacyconnector.core.network.LegacyNetwork;
import org.kylebeep.legacyconnector.core.network.LegacyPayload;
import org.kylebeep.legacyconnector.util.Declared;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Server-to-client packets of 1.20.1 Architectury mods. Architectury 9 sent every packet over one channel with its id inside, so a server never declared
 * the ids it sends; a mod registers its receivers in client code only. Architectury 13 gives each id a payload type of its own, which the server must
 * register too ({@code NetworkManager.registerS2CPayloadType}): a dedicated server running a 1.20.1 mod knows none of its ids, and every send failed
 * ({@code NetworkAggregator.collectPackets}: the type is null).
 * <p>
 * A send whose id Architectury knows goes through Architectury as before (a client or a server where a mod declared it). Any other one is carried by the
 * layer's own payload ({@link LegacyPayload}, family {@value #FAMILY}, the id as its channel) and, on the client, handed to the receiver the mod registered
 * there with Architectury, the way Architectury's own handler hands it over. Architectury's packet transformers (packet splitting) are not applied on that
 * path; 1.20.1 mods registered receivers without them. Architectury is no compile dependency: it is reached by reflection.
 */
public final class ArchitecturyNetCompat {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/ArchitecturyNet");
    static final String FAMILY = "arch_s2c";
    private static volatile boolean installed;
    private static volatile Api api;
    private static volatile boolean apiFailed;

    private ArchitecturyNetCompat() {}

    /** The reflective handles, found once. */
    private record Api(Map<?, ?> s2cTypes, Map<?, ?> s2cReceivers, Field adaptor, Method sendToPlayer, Method sendToPlayers,
            java.lang.reflect.Constructor<?> payload, Method receive) {}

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
                Field adaptor = aggregator.getField("ADAPTOR");
                api = new Api((Map<?, ?>) aggregator.getField("S2C_TYPE").get(null), (Map<?, ?>) aggregator.getField("S2C_RECEIVER").get(null), adaptor,
                        manager.getMethod("sendToPlayer", ServerPlayer.class, ResourceLocation.class, RegistryFriendlyByteBuf.class),
                        manager.getMethod("sendToPlayers", Iterable.class, ResourceLocation.class, RegistryFriendlyByteBuf.class),
                        buf.getConstructor(CustomPacketPayload.Type.class, byte[].class), receiver.getMethod("receive", Object.class, context));
            } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                apiFailed = true;
                LOG.warn("Architectury networking not found or changed ({}); 1.20.1 mods' packets to clients go through Architectury unchanged", e.toString());
            }
            return api;
        }
    }

    /** Registers the client side of the layer's carrier (run on both sides; only clientbound messages are handled). */
    public static synchronized void install() {
        if (installed) return;
        installed = true;
        LegacyNetwork.registerReceiver(FAMILY, ArchitecturyNetCompat::receive);
    }

    /** {@code NetworkManager.sendToPlayer(player, id, buf)} of Architectury 9. */
    public static void sendToPlayer(ServerPlayer player, ResourceLocation id, FriendlyByteBuf buf) {
        Api a = api();
        if (a == null || a.s2cTypes().containsKey(id)) {
            invoke(a, a == null ? null : a.sendToPlayer(), player, id, buf);
            return;
        }
        PacketDistributor.sendToPlayer(player, carrier(id, buf));
    }

    /** {@code NetworkManager.sendToPlayers(players, id, buf)} of Architectury 9. */
    public static void sendToPlayers(Iterable<ServerPlayer> players, ResourceLocation id, FriendlyByteBuf buf) {
        Api a = api();
        if (a == null || a.s2cTypes().containsKey(id)) {
            invoke(a, a == null ? null : a.sendToPlayers(), players, id, buf);
            return;
        }
        LegacyPayload payload = carrier(id, buf);
        for (ServerPlayer p : players) PacketDistributor.sendToPlayer(p, payload);
    }

    static LegacyPayload carrier(ResourceLocation id, FriendlyByteBuf buf) {
        byte[] bytes = new byte[buf.readableBytes()];
        buf.getBytes(buf.readerIndex(), bytes);
        return new LegacyPayload(FAMILY, id.toString(), 0, bytes);
    }

    private static void invoke(Api a, Method send, Object to, ResourceLocation id, FriendlyByteBuf buf) {
        if (a == null) throw new IllegalStateException("Architectury networking is not available to send " + id);
        try {
            send.invoke(null, to, id, Round3Compat.registryBuffer(buf));
        } catch (InvocationTargetException e) {
            Throwable t = e.getCause();
            if (t instanceof RuntimeException r) throw r;
            if (t instanceof Error err) throw err;
            throw new IllegalStateException(t);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void receive(LegacyPayload payload, IPayloadContext context) {
        if (!context.flow().isClientbound()) return;
        Api a = api();
        if (a == null) return;
        ResourceLocation id = ResourceLocation.tryParse(payload.channel());
        Object receiver = id == null ? null : a.s2cReceivers().get(id);
        if (receiver == null) {
            LOG.debug("No Architectury receiver for {} on this client; packet dropped", payload.channel());
            return;
        }
        try {
            Object adaptor = ((java.util.function.Supplier<?>) a.adaptor().get(null)).get();
            Method contextOf = Declared.publicMethod(adaptor.getClass(), "context", Player.class, IPayloadContext.class, boolean.class);
            contextOf.setAccessible(true);
            Object packetContext = contextOf.invoke(adaptor, context.player(), context, true);
            Object buf = a.payload().newInstance(new CustomPacketPayload.Type<>(id), payload.data());
            a.receive().invoke(receiver, buf, packetContext);
        } catch (InvocationTargetException e) {
            LOG.error("Architectury receiver for {} failed", id, e.getCause());
        } catch (ReflectiveOperationException | RuntimeException e) {
            LOG.error("Could not hand the packet {} to its Architectury receiver", id, e);
        }
    }
}
