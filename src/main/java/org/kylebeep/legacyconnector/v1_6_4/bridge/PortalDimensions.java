package org.kylebeep.legacyconnector.v1_6_4.bridge;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayerMP;
import legacyconnector.v1_7_10.net.minecraft.server.MinecraftServer;
import legacyconnector.v1_7_10.net.minecraft.world.Teleporter;
import legacyconnector.v1_7_10.net.minecraft.world.WorldProvider;
import legacyconnector.v1_7_10.net.minecraftforge.common.DimensionManager;
import org.kylebeep.legacyconnector.util.Declared;
import org.kylebeep.legacyconnector.v1_7_10.bridge.DimensionBridge;
import org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Dimensions of 1.0 to 1.2.5 mods that knew no server: a client library kept a table from a number to a provider class ({@code DimensionBase.providerMap}) and its portal
 * replaced the client's world. The loader ({@code DimensionTables}) calls {@link #register} where the table is filled and {@link #use} for the portal, so the
 * dimension is one of the server's, like a Forge mod's, and the server moves the player.
 */
public final class PortalDimensions {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Dimensions");
    private static final Set<String> WARNED = ConcurrentHashMap.newKeySet();
    /** Dimension to the teleporter the mod wrote into the server's journey ({@code EditedDimensions} of the loader). */
    private static final java.util.Map<Integer, Class<?>> TELEPORTERS = new ConcurrentHashMap<>();

    private PortalDimensions() {}

    /** A table entry: number and provider class. The three dimensions of the game itself stay the game's. */
    public static void register(int number, Class<?> provider) {
        if (number >= -1 && number <= 1 || provider == null || !WorldProvider.class.isAssignableFrom(provider)) return;
        if (DimensionManager.mcc$modDimensions().containsValue(provider)) return;
        try {
            if (!DimensionManager.registerProviderType(number, provider, false)) {
                LOG.warn("Dimension {} of {} is not registered: the number is taken", number, provider.getName());
                return;
            }
            DimensionManager.registerDimension(number, number);
            LOG.info("Dimension {} ({}) is registered on the server", number, provider.getSimpleName());
        } catch (RuntimeException | LinkageError e) {
            LOG.warn("Dimension {} of {} could not be registered: {}", number, provider.getName(), e.toString());
        }
    }

    /** The same for a dimension whose journeys, there and back, use a teleporter of the mod; null for none. */
    public static void register(int number, Class<?> provider, Class<?> teleporter) {
        register(number, provider);
        if (teleporter != null && DimensionManager.mcc$modDimensions().get(number) == provider) TELEPORTERS.put(number, teleporter);
    }

    /** The teleporter of {@link #register(int, Class, Class)} for a journey between two dimensions, new for every trip; null when neither has one. */
    public static Teleporter between(int from, int to) {
        if (TELEPORTERS.isEmpty()) return null;
        Class<?> cls = TELEPORTERS.getOrDefault(to, TELEPORTERS.get(from));
        return cls == null ? null : teleporter(cls);
    }

    /** The dimension a provider class is registered for (its own field may name another one), else {@code otherwise}. */
    public static int idOf(Class<?> provider, int otherwise) {
        if (provider == null) return otherwise;
        for (var e : DimensionManager.mcc$modDimensions().entrySet()) if (e.getValue() == provider) return e.getKey();
        return otherwise;
    }

    /** The library's portal: to the dimension, or back to the overworld from it. Client thread. */
    public static void use(int number, Class<?> provider) {
        use(number, provider, null);
    }

    /** The same with the class of the dimension's teleporter, which finds or builds the portal at the other end, in both directions. */
    public static void use(int number, Class<?> provider, Class<?> teleporter) {
        Client.use(idOf(provider, number), teleporter);
    }

    /** Sends the client's own player to a dimension. Client thread. */
    public static void travel(int dimension) {
        Client.travel(dimension, () -> null);
    }

    /** Sends the client's own player to a dimension with a teleporter the mod made (Forge 1.2.5's {@code usePortal}); null for none. Client thread. */
    public static void travel(int dimension, Teleporter teleporter) {
        Client.travel(dimension, () -> teleporter);
    }

    /** A portal block asks every tick the player stands in it. */
    private static void warnOnce(String text) {
        if (WARNED.add(text)) LOG.warn(text);
    }

    /** A teleporter as the library made it, new for every trip; null when there is none or it cannot be made. */
    static Teleporter teleporter(Class<?> cls) {
        if (cls == null || cls == Teleporter.class || !Teleporter.class.isAssignableFrom(cls)) return null; // the game's own built a nether portal
        try {
            var made = Declared.constructor(cls);
            made.setAccessible(true);
            return (Teleporter) made.newInstance();
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            warnOnce("The teleporter " + cls.getName() + " cannot be made, the player arrives without a portal: " + e);
            return null;
        }
    }

    private static final class Client {
        static void use(int dimension, Class<?> teleporter) {
            var level = net.minecraft.client.Minecraft.getInstance().level;
            var player = net.minecraft.client.Minecraft.getInstance().player;
            if (level == null || player == null) return;
            int here = WorldProvider.mcc$internalId(level.dimension());
            travel(here == dimension ? 0 : dimension, () -> teleporter(teleporter));
        }

        static void travel(int dimension, java.util.function.Supplier<Teleporter> teleporter) {
            var game = net.minecraft.client.Minecraft.getInstance();
            if (game.player == null) return;
            var server = game.getSingleplayerServer();
            if (server == null) {
                warnOnce("A mod asked for dimension " + dimension + " on the client of a remote server, which alone can move the player: ignored");
                return;
            }
            java.util.UUID id = game.player.getUUID();
            server.execute(() -> {
                var player = server.getPlayerList().getPlayer(id);
                if (player == null || !player.isAlive()) return;
                var target = DimensionBridge.level(server, dimension);
                if (target == null) {
                    warnOnce("A mod sent the player to dimension " + dimension + ", which is registered nowhere: the player stays");
                    return;
                }
                if (target == player.serverLevel()) return;
                Teleporter portal = teleporter.get();
                if (portal == null || !(EntityBridge.wrap(player) instanceof EntityPlayerMP legacy)) {
                    EntityBridge.moveToDimension(EntityBridge.wrap(player), dimension);
                    return;
                }
                MinecraftServer.mcc$wrap(server).getConfigurationManager().transferPlayerToDimension(legacy, dimension, portal);
                if (player.serverLevel() != target) return;
                if (!player.serverLevel().noCollision(player)) {
                    // no portal was built (or the teleporter failed): not left in the rock
                    var spot = EntityBridge.safeSpot(target, player.blockPosition());
                    player.teleportTo(target, spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, player.getYRot(), player.getXRot());
                }
            });
        }
    }
}
