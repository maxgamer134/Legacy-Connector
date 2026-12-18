package org.kylepitcock.legacyconnector.v1_17_1.world.structure;

import com.google.common.collect.BiMap;
import com.google.common.collect.HashBiMap;
import com.google.common.collect.Maps;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import org.kylepitcock.legacyconnector.v1_18_2.world.structure.ConfiguredStructureFeature1182;
import org.kylepitcock.legacyconnector.v1_18_2.world.structure.Generators1182;
import org.kylepitcock.legacyconnector.v1_18_2.world.structure.PieceGenerator1182;
import org.kylepitcock.legacyconnector.v1_18_2.world.structure.PieceGeneratorSupplier1182;
import org.kylepitcock.legacyconnector.v1_18_2.world.structure.StructureFeature1182;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Minecraft 1.17.1's {@code StructureFeature} (forward stage A2): a structure a mod subclasses with a start factory, whose start adds the pieces
 * ({@link StructureStart1171#generatePieces}), and an optional chunk check ({@link #isFeatureChunk}). 1.18.2 replaced the start by a piece generator
 * supplier; this stand-in is a 1.18.2 structure feature ({@link StructureFeature1182}, a 1.21.1 structure type) whose supplier runs the 1.17 start, so
 * everything after that (data, placement, locate) is the 1.18.2 path. Placement and biomes, which 1.17 set in code, come from {@link Structures1171}.
 */
public abstract class StructureFeature1171<C extends FeatureConfiguration> extends StructureFeature1182<C> {
    /** 1.17's name map of structure features (mods put theirs in it; the registry is what the layer reads). */
    public static final BiMap<String, StructureFeature1171<?>> STRUCTURES_REGISTRY = Maps.synchronizedBiMap(HashBiMap.create());
    /** 1.17's structures that adapt the terrain around them (mods replace the list with one that has theirs too). */
    public static List<StructureFeature1171<?>> NOISE_AFFECTING_FEATURES = new ArrayList<>();

    // 1.16's and 1.17's vanilla features, seen by the 1.21.1 structures they became (VanillaStructureFeature1171); they hide StructureFeature1182's
    public static final StructureFeature1171<?> PILLAGER_OUTPOST = new VanillaStructureFeature1171("pillager_outpost", "pillager_outpost");
    public static final StructureFeature1171<?> MINESHAFT = new VanillaStructureFeature1171("mineshaft", "mineshaft", "mineshaft_mesa");
    public static final StructureFeature1171<?> WOODLAND_MANSION = new VanillaStructureFeature1171("mansion", "mansion");
    public static final StructureFeature1171<?> JUNGLE_TEMPLE = new VanillaStructureFeature1171("jungle_pyramid", "jungle_pyramid");
    public static final StructureFeature1171<?> DESERT_PYRAMID = new VanillaStructureFeature1171("desert_pyramid", "desert_pyramid");
    public static final StructureFeature1171<?> IGLOO = new VanillaStructureFeature1171("igloo", "igloo");
    public static final StructureFeature1171<?> RUINED_PORTAL = new VanillaStructureFeature1171("ruined_portal", "ruined_portal", "ruined_portal_desert",
            "ruined_portal_jungle", "ruined_portal_swamp", "ruined_portal_mountain", "ruined_portal_ocean", "ruined_portal_nether");
    public static final StructureFeature1171<?> SHIPWRECK = new VanillaStructureFeature1171("shipwreck", "shipwreck", "shipwreck_beached");
    public static final StructureFeature1171<?> SWAMP_HUT = new VanillaStructureFeature1171("swamp_hut", "swamp_hut");
    public static final StructureFeature1171<?> STRONGHOLD = new VanillaStructureFeature1171("stronghold", "stronghold");
    public static final StructureFeature1171<?> OCEAN_MONUMENT = new VanillaStructureFeature1171("monument", "monument");
    public static final StructureFeature1171<?> OCEAN_RUIN = new VanillaStructureFeature1171("ocean_ruin", "ocean_ruin_cold", "ocean_ruin_warm");
    public static final StructureFeature1171<?> NETHER_BRIDGE = new VanillaStructureFeature1171("fortress", "fortress");
    public static final StructureFeature1171<?> END_CITY = new VanillaStructureFeature1171("endcity", "end_city");
    public static final StructureFeature1171<?> BURIED_TREASURE = new VanillaStructureFeature1171("buried_treasure", "buried_treasure");
    public static final StructureFeature1171<?> VILLAGE = new VanillaStructureFeature1171("village", "village_plains", "village_desert", "village_savanna",
            "village_snowy", "village_taiga");
    public static final StructureFeature1171<?> NETHER_FOSSIL = new VanillaStructureFeature1171("nether_fossil", "nether_fossil");
    public static final StructureFeature1171<?> BASTION_REMNANT = new VanillaStructureFeature1171("bastion_remnant", "bastion_remnant");

    static {
        NOISE_AFFECTING_FEATURES.add(PILLAGER_OUTPOST);
        NOISE_AFFECTING_FEATURES.add(VILLAGE);
        NOISE_AFFECTING_FEATURES.add(NETHER_FOSSIL);
    }

    /** The 1.18.2 supplier context of the start being generated on this thread (1.17's jigsaw assembly needs the generation context). */
    static final ThreadLocal<PieceGeneratorSupplier1182.Context<?>> CURRENT = new ThreadLocal<>();

    private final MapCodec<ConfiguredStructureFeature1182<C>> codec1171;

    public StructureFeature1171(Codec<C> configCodec) {
        super(configCodec, null);
        this.codec1171 = RecordCodecBuilder.<ConfiguredStructureFeature1182<C>>mapCodec(i -> i.group(
                Structure.settingsCodec(i),
                configCodec.fieldOf("config").forGetter(s -> s.config)
        ).apply(i, (settings, config) -> new ConfiguredStructureFeature1171<>(this, config, settings)));
    }

    public abstract StructureStartFactory1171<C> getStartFactory();

    /** 1.17's generation step of the structure (a mod overrides it). */
    public GenerationStep.Decoration getDecorationStage() {
        return GenerationStep.Decoration.SURFACE_STRUCTURES;
    }

    @Override
    public GenerationStep.Decoration step() {
        GenerationStep.Decoration set = STEP.get(this);
        return set != null ? set : getDecorationStage();
    }

    /** 1.17's chunk check after the placement grid picked the chunk (a mod overrides it to refuse some chunks); asks the 1.16 form by default. */
    protected boolean isFeatureChunk(ChunkGenerator generator, BiomeSource biomeSource, long seed, WorldgenRandom random, ChunkPos chunk, Biome biome,
            ChunkPos potential, C config, LevelHeightAccessor level) {
        return isFeatureChunk(generator, biomeSource, seed, random, chunk.x, chunk.z, biome, potential, config);
    }

    /** 1.16's chunk check (the chunk as two coordinates, no level). */
    protected boolean isFeatureChunk(ChunkGenerator generator, BiomeSource biomeSource, long seed, WorldgenRandom random, int chunkX, int chunkZ, Biome biome,
            ChunkPos potential, C config) {
        return true;
    }

    /** 1.16's and 1.17's spread: one random offset per axis (true), or the mean of two (false: end cities, mansions, monuments). */
    protected boolean linearSeparation() {
        return true;
    }

    /**
     * 1.16's and 1.17's {@code getPotentialFeatureChunk(grid, seed, random, chunkX, chunkZ)}: the chunk of the grid cell holding {@code (chunkX, chunkZ)}
     * where this feature may start: the cell's corner plus a random offset below {@code spacing - separation}, drawn from the world seed, the cell and
     * the grid's salt (what 1.18's random spread placement does too).
     */
    public final ChunkPos getPotentialFeatureChunk(StructureFeatureConfiguration1171 grid, long seed, WorldgenRandom random, int chunkX, int chunkZ) {
        int spacing = grid.spacing();
        int cellX = Math.floorDiv(chunkX, spacing);
        int cellZ = Math.floorDiv(chunkZ, spacing);
        random.setLargeFeatureWithSalt(seed, cellX, cellZ, grid.salt());
        int room = Math.max(1, spacing - grid.separation());
        int dx;
        int dz;
        if (linearSeparation()) {
            dx = random.nextInt(room);
            dz = random.nextInt(room);
        } else {
            dx = (random.nextInt(room) + random.nextInt(room)) / 2;
            dz = (random.nextInt(room) + random.nextInt(room)) / 2;
        }
        return new ChunkPos(cellX * spacing + dx, cellZ * spacing + dz);
    }

    /** 1.16's spawn list names of a structure's area (vanilla's monument and swamp hut had some; a mod overrides them). */
    public List<MobSpawnSettings.SpawnerData> getSpecialEnemies() {
        return List.of();
    }

    public List<MobSpawnSettings.SpawnerData> getSpecialAnimals() {
        return List.of();
    }

    /** Forge 36's {@code getSpawnList(category)}: the structure's monsters or creatures. */
    public List<MobSpawnSettings.SpawnerData> getSpawnList(MobCategory category) {
        return defaultSpawns(category);
    }

    public String getFeatureName() {
        String name = STRUCTURES_REGISTRY.inverse().get(this);
        if (name != null) return name;
        ResourceLocation id = BuiltInRegistries.STRUCTURE_TYPE.getKey(this);
        return id == null ? getClass().getName() : id.toString();
    }

    /** Forge 37's default spawns of the structure's area (a mod overrides them; empty: the biome's). Forge 36's default answered 1.16's lists. */
    public List<MobSpawnSettings.SpawnerData> getDefaultSpawnList() {
        return getSpecialEnemies();
    }

    public List<MobSpawnSettings.SpawnerData> getDefaultCreatureSpawnList() {
        return getSpecialAnimals();
    }

    public ConfiguredStructureFeature1171<C> configured(C config) {
        return new ConfiguredStructureFeature1171<>(this, config);
    }

    public static void bootstrap() {
    }

    @Override
    public MapCodec<ConfiguredStructureFeature1182<C>> codec() {
        return codec1171;
    }

    @Override
    public Codec<ConfiguredStructureFeature1182<C>> configuredStructureCodec() {
        return codec1171.codec();
    }

    @Override
    public PieceGeneratorSupplier1182<C> pieceGeneratorSupplier() {
        return this::createGenerator;
    }

    /** 1.17: the biome at the chunk's middle must allow the structure, the structure's chunk check must pass, then the start adds its pieces. */
    private Optional<PieceGenerator1182<C>> createGenerator(PieceGeneratorSupplier1182.Context<C> context) {
        ChunkPos chunk = context.chunkPos();
        RandomState state = context.generation() != null ? context.generation().randomState() : Generators1182.randomState(context.chunkGenerator());
        Holder<Biome> biome = context.biomeSource().getNoiseBiome(QuartPos.fromSection(chunk.x) + 2, 0, QuartPos.fromSection(chunk.z) + 2, state.sampler());
        if (!context.validBiome().test(biome)) return Optional.empty();
        WorldgenRandom random = new WorldgenRandom(new LegacyRandomSource(0L));
        random.setLargeFeatureSeed(context.seed(), chunk.x, chunk.z);
        if (!isFeatureChunk(context.chunkGenerator(), context.biomeSource(), context.seed(), random, chunk, biome.value(), chunk, context.config(),
                context.heightAccessor())) {
            return Optional.empty();
        }
        StructureStart1171<C> start = getStartFactory().create(this, chunk, 0, context.seed());
        CURRENT.set(context);
        try {
            start.generatePieces(context.registryAccess(), context.chunkGenerator(), context.structureManager(), chunk, biome.value(), context.config(),
                    context.heightAccessor());
        } finally {
            CURRENT.remove();
        }
        if (start.pieces.isEmpty()) return Optional.empty();
        List<StructurePiece> pieces = List.copyOf(start.pieces);
        return Optional.of((builder, c) -> pieces.forEach(builder::addPiece));
    }

    /** The spawns of a category from Forge 37's default lists (monsters and creatures). */
    List<MobSpawnSettings.SpawnerData> defaultSpawns(MobCategory category) {
        return category == MobCategory.MONSTER ? getDefaultSpawnList() : category == MobCategory.CREATURE ? getDefaultCreatureSpawnList() : List.of();
    }
}
