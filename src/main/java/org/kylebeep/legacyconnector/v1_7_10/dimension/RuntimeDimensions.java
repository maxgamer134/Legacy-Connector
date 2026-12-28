package org.kylebeep.legacyconnector.v1_7_10.dimension;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import legacyconnector.v1_7_10.net.minecraft.world.WorldProvider;
import legacyconnector.v1_7_10.net.minecraftforge.common.DimensionManager;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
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
 * Levels for mod dimensions registered while the server runs. The dimensions a mod registers during loading are part of
 * the generated data pack ({@link LegacyDimensions#contribute}); Mystcraft ages, Galacticraft space stations and
 * Mystcraft's instability profiling dimension are registered later, and 1.7.10 created their worlds on first use
 * ({@code worldServerForDimension}, {@code initDimension}). They get the same {@code legacyconnector:dim_<id>} level
 * here, built like the server builds its own levels, with a generic dimension type (with or without a sky) because
 * dimension types cannot be registered once the server runs.
 */
public final class RuntimeDimensions {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Dimensions");
    public static final Identifier TYPE_SKY = Identifier.fromNamespaceAndPath("legacyconnector", "runtime_sky");
    public static final Identifier TYPE_NO_SKY = Identifier.fromNamespaceAndPath("legacyconnector", "runtime_no_sky");
    private static final Set<Integer> FAILED = ConcurrentHashMap.newKeySet();

    static {
        // a dimension that could not be made in one world may work in the next (its mod's data is the world's)
        org.kylebeep.legacyconnector.core.WorldStateReset.onServerStopped(FAILED::clear);
    }

    private RuntimeDimensions() {}

    /**
     * The level of mod dimension {@code id}, created when the dimension is registered but has none yet. Null for ids no
     * mod registered, off the server thread (levels are only created where the server adds its own) or when creating fails.
     */
    public static ServerLevel getOrCreate(MinecraftServer server, int id) {
        ResourceKey<net.minecraft.world.level.Level> key = LegacyDimensions.levelKey(id);
        ServerLevel existing = server.getLevel(key);
        if (existing != null) return existing;
        if (!server.isSameThread() || FAILED.contains(id)) return null;
        Class<?> providerClass = DimensionManager.mcc$modDimensions().get(id);
        if (providerClass == null) return null;
        try {
            ServerLevel level = create(server, id, key, providerClass);
            LOG.info("Created the level of mod dimension {} ({}) while the server runs", org.kylebeep.legacyconnector.v1_7_10.dimension.LegacyDimensions.label(id), providerClass.getName());
            return level;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            FAILED.add(id);
            LOG.error("Could not create the level of mod dimension {} ({})", org.kylebeep.legacyconnector.v1_7_10.dimension.LegacyDimensions.label(id), providerClass.getName(), e);
            return null;
        }
    }

    private static ServerLevel create(MinecraftServer server, int id, ResourceKey<net.minecraft.world.level.Level> key, Class<?> providerClass)
            throws ReflectiveOperationException {
        boolean sky = true;
        try {
            var ctor = Declared.constructor(providerClass);
            ctor.setAccessible(true);
            sky = !((WorldProvider) ctor.newInstance()).hasNoSky;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            // a provider that needs its dimension's data to be built (Mystcraft's): an overworld-like sky
        }
        var registries = server.registryAccess();
        Holder<DimensionType> type = registries.registryOrThrow(Registries.DIMENSION_TYPE)
                .getHolderOrThrow(ResourceKey.create(Registries.DIMENSION_TYPE, sky ? TYPE_SKY : TYPE_NO_SKY));
        var biomeRegistry = registries.registryOrThrow(Registries.BIOME);
        List<Holder<Biome>> biomes = new ArrayList<>();
        for (String biome : LegacyBiomeSource.allBiomeIds()) {
            biomeRegistry.getHolder(ResourceKey.create(Registries.BIOME, Identifier.parse(biome))).ifPresent(biomes::add);
        }
        var generator = new LegacyChunkGenerator(id, new LegacyBiomeSource(id, HolderSet.direct(biomes)));
        ServerLevel level = RuntimeLevels.add(server, key, new LevelStem(type, generator));
        LevelUnloads.runtime(level, s -> getOrCreate(s, id));
        return level;
    }

    /**
     * A void level for the development self tests ({@code legacyconnector:<name>}): the overworld's dimension type (sky, height, mob
     * rules), the void biome, no terrain, no features and no structures, so a chunk costs nothing to make. Mods' explosives and bosses
     * read and clear blocks far around them; in the real world that forced full generation of every chunk they touched, one at a time
     * on the server thread. Null if creating it fails.
     */
    public static ServerLevel createVoid(MinecraftServer server, String name) {
        ResourceKey<net.minecraft.world.level.Level> key = ResourceKey.create(Registries.DIMENSION,
                Identifier.fromNamespaceAndPath("legacyconnector", name));
        ServerLevel existing = server.getLevel(key);
        if (existing != null) return existing;
        try {
            var registries = server.registryAccess();
            Holder<DimensionType> type = registries.registryOrThrow(Registries.DIMENSION_TYPE)
                    .getHolderOrThrow(net.minecraft.world.level.dimension.BuiltinDimensionTypes.OVERWORLD);
            Holder<Biome> biome = registries.registryOrThrow(Registries.BIOME).getHolderOrThrow(net.minecraft.world.level.biome.Biomes.THE_VOID);
            // no layers, decoration off (no biome features, also none a biome modifier adds), an empty structure set list
            var settings = new net.minecraft.world.level.levelgen.flat.FlatLevelGeneratorSettings(
                    java.util.Optional.of(HolderSet.direct(List.<Holder<net.minecraft.world.level.levelgen.structure.StructureSet>>of())), biome, List.of());
            ServerLevel level = RuntimeLevels.add(server, key, new LevelStem(type, new net.minecraft.world.level.levelgen.FlatLevelSource(settings)));
            LOG.info("Created the void level {} for the self tests", key.location());
            return level;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            LOG.error("Could not create the void level {} for the self tests", key.location(), e);
            return null;
        }
    }

    /** The generic dimension types (data pack entries) runtime levels use. */
    public static void contribute(java.util.Map<String, java.util.function.Supplier<byte[]>> out) {
        for (boolean sky : new boolean[] {true, false}) {
            com.google.gson.JsonObject t = LegacyDimensions.dimensionType(sky, 0.0F);
            byte[] bytes = t.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8);
            out.put("data/legacyconnector/dimension_type/" + (sky ? TYPE_SKY : TYPE_NO_SKY).getPath() + ".json", () -> bytes);
        }
    }
}
