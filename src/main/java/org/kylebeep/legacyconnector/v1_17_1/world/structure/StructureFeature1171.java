package org.kylebeep.legacyconnector.v1_17_1.world.structure;

import com.google.common.collect.BiMap;
import com.google.common.collect.HashBiMap;
import com.google.common.collect.Maps;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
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
import org.kylebeep.legacyconnector.v1_18_2.world.structure.ConfiguredStructureFeature1182;
import org.kylebeep.legacyconnector.v1_18_2.world.structure.Generators1182;
import org.kylebeep.legacyconnector.v1_18_2.world.structure.PieceGenerator1182;
import org.kylebeep.legacyconnector.v1_18_2.world.structure.PieceGeneratorSupplier1182;
import org.kylebeep.legacyconnector.v1_18_2.world.structure.StructureFeature1182;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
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
    /**
     * 1.16's and 1.17's {@code Structure.STEP}/{@code StructureFeature.STEP}, the generation step of each structure, declared here as it was there: the
     * same map as {@link StructureFeature1182#STEP} (a mod's write reaches the layer), so a mod's {@code @Accessor} into it finds the field on this
     * class (Mixin does not look at a superclass's fields: BYG 1.3.5's StructureAccess failed its whole mixin config).
     */
    public static final Map<StructureFeature1182<?>, GenerationStep.Decoration> STEP = StructureFeature1182.STEP;
    /** 1.17's structures that adapt the terrain around them (mods replace the list with one that has theirs too). */
    public static List<StructureFeature1171<?>> NOISE_AFFECTING_FEATURES = new ArrayList<>();

    // 1.16's and 1.17's vanilla features, seen by the 1.21.1 structures they became (VanillaStructureFeature1171; the features with a class of their own
    // in 1.16 are views of that class: OceanMonumentFeature1171, ...); they hide StructureFeature1182's
    public static final StructureFeature1171<?> PILLAGER_OUTPOST = new VanillaStructureFeature1171("pillager_outpost", "pillager_outpost");
    public static final StructureFeature1171<?> MINESHAFT = new VanillaStructureFeature1171("mineshaft", "mineshaft", "mineshaft_mesa");
    public static final StructureFeature1171<?> WOODLAND_MANSION = new WoodlandMansionFeature1171("mansion", "mansion");
    public static final StructureFeature1171<?> JUNGLE_TEMPLE = new JunglePyramidFeature1171("jungle_pyramid", "jungle_pyramid");
    public static final StructureFeature1171<?> DESERT_PYRAMID = new DesertPyramidFeature1171("desert_pyramid", "desert_pyramid");
    public static final StructureFeature1171<?> IGLOO = new VanillaStructureFeature1171("igloo", "igloo");
    public static final StructureFeature1171<?> RUINED_PORTAL = new VanillaStructureFeature1171("ruined_portal", "ruined_portal", "ruined_portal_desert",
            "ruined_portal_jungle", "ruined_portal_swamp", "ruined_portal_mountain", "ruined_portal_ocean", "ruined_portal_nether");
    public static final StructureFeature1171<?> SHIPWRECK = new VanillaStructureFeature1171("shipwreck", "shipwreck", "shipwreck_beached");
    public static final StructureFeature1171<?> SWAMP_HUT = new SwamplandHutFeature1171("swamp_hut", "swamp_hut");
    public static final StructureFeature1171<?> STRONGHOLD = new StrongholdFeature1171("stronghold", "stronghold");
    public static final StructureFeature1171<?> OCEAN_MONUMENT = new OceanMonumentFeature1171("monument", "monument");
    public static final StructureFeature1171<?> OCEAN_RUIN = new VanillaStructureFeature1171("ocean_ruin", "ocean_ruin_cold", "ocean_ruin_warm");
    public static final StructureFeature1171<?> NETHER_BRIDGE = new NetherFortressFeature1171("fortress", "fortress");
    public static final StructureFeature1171<?> END_CITY = new EndCityFeature1171("endcity", "end_city");
    public static final StructureFeature1171<?> BURIED_TREASURE = new VanillaStructureFeature1171("buried_treasure", "buried_treasure");
    public static final StructureFeature1171<?> VILLAGE = new VanillaStructureFeature1171("village", "village_plains", "village_desert", "village_savanna",
            "village_snowy", "village_taiga");
    public static final StructureFeature1171<?> NETHER_FOSSIL = new VanillaStructureFeature1171("nether_fossil", "nether_fossil");
    public static final StructureFeature1171<?> BASTION_REMNANT = new VanillaStructureFeature1171("bastion_remnant", "bastion_remnant");

    static {
        // 1.16's name map held the vanilla features under their lower-case names (Structure.NAME_STRUCTURE_BIMAP): mods and data name them so
        for (StructureFeature1171<?> view : List.of(PILLAGER_OUTPOST, MINESHAFT, WOODLAND_MANSION, JUNGLE_TEMPLE, DESERT_PYRAMID, IGLOO, RUINED_PORTAL,
                SHIPWRECK, SWAMP_HUT, STRONGHOLD, OCEAN_MONUMENT, OCEAN_RUIN, NETHER_BRIDGE, END_CITY, BURIED_TREASURE, VILLAGE, NETHER_FOSSIL, BASTION_REMNANT)) {
            String name = ((VanillaStructureFeature1171) view).viewName();
            STRUCTURES_REGISTRY.put(name, org.kylebeep.legacyconnector.v1_20_1.migrate.StandInNames.named(view, name));
        }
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
        return isFeatureChunk(asksEveryChunk1152() ? org.kylebeep.legacyconnector.v1_15_2.migrate.Structures1152.biomeManager(generator) : null, generator,
                org.kylebeep.legacyconnector.v1_18_2.migrate.Random1182.random(random), chunkX, chunkZ, biome);
    }

    // ------------------------------------------------------------------ 1.14 and 1.15: the structure decides for every chunk

    /** 1.15's chunk check: asked for every chunk, the structure draws its own grid in it (1.14's form by default). */
    public boolean isFeatureChunk(net.minecraft.world.level.biome.BiomeManager biomes, ChunkGenerator generator, java.util.Random random, int chunkX,
            int chunkZ, Biome biome) {
        return isFeatureChunk(generator, random, chunkX, chunkZ);
    }

    /** 1.14's chunk check. */
    public boolean isFeatureChunk(ChunkGenerator generator, java.util.Random random, int chunkX, int chunkZ) {
        return true;
    }

    /**
     * 1.14 and 1.15's {@code getPotentialFeatureChunkFromLocationWithOffset}: the chunk of the structure's own cell {@code offset} cells away from the
     * one holding the chunk; without cells every chunk is one.
     */
    protected ChunkPos getPotentialFeatureChunkFromLocationWithOffset(ChunkGenerator generator, java.util.Random random, int chunkX, int chunkZ,
            int offsetX, int offsetZ) {
        return new ChunkPos(chunkX + offsetX, chunkZ + offsetZ);
    }

    /** 1.14 and 1.15's reach of the structure in chunks (1.16 fixed it at 8). */
    public int getLookupRange() {
        return 8;
    }

    /** 1.15's step that built a started structure's pieces; the game does it itself. */
    public boolean place(net.minecraft.world.level.LevelAccessor level, ChunkGenerator generator, java.util.Random random, BlockPos pos, FeatureConfiguration config) {
        return false;
    }

    /** 1.14 and 1.15's locate. */
    public BlockPos getNearestGeneratedFeature(net.minecraft.world.level.Level level, ChunkGenerator generator, BlockPos pos, int radius, boolean skipKnown) {
        return level instanceof ServerLevel server ? Structures1171.findNearest(server, this, pos, radius, skipKnown) : null;
    }

    /** 1.14 and 1.15's {@code getStructureAt(level, pos, insidePiece)}. */
    protected StructureStart1171<?> getStructureAt(net.minecraft.world.level.LevelAccessor level, BlockPos pos, boolean insidePiece) {
        return org.kylebeep.legacyconnector.v1_16_5.world.Structures1165.getStructureAt(
                org.kylebeep.legacyconnector.v1_15_2.migrate.Structures1152.structures(level), pos, insidePiece, this);
    }

    /** 1.14 and 1.15's {@code isInsideBoundingFeature(level, pos)}. */
    public boolean isInsideBoundingFeature(net.minecraft.world.level.LevelAccessor level, BlockPos pos) {
        return getStructureAt(level, pos, false).isValid();
    }

    /** 1.14 and 1.15's {@code isInsideFeature(level, pos)}: inside one of its pieces. */
    public boolean isInsideFeature(net.minecraft.world.level.LevelAccessor level, BlockPos pos) {
        return getStructureAt(level, pos, true).isValid();
    }

    private Boolean asksEveryChunk;

    /** Whether this is a 1.14/1.15 structure (its class has one of their chunk checks): it is placed by asking it, not by a grid of the settings. */
    public final boolean asksEveryChunk1152() {
        Boolean known = asksEveryChunk;
        if (known == null) asksEveryChunk = known = declaresOldCheck(getClass());
        return known;
    }

    private static boolean declaresOldCheck(Class<?> type) {
        for (Class<?> c = type; c != null && c != StructureFeature1171.class; c = c.getSuperclass()) {
            if (org.kylebeep.legacyconnector.util.OwnMethods.declares(c, "isFeatureChunk", ChunkGenerator.class, java.util.Random.class, int.class, int.class)) return true;
            if (org.kylebeep.legacyconnector.util.OwnMethods.declares(c, "isFeatureChunk", net.minecraft.world.level.biome.BiomeManager.class, ChunkGenerator.class, java.util.Random.class, int.class, int.class, Biome.class)) return true;
        }
        return false;
    }

    /** The chunk of the structure's own cell that holds the chunk (the locate search steps through these). */
    public final ChunkPos potentialChunk1152(ChunkGenerator generator, int chunkX, int chunkZ) {
        return potential1152(generator, chunkX, chunkZ, 0);
    }

    private ChunkPos potential1152(ChunkGenerator generator, int chunkX, int chunkZ, int offset) {
        ChunkPos chunk = getPotentialFeatureChunkFromLocationWithOffset(generator, org.kylebeep.legacyconnector.v1_18_2.migrate.Random1182.random(
                new WorldgenRandom(new LegacyRandomSource(0L))), chunkX, chunkZ, offset, offset);
        return chunk == null ? new ChunkPos(chunkX, chunkZ) : chunk;
    }

    /** The size of the structure's own cells in chunks, measured: the chunk of the cell 1024 cells away, whose random part is below one cell. */
    public final int cellSize1152(ChunkGenerator generator) {
        int far = potential1152(generator, 0, 0, 1024).x - potential1152(generator, 0, 0, 0).x;
        return Math.max(1, Math.round(far / 1024f));
    }

    /** 1.16's and 1.17's spread: one random offset per axis (true), or the mean of two (false: end cities, mansions, monuments). */
    protected boolean linearSeparation() {
        return true;
    }

    /**
     * 1.16's and 1.17's {@code getPotentialFeatureChunk(grid, seed, random, chunkX, chunkZ)}: the chunk of the grid cell holding {@code (chunkX, chunkZ)}
     * where this feature may start: the cell's corner plus a random offset below {@code spacing - separation}, drawn from the world seed, the cell and
     * the grid's salt (what 1.18's random spread placement does too). Final in 1.16; a mod's access transformer opened it (Structure Gel), and an
     * override places its structures ({@link FeatureGridPlacement1171}).
     */
    public ChunkPos getPotentialFeatureChunk(StructureFeatureConfiguration1171 grid, long seed, WorldgenRandom random, int chunkX, int chunkZ) {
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

    /**
     * 1.16's {@code generate(registries, generator, biomeSource, templates, seed, chunk, biome, references, random, grid, config)}: the start of this
     * feature in {@code chunk} when the grid picks the chunk and the chunk check passes, with its pieces; else {@link StructureStart1171#INVALID_START}.
     * The world places structures itself; this is for a mod that asks (to place one where it wants, or to see what a chunk would hold).
     */
    public StructureStart1171<?> generate(net.minecraft.core.RegistryAccess registries, ChunkGenerator generator, BiomeSource biomeSource,
            net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager templates, long seed, ChunkPos chunk, Biome biome,
            int references, WorldgenRandom random, StructureFeatureConfiguration1171 grid, C config) {
        return generate(registries, generator, biomeSource, templates, seed, chunk, biome, references, random, grid, config,
                VanillaStructureFeature1171.heights(generator));
    }

    /** 1.17's form of the same, with the level's heights (a mod that overrides 1.16's is asked through that one, see {@link #startsItself}). */
    public StructureStart1171<?> generate(net.minecraft.core.RegistryAccess registries, ChunkGenerator generator, BiomeSource biomeSource,
            net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager templates, long seed, ChunkPos chunk, Biome biome,
            int references, WorldgenRandom random, StructureFeatureConfiguration1171 grid, C config, LevelHeightAccessor heights) {
        ChunkPos potential = getPotentialFeatureChunk(grid, seed, random, chunk.x, chunk.z);
        if (chunk.x == potential.x && chunk.z == potential.z) {
            if (isFeatureChunk(generator, biomeSource, seed, random, chunk, biome, potential, config, heights)) {
                StructureStart1171<C> start = getStartFactory().create(this, chunk.x, chunk.z, biome, org.kylebeep.legacyconnector.v1_16_5.migrate.Misc1165.unknownBox(), references, seed);
                start.generatePieces(registries, generator, templates, chunk, biome, config, heights);
                if (start.isValid()) return start;
            }
        }
        return StructureStart1171.INVALID_START;
    }

    private volatile Class<?>[] startForm;

    /**
     * Whether a mod's class overrides {@code generate} itself (opened by its access transformer). 1.16 and 1.17 asked {@code generate} for every chunk and
     * looked at the grid of the settings only inside it, so such a feature starts where its own code says and the grid means nothing for it (Twilight
     * Forest's landmarks: one per 16 x 16 chunks, at a chunk of their own). It is placed by asking it for every chunk, as a 1.15 structure is.
     */
    public final boolean startsItself() {
        return startForm().length > 0;
    }

    /** The parameters of the {@code generate} the mod overrides (1.16's or 1.17's form); empty when it overrides none. */
    private Class<?>[] startForm() {
        Class<?>[] known = startForm;
        if (known != null) return known;
        Class<?>[] of116 = {net.minecraft.core.RegistryAccess.class, ChunkGenerator.class, BiomeSource.class,
                net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager.class, long.class, ChunkPos.class, Biome.class, int.class,
                WorldgenRandom.class, StructureFeatureConfiguration1171.class, FeatureConfiguration.class};
        Class<?>[] of117 = java.util.Arrays.copyOf(of116, of116.length + 1);
        of117[of116.length] = LevelHeightAccessor.class;
        for (Class<?> c = getClass(); c != null && c != StructureFeature1171.class && c != VanillaStructureFeature1171.class; c = c.getSuperclass()) {
            for (Class<?>[] form : new Class<?>[][] {of116, of117}) {
                if (org.kylebeep.legacyconnector.util.OwnMethods.declares(c, "generate", form)) return startForm = form;
            }
        }
        return startForm = new Class<?>[0];
    }

    /** The start of a feature that {@link #startsItself}, through the form it overrides; {@code null} when it starts nothing in the chunk. */
    final StructureStart1171<?> ownStart(net.minecraft.core.RegistryAccess registries, ChunkGenerator generator, BiomeSource biomeSource,
            net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager templates, long seed, ChunkPos chunk, Biome biome, C config,
            LevelHeightAccessor heights) {
        StructureFeatureConfiguration1171 grid = Structures1171.grid(this);
        if (grid == null) grid = new StructureFeatureConfiguration1171(1, 0, 0);
        WorldgenRandom random = new WorldgenRandom(new LegacyRandomSource(0L));
        StructureStart1171<?> start = startForm().length == 11
                ? generate(registries, generator, biomeSource, templates, seed, chunk, biome, 0, random, grid, config)
                : generate(registries, generator, biomeSource, templates, seed, chunk, biome, 0, random, grid, config, heights);
        return start != null && start.isValid() ? start : null;
    }

    /**
     * 1.16's {@code getNearestGeneratedFeature(level, structures, pos, radius, skipKnown, seed, grid)}: the nearest structure of this feature the world
     * holds or will hold, searched as the game's locate does (the grid's cells within {@code radius} of {@code pos}); null when none is found or the
     * level is not a server level.
     */
    public net.minecraft.core.BlockPos getNearestGeneratedFeature(net.minecraft.world.level.LevelReader level, net.minecraft.world.level.StructureManager structures,
            net.minecraft.core.BlockPos pos, int radius, boolean skipKnown, long seed, StructureFeatureConfiguration1171 grid) {
        net.minecraft.server.level.ServerLevel server = level instanceof net.minecraft.server.level.ServerLevel s ? s
                : level instanceof net.minecraft.server.level.WorldGenRegion r ? r.getLevel() : null;
        if (server == null) return null;
        return Structures1171.findNearest(server, this, pos, radius, skipKnown);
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
        ConfiguredStructureFeature1171<C> configured = new ConfiguredStructureFeature1171<>(this, config);
        UnregisteredStructures1171.made(configured);
        return configured;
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
        // the biome at sea level: 1.17's column had one biome, 1.21.1's has cave biomes far below it
        int height = QuartPos.fromBlock(context.chunkGenerator().getSeaLevel());
        Holder<Biome> biome = context.biomeSource().getNoiseBiome(QuartPos.fromSection(chunk.x) + 2, height, QuartPos.fromSection(chunk.z) + 2, state.sampler());
        if (!context.validBiome().test(biome)) return Optional.empty();
        WorldgenRandom random = new WorldgenRandom(new LegacyRandomSource(0L));
        random.setLargeFeatureSeed(context.seed(), chunk.x, chunk.z);
        StructureStart1171<?> start;
        // the chunk check sees the context too (1.16's vanilla features ask which biomes are the structure's: VanillaStructureFeature1171.validStart)
        CURRENT.set(context);
        try {
            if (startsItself()) {
                start = ownStart(context.registryAccess(), context.chunkGenerator(), context.biomeSource(), context.structureManager(), context.seed(), chunk,
                        biome.value(), context.config(), context.heightAccessor());
                if (start == null) return Optional.empty();
            } else {
                if (!isFeatureChunk(context.chunkGenerator(), context.biomeSource(), context.seed(), random, chunk, biome.value(), chunk, context.config(),
                        context.heightAccessor())) {
                    return Optional.empty();
                }
                StructureStart1171<C> made = getStartFactory().create(this, chunk.x, chunk.z, biome.value(),
                        org.kylebeep.legacyconnector.v1_16_5.migrate.Misc1165.unknownBox(), 0, context.seed());
                made.generatePieces(context.registryAccess(), context.chunkGenerator(), context.structureManager(), chunk, biome.value(), context.config(),
                        context.heightAccessor());
                start = made;
            }
        } finally {
            CURRENT.remove();
        }
        if (start.pieces.isEmpty()) return Optional.empty();
        List<StructurePiece> pieces = List.copyOf(start.pieces);
        return Optional.of((builder, c) -> pieces.forEach(builder::addPiece));
    }

    private volatile Boolean startPlaces;

    /**
     * Up to 1.17 the start placed its pieces itself ({@code postProcess} in 1.14 and 1.15, {@code placeInChunk} since 1.16), and a mod's start could do
     * more around that: vanilla's mansion filled the ground below its walls there, and mods copied it. 1.21.1 places the pieces and then calls the
     * structure's {@code afterPlace}: a start that overrides the method is made again from the placed pieces and asked, with its super call doing nothing.
     */
    @Override
    public org.kylebeep.legacyconnector.v1_18_2.world.structure.PostPlacementProcessor1182 getPostPlacementProcessor() {
        return (level, structures, generator, random, box, chunk, pieces) -> {
            if (Boolean.FALSE.equals(startPlaces) || pieces.isEmpty()) return;
            try {
                afterPlace(level, structures, generator, random, box, chunk, pieces.pieces());
            } catch (RuntimeException | LinkageError e) {
                startPlaces = false;   // the pieces stay; a chunk task that throws would never finish
                org.slf4j.LoggerFactory.getLogger("LegacyConnector").error("The structure start of {} failed after its pieces were placed; it is not asked again", getClass().getName(), e);
            }
        };
    }

    private void afterPlace(net.minecraft.world.level.WorldGenLevel level, net.minecraft.world.level.StructureManager structures, ChunkGenerator generator,
            net.minecraft.util.RandomSource random, net.minecraft.world.level.levelgen.structure.BoundingBox box, ChunkPos chunk, List<StructurePiece> pieces) {
        StructureStartFactory1171<C> factory = getStartFactory();
        if (factory == null) return;
        ChunkPos origin = new ChunkPos(pieces.get(0).getLocatorPosition());
        StructureStart1171<C> start = factory.create(this, origin.x, origin.z,
                level.getBiome(origin.getMiddleBlockPosition(generator.getSeaLevel())).value(),
                org.kylebeep.legacyconnector.v1_16_5.migrate.Misc1165.unknownBox(), 0, level.getSeed());
        if (startPlaces == null) startPlaces = StructureStart1171.overridesPlacement(start.getClass());
        if (startPlaces) start.afterPlace(level, structures, generator, random, box, chunk, pieces);
    }

    /** The spawns of a category from Forge 37's default lists (monsters and creatures). */
    List<MobSpawnSettings.SpawnerData> defaultSpawns(MobCategory category) {
        return category == MobCategory.MONSTER ? getDefaultSpawnList() : category == MobCategory.CREATURE ? getDefaultCreatureSpawnList() : List.of();
    }
}
