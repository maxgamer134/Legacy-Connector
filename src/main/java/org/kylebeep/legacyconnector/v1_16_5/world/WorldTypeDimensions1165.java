package org.kylebeep.legacyconnector.v1_16_5.world;

import com.google.gson.JsonObject;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import org.kylebeep.legacyconnector.v1_16_5.migrate.ForgeWorldType1165;
import org.kylebeep.legacyconnector.v1_18_2.world.ModDimensions1182;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The dimensions of a Forge 36/37 world type that makes the world settings itself ({@code ForgeWorldType.createSettings}, which Forge built the world
 * from): Biomes O' Plenty puts its own nether beside its overworld there. 1.21.1 takes a world's dimensions from its world preset, so each one that is
 * not the game's own nether or end is written into the type's preset ({@link WorldTypePresets1165}), its generator made again from the type's settings
 * for the world's seed ({@link WorldTypeGenerator1165} with a dimension). A type that leaves the method alone keeps the game's dimensions.
 */
final class WorldTypeDimensions1165 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/1.16.5");

    private WorldTypeDimensions1165() {
    }

    /** The preset entries of the type's own dimensions, the overworld excepted: dimension id to its type and generator. */
    static Map<String, JsonObject> stems(ResourceLocation id, ForgeWorldType1165 type) {
        if (!type.ownSettings()) return Map.of();
        Map<String, JsonObject> out = new LinkedHashMap<>();
        try {
            RegistryAccess registries = beforeWorld();
            Registry<DimensionType> types = registries.registryOrThrow(Registries.DIMENSION_TYPE);
            for (var e : settings(type, registries, 0L).entrySet()) {
                if (e.getKey().equals(LevelStem.OVERWORLD) || DimensionTypes1165.isGamesOwn(e.getValue().generator())) continue;
                ResourceLocation dimension = e.getKey().location();
                ResourceLocation typeId = typeId(types, e.getValue());
                if (typeId == null) {
                    LOG.warn("World type {}: its dimension {} has a dimension type without a name; it is left out", id, dimension);
                    continue;
                }
                JsonObject generator = new JsonObject();
                generator.addProperty("type", "legacyconnector:forge_world_type_1165");
                generator.addProperty("world_type", id.toString());
                generator.addProperty("dimension", dimension.toString());
                JsonObject stem = new JsonObject();
                stem.addProperty("type", typeId.toString());
                stem.add("generator", generator);
                out.put(dimension.toString(), stem);
            }
        } catch (RuntimeException | LinkageError e) {
            LOG.warn("World type {}: its own dimensions could not be read from its settings; its worlds get the game's", id, e);
            return Map.of();
        }
        if (!out.isEmpty()) LOG.info("World type {}: its own generator for {}", id, out.keySet());
        return out;
    }

    /**
     * Whether the settings the type makes call themselves a debug world. 1.16's create-world screen passed such a type by unless Shift was held: Oh The
     * Biomes You'll Go keeps players from its type that way, which has nether biomes in the overworld.
     */
    static boolean hidden(ForgeWorldType1165 type) {
        if (!type.ownSettings()) return false;
        try {
            return Levels1165.isDebug(type.createSettings(beforeWorld(), 0L, true, false, ""));
        } catch (RuntimeException | LinkageError e) {
            return false; // stems() has said why
        }
    }

    /** The generator of the type's {@code dimension} for {@code seed}; the game's own nether or end when it cannot be made, else null. */
    static ChunkGenerator generator(ResourceLocation id, ResourceLocation dimension, RegistryAccess registries, long seed) {
        if (registries == null) return null;
        if (Registries1165.worldType(id) instanceof ForgeWorldType1165 type) {
            try {
                LevelStem stem = settings(type, registries, seed).get(ResourceKey.create(Registries.LEVEL_STEM, dimension));
                if (stem != null) return stem.generator();
                LOG.warn("World type {} no longer makes the dimension {}", id, dimension);
            } catch (RuntimeException | LinkageError e) {
                LOG.error("World type {} could not make its dimension {} for seed {}", id, dimension, seed, e);
            }
        } else {
            LOG.warn("World type {} is not registered by any loaded mod; its dimension {} uses the game's generator", id, dimension);
        }
        var biomes = registries.registryOrThrow(Registries.BIOME);
        var noise = registries.registryOrThrow(Registries.NOISE_SETTINGS);
        if (dimension.equals(LevelStem.NETHER.location())) return DimensionTypes1165.defaultNetherGenerator(biomes, noise, seed);
        if (dimension.equals(LevelStem.END.location())) return DimensionTypes1165.defaultEndGenerator(biomes, noise, seed);
        return null;
    }

    /** The overworld generator of a type that makes its settings itself; null for any other type, or when the settings cannot be made (logged). */
    static ChunkGenerator overworld(ResourceLocation id, ForgeWorldType1165 type, RegistryAccess registries, long seed) {
        if (!type.ownSettings()) return null;
        try {
            LevelStem stem = settings(type, registries, seed).get(LevelStem.OVERWORLD);
            return stem == null ? null : stem.generator();
        } catch (RuntimeException | LinkageError e) {
            LOG.warn("World type {}: its settings could not be made for seed {}; its overworld generator is asked for directly", id, seed, e);
            return null;
        }
    }

    private static Map<ResourceKey<LevelStem>, LevelStem> settings(ForgeWorldType1165 type, RegistryAccess registries, long seed) {
        return type.createSettings(registries, seed, true, false, "").dimensions().dimensions();
    }

    /** The name of the stem's dimension type: its own, or that of the 1.16 constant ({@code DimensionType.DEFAULT_NETHER}) it was made with. */
    private static ResourceLocation typeId(Registry<DimensionType> types, LevelStem stem) {
        Optional<ResourceKey<DimensionType>> key = stem.type().unwrapKey();
        if (key.isEmpty()) key = types.getResourceKey(stem.type().value());
        if (key.isEmpty()) key = Optional.ofNullable(RegistrySuppliers1165.constantName(stem.type().value()));
        return key.map(ResourceKey::location).orElse(null);
    }

    /** The registries a type's settings read while the preset is written, before any world: the game's entries and those mods registered in code. */
    static RegistryAccess beforeWorld() {
        RegistryAccess code = org.kylebeep.legacyconnector.v1_19_2.migrate.BuiltinRegistries1192.access();
        Map<ResourceKey<?>, Registry<?>> own = new LinkedHashMap<>();
        own.put(Registries.DIMENSION_TYPE, ModDimensions1182.gamesTypes());
        own.put(Registries.BIOME, ModDimensions1165.withGames(code.registryOrThrow(Registries.BIOME), Biomes.THE_END));
        own.put(Registries.NOISE_SETTINGS, ModDimensions1165.withGames(code.registryOrThrow(Registries.NOISE_SETTINGS), NoiseGeneratorSettings.END));
        return new RegistryAccess() {
            @Override
            @SuppressWarnings("unchecked")
            public <E> Optional<Registry<E>> registry(ResourceKey<? extends Registry<? extends E>> key) {
                Registry<?> known = own.get(key);
                return known != null ? Optional.of((Registry<E>) known) : code.registry(key);
            }

            @Override
            @SuppressWarnings({"unchecked", "rawtypes"})
            public Stream<RegistryEntry<?>> registries() {
                Stream<RegistryEntry<?>> mine = own.entrySet().stream().map(e -> new RegistryEntry((ResourceKey) e.getKey(), (Registry) e.getValue()));
                return Stream.concat(mine, code.registries().filter(e -> !own.containsKey(e.key())));
            }
        };
    }
}
