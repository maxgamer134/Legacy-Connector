package org.kylebeep.legacyconnector.v1_15_2.world;

import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.packs.PackType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.MultiNoiseBiomeSource;
import net.minecraft.world.level.biome.MultiNoiseBiomeSourceParameterLists;
import net.minecraft.world.level.biome.TheEndBiomeSource;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.presets.WorldPreset;
import org.kylebeep.legacyconnector.core.pack.GeneratedPack;
import org.kylebeep.legacyconnector.core.worldgen.CodeDimensionGenerator;
import org.kylebeep.legacyconnector.core.worldgen.CodeDimensions;
import org.kylebeep.legacyconnector.core.worldgen.LegacyWorldPresetPack;
import org.kylebeep.legacyconnector.v1_15_2.migrate.LegacyLevelType1152;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The world types 1.13 to 1.15 mods make ({@code new WorldType(name)}) as 1.21.1 world presets on the create-world screen ({@link LegacyWorldPresetPack}).
 * Forge asked the world's type for the generator of every dimension ({@code createChunkGenerator(world)}; its own answer: the one the dimension makes),
 * and Biomes O' Plenty's land exists only that way. So each dimension of the preset has a {@link CodeDimensionGenerator} that names the type, and the type
 * is asked with the level while that is made. A type that leaves a dimension alone, or throws there (logged), gets the game's generator for it.
 */
public final class WorldTypes1152 implements CodeDimensions.LevelSource {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/1.15.2");
    private static final String LABEL = "world type ";
    private static final Map<ResourceLocation, WorldTypes1152> TYPES = new LinkedHashMap<>();
    private static final ThreadLocal<LegacyLevelType1152> MAKING = new ThreadLocal<>();
    private static boolean installed;

    private final ResourceLocation id;
    private final LegacyLevelType1152 type;
    private final String owner;

    private WorldTypes1152(ResourceLocation id, LegacyLevelType1152 type, String owner) {
        this.id = id;
        this.type = type;
        this.owner = owner;
    }

    /** Offers a type a mod has just made; {@code owner}: the mod's id, null when it is not known. */
    public static synchronized void offer(LegacyLevelType1152 type, String owner) {
        ResourceLocation id = LegacyWorldPresetPack.presetId(owner, type.getName());
        if (TYPES.containsKey(id)) return;
        WorldTypes1152 made = new WorldTypes1152(id, type, id.getNamespace());
        TYPES.put(id, made);
        CodeDimensions.addSource(LABEL + id, made);
        LegacyWorldPresetPack.registerNames(List.of(made.preset()));
        if (installed) return;
        installed = true;
        GeneratedPack.addContributor((pack, out) -> {
            if (pack == PackType.SERVER_DATA) LegacyWorldPresetPack.contribute(out, presets());
        });
    }

    /** What is offered: every type that 1.15 let the player choose. */
    static synchronized List<LegacyWorldPresetPack.Preset> presets() {
        List<LegacyWorldPresetPack.Preset> out = new ArrayList<>();
        for (WorldTypes1152 t : TYPES.values()) if (t.type.isSelectable()) out.add(t.preset());
        return out;
    }

    private LegacyWorldPresetPack.Preset preset() {
        // a type without a generator of its own made the normal world
        boolean own = ownGenerator(type.getClass());
        return new LegacyWorldPresetPack.Preset(id, type.getName(), owner, "generator." + type.getName(), own ? generator(LevelStem.OVERWORLD) : null,
                own ? Map.of(LevelStem.NETHER.location().toString(), generator(LevelStem.NETHER), LevelStem.END.location().toString(), generator(LevelStem.END)) : Map.of(), false);
    }

    static boolean ownGenerator(Class<?> type) {
        try {
            return org.kylebeep.legacyconnector.util.Declared.publicOwner(type, "createChunkGenerator", Level.class) != LegacyLevelType1152.class;
        } catch (ReflectiveOperationException | LinkageError e) {
            return false;
        }
    }

    private JsonObject generator(ResourceKey<LevelStem> dimension) {
        JsonObject g = new JsonObject();
        g.addProperty("type", "legacyconnector:code_dimension");
        g.addProperty("source", LABEL + id);
        g.addProperty("dimension", dimension.location().toString());
        return g;
    }

    /** The type whose generator is being made on this thread (the server does not list the level yet), or null. */
    public static LegacyLevelType1152 making() {
        return MAKING.get();
    }

    /** The mod's type a world with this overworld generator was made with, or null. */
    public static synchronized LegacyLevelType1152 of(ChunkGenerator generator) {
        for (WorldTypes1152 t : TYPES.values()) {
            if (generator instanceof CodeDimensionGenerator code ? code.source().equals(LABEL + t.id)
                    : generator instanceof NoiseBasedChunkGenerator noise && noise.stable(ResourceKey.create(Registries.NOISE_SETTINGS, t.id))) return t.type;
        }
        return null;
    }

    /** The preset of a mod's type, or null for a type that is not offered. */
    public static synchronized ResourceKey<WorldPreset> preset(LegacyLevelType1152 type) {
        for (WorldTypes1152 t : TYPES.values()) if (t.type == type && type.isSelectable()) return ResourceKey.create(Registries.WORLD_PRESET, t.id);
        return null;
    }

    /** The {@code level-type} a new world of a server gets: the type a mod wrote into the server's properties while loading, else what the file names. */
    public static String levelType(String name) {
        ResourceKey<WorldPreset> written = preset(LegacyLevelType1152.written());
        return written == null ? LegacyWorldPresetPack.levelType(name) : written.location().toString();
    }

    /** No dimensions of its own: the game's three, through the preset. */
    @Override
    public void collect(MappedRegistry<DimensionType> types, MappedRegistry<LevelStem> stems, RegistryAccess registries, long seed) {}

    @Override
    public ChunkGenerator generator(ResourceLocation dimension, ServerLevel level) {
        ChunkGenerator made = ask(level, dimension);
        if (made != null) LOG.info("World type {}: the mod's generator {} for {}", id, made.getClass().getName(), dimension);
        return made != null ? made : ofTheGame(dimension, level.registryAccess());
    }

    ChunkGenerator ask(Level level, ResourceLocation dimension) {
        LegacyLevelType1152 before = MAKING.get();
        MAKING.set(type);
        try {
            return type.createChunkGenerator(level);
        } catch (RuntimeException | LinkageError e) {
            LOG.error("World type {} could not make its generator for {}; the dimension gets the game's", id, dimension, e);
            return null;
        } finally {
            if (before == null) MAKING.remove(); else MAKING.set(before);
        }
    }

    /** The game's generator of one of its three dimensions. */
    static ChunkGenerator ofTheGame(ResourceLocation dimension, net.minecraft.core.HolderLookup.Provider registries) {
        var settings = registries.lookupOrThrow(Registries.NOISE_SETTINGS);
        var lists = registries.lookupOrThrow(Registries.MULTI_NOISE_BIOME_SOURCE_PARAMETER_LIST);
        if (LevelStem.END.location().equals(dimension)) {
            return new NoiseBasedChunkGenerator(TheEndBiomeSource.create(registries.lookupOrThrow(Registries.BIOME)), settings.getOrThrow(NoiseGeneratorSettings.END));
        }
        boolean nether = LevelStem.NETHER.location().equals(dimension);
        return new NoiseBasedChunkGenerator(MultiNoiseBiomeSource.createFromPreset(lists.getOrThrow(nether ? MultiNoiseBiomeSourceParameterLists.NETHER
                : MultiNoiseBiomeSourceParameterLists.OVERWORLD)), settings.getOrThrow(nether ? NoiseGeneratorSettings.NETHER : NoiseGeneratorSettings.OVERWORLD));
    }
}
