package org.kylebeep.legacyconnector.v1_15_2.migrate;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;

/**
 * Forge 1.15's {@code DimensionManager} (Forge 1.16 removed it: dimensions are data driven). The level lookups answer the server's level of the type;
 * 1.21.1 keeps every dimension loaded, so the unload controls have nothing to do. A mod's dimension ({@code registerDimension} with a
 * {@code ModDimension}) becomes a dimension of the layer's data pack ({@link org.kylebeep.legacyconnector.v1_15_2.world.ModDimensions1152}).
 */
public final class LegacyDimensionManager1152 {
    private LegacyDimensionManager1152() {}

    /** {@code DimensionManager.registerDimension(name, modDimension, data, hasSkyLight)}. */
    public static LegacyDimensionType1152 registerDimension(net.minecraft.resources.Identifier name,
            org.kylebeep.legacyconnector.v1_15_2.world.LegacyModDimension1152 dimension, net.minecraft.network.FriendlyByteBuf data, boolean hasSkyLight) {
        return org.kylebeep.legacyconnector.v1_15_2.world.ModDimensions1152.register(name, dimension, data, hasSkyLight);
    }

    /** {@code DimensionManager.registerOrGetDimension(...)}: the registered type of that name, else a new one. */
    public static LegacyDimensionType1152 registerOrGetDimension(net.minecraft.resources.Identifier name,
            org.kylebeep.legacyconnector.v1_15_2.world.LegacyModDimension1152 dimension, net.minecraft.network.FriendlyByteBuf data, boolean hasSkyLight) {
        LegacyDimensionType1152 known = LegacyDimensionType1152.ofMods().get(name);
        return known != null ? known : registerDimension(name, dimension, data, hasSkyLight);
    }

    /** {@code DimensionManager.fireRegister()}. */
    public static void fireRegister() {
        org.kylebeep.legacyconnector.v1_15_2.world.ModDimensions1152.fireRegister();
    }

    /** {@code DimensionManager.getRegistry()}: the registry of dimension types. */
    public static net.minecraft.core.WritableRegistry<LegacyDimensionType1152> getRegistry() {
        return (net.minecraft.core.WritableRegistry<LegacyDimensionType1152>) DimensionRegistry1152.registry();
    }

    /** {@code DimensionManager.getWorld(server, type, resetUnloadDelay, forceLoad)}: the level of the type (null when the server has none). */
    public static ServerLevel getWorld(MinecraftServer server, LegacyDimensionType1152 type, boolean resetUnloadDelay, boolean forceLoad) {
        return Dims1152.getLevel(server, type);
    }

    private static final java.util.Set<LegacyDimensionType1152> KEPT = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /** {@code DimensionManager.keepLoaded(type, keep)}: whether that changed the mod's request (every level stays loaded in 1.21.1 either way). */
    public static boolean keepLoaded(LegacyDimensionType1152 type, boolean keep) {
        return keep ? KEPT.add(type) : KEPT.remove(type);
    }

    /** {@code DimensionManager.keepLoaded(type)}. */
    public static void keepLoaded(LegacyDimensionType1152 type) {}

    /** {@code DimensionManager.isKeepLoaded(type)}. */
    public static boolean isKeepLoaded(LegacyDimensionType1152 type) {
        return true;
    }

    /** {@code DimensionManager.unloadWorld(level)}: not done (1.21.1 levels live as long as the server). */
    public static void unloadWorld(ServerLevel level) {}
}
