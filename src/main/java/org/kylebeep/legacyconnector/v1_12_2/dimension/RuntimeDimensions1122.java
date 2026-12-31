package org.kylebeep.legacyconnector.v1_12_2.dimension;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import legacyconnector.v1_12_2.net.minecraftforge.common.DimensionManager;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.dimension.LevelStem;
import org.kylebeep.legacyconnector.core.LevelUnloads;
import org.kylebeep.legacyconnector.core.RuntimeLevels;
import org.kylebeep.legacyconnector.util.Declared;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Levels for 1.12.2 mod dimensions registered once the server runs. Galacticraft registers its planets in
 * {@code FMLServerStartingEvent} (the ids come from its config) and Forge made their worlds on first use
 * (explicit {@code DimensionManager.initDimension} or a teleport); the data pack of the dimensions registered while loading cannot hold them.
 * They get the same {@code legacyconnector:dim_<id>} level, built like the server builds its own, with the generic dimension type
 * with or without a sky ({@code legacyconnector:runtime_sky}), because dimension types cannot be added to a running server.
 */
public final class RuntimeDimensions1122 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Dimensions");
    private static final ResourceLocation TYPE_SKY = ResourceLocation.fromNamespaceAndPath("legacyconnector", "runtime_sky_1122");
    private static final ResourceLocation TYPE_NO_SKY = ResourceLocation.fromNamespaceAndPath("legacyconnector", "runtime_no_sky_1122");
    private static final Set<Integer> FAILED = ConcurrentHashMap.newKeySet();

    static {
        // a dimension that could not be made in one world may work in the next (its mod's data is the world's)
        org.kylebeep.legacyconnector.core.WorldStateReset.onServerStopped(FAILED::clear);
    }

    private RuntimeDimensions1122() {}

    /** The generic dimension type runtime levels use (with the 1.12.2 effects: the 1.7.10 ones would ask a bare 1.7.10 provider). */
    static ResourceLocation typeId(boolean sky) {
        return sky ? TYPE_SKY : TYPE_NO_SKY;
    }

    /** The level of mod dimension {@code id}: created when the dimension is registered but has none. Null for other ids, off the server thread or on failure. */
    public static ServerLevel getOrCreate(MinecraftServer server, int id) {
        ResourceKey<net.minecraft.world.level.Level> key = Dimensions1122.levelKey(id);
        ServerLevel existing = server.getLevel(key);
        if (existing != null) return existing;
        if (id >= -1 && id <= 1 || !server.isSameThread() || FAILED.contains(id)) return null;
        if (!DimensionManager.mcc$ownRegistered(id)) return null;
        var type = DimensionManager.getProviderType(id);
        if (type == null || type.mcc$providerClass() == null) return null;
        FormerKeys1122.of(id); // a world of an older version: its folder is moved before the level opens it
        try {
            ServerLevel level = create(server, id, key, type.mcc$providerClass());
            LOG.info("Created the level of 1.12.2 mod dimension {} ({}) while the server runs", id, type.mcc$providerClass().getName());
            return level;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            FAILED.add(id);
            LOG.error("Could not create the level of 1.12.2 mod dimension {} ({})", id, type.mcc$providerClass().getName(), e);
            return null;
        }
    }

    private static ServerLevel create(MinecraftServer server, int id, ResourceKey<net.minecraft.world.level.Level> key, Class<?> providerClass)
            throws ReflectiveOperationException {
        boolean sky = true;
        try {
            var ctor = Declared.constructor(providerClass);
            ctor.setAccessible(true);
            // as the types made while the game loads: a provider that clears its sky light in init(), which cannot run without a world, has none
            sky = ((legacyconnector.v1_12_2.net.minecraft.world.WorldProvider) ctor.newInstance()).hasSkyLight()
                    && !Dimensions1122.initClearsSkyLight(providerClass);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            // a provider that needs its world: an overworld-like sky
        }
        var registries = server.registryAccess();
        Holder<DimensionType> type = registries.registryOrThrow(Registries.DIMENSION_TYPE)
                .getHolderOrThrow(ResourceKey.create(Registries.DIMENSION_TYPE, sky ? TYPE_SKY : TYPE_NO_SKY));
        var biomeRegistry = registries.registryOrThrow(Registries.BIOME);
        List<Holder<Biome>> biomes = new ArrayList<>();
        for (String biome : Dimensions1122.providerBiomeIds()) {
            biomeRegistry.getHolder(ResourceKey.create(Registries.BIOME, ResourceLocation.parse(biome))).ifPresent(biomes::add);
        }
        var generator = new LegacyChunkGenerator1122(id, new LegacyBiomeSource1122(id, HolderSet.direct(biomes)));
        ServerLevel level = RuntimeLevels.add(server, key, new LevelStem(type, generator));
        LevelUnloads.runtime(level, s -> getOrCreate(s, id));
        return level;
    }
}
