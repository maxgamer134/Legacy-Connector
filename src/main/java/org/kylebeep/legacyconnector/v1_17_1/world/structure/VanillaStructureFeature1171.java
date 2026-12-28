package org.kylebeep.legacyconnector.v1_17_1.world.structure;

import com.mojang.serialization.Codec;
import java.util.Set;
import java.util.stream.Collectors;
import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.level.levelgen.structure.Structure;
import org.kylebeep.legacyconnector.v1_15_2.migrate.VillageConfiguration1152;
import org.kylebeep.legacyconnector.v1_18_2.world.structure.Generators1182;
import org.kylebeep.legacyconnector.v1_18_2.world.structure.JigsawConfiguration1182;
import org.kylebeep.legacyconnector.v1_18_2.world.structure.MineshaftConfiguration1182;
import org.kylebeep.legacyconnector.v1_18_2.world.structure.OceanRuinConfiguration1182;
import org.kylebeep.legacyconnector.v1_18_2.world.structure.PieceGeneratorSupplier1182;
import org.kylebeep.legacyconnector.v1_18_2.world.structure.ShipwreckConfiguration1182;

/**
 * A vanilla structure feature of 1.16 and 1.17 ({@code StructureFeature.VILLAGE}, {@code MINESHAFT}, ...), seen by its 1.21.1 structures: 1.18 split
 * several features into one structure per variant (five villages, seven ruined portals), so the view lists their ids. Mods name these constants to
 * ask the world about vanilla structures ({@code getStructureAt(pos, true, StructureFeature.VILLAGE)}), to list them as terrain adapting, or to keep
 * them off their own placement grid; the view answers the questions and places nothing of its own.
 * <p>The vanilla features with a class of their own in 1.16 and 1.17 ({@code OceanMonumentFeature}, {@code SwamplandHutFeature}, ...) are subclasses:
 * their constant is such a view of that class (so {@code instanceof} and the constant's 1.16 type hold), and a mod's own subclass (made with the
 * codec alone) is a structure of its own that generates as 1.16's did. Such a mod structure names no vanilla structures; it matches the world's
 * structures of its own type.
 */
public class VanillaStructureFeature1171 extends StructureFeature1171<FeatureConfiguration> {
    private final String name;
    /** The view's 1.21.1 structures in the order given (the first valid one places). */
    private final java.util.List<Identifier> structureOrder;
    private final Set<Identifier> structures;

    VanillaStructureFeature1171(String name, String... structures) {
        this(NoneFeatureConfiguration.CODEC, name, structures);
    }

    /** A view ({@code name} and the 1.21.1 structures given) or, with a null name, a mod's own structure of this class. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    protected VanillaStructureFeature1171(Codec<? extends FeatureConfiguration> codec, String name, String... structures) {
        super((Codec) codec);
        this.name = name;
        this.structures = java.util.Arrays.stream(structures).map(Identifier::withDefaultNamespace).collect(Collectors.toUnmodifiableSet());
        this.structureOrder = java.util.Arrays.stream(structures).map(Identifier::withDefaultNamespace).toList();
    }

    /** The ids of the 1.21.1 structures this feature became (none for a mod's own structure of this class). */
    public Set<Identifier> structures() {
        return structures;
    }

    /** The 1.16 name of the vanilla feature this view stands for ({@code stronghold}, {@code village}, ...); null for a mod's own structure. */
    String viewName() {
        return name;
    }

    /** Whether this is the view of a vanilla feature (a constant), not a mod's own structure. */
    public boolean isVanillaView() {
        return name != null;
    }

    /** A mod configured the vanilla feature: with one of vanilla's own configurations it is the vanilla structure of that kind, not one of the mod's. */
    @Override
    public ConfiguredStructureFeature1171<FeatureConfiguration> configured(FeatureConfiguration config) {
        ConfiguredStructureFeature1171<FeatureConfiguration> configured = super.configured(config);
        Identifier structure = structureFor(config);
        if (structure != null) org.kylebeep.legacyconnector.v1_16_5.world.StructureFeatures1165.standsFor(configured, structure);
        return configured;
    }

    /** The 1.21.1 structure an old configuration of this vanilla feature describes, or null (a pool of the mod's own, a mod's own structure). */
    private Identifier structureFor(FeatureConfiguration config) {
        if (!isVanillaView()) return null;
        String of = switch (config) {
            case MineshaftConfiguration1182 c -> c.type == net.minecraft.world.level.levelgen.structure.structures.MineshaftStructure.Type.MESA ? "mineshaft_mesa" : "mineshaft";
            case ShipwreckConfiguration1182 c -> c.isBeached ? "shipwreck_beached" : "shipwreck";
            case OceanRuinConfiguration1182 c -> c.biomeTemp == net.minecraft.world.level.levelgen.structure.structures.OceanRuinStructure.Type.WARM ? "ocean_ruin_warm" : "ocean_ruin_cold";
            case VillageConfiguration1152 c -> {
                String[] pool = c.startPool.getPath().split("/");   // village/<kind>/town_centers
                yield c.startPool.getNamespace().equals("minecraft") && pool.length > 1 ? "village_" + pool[1] : "";
            }
            case JigsawConfiguration1182 c -> "";
            default -> structureOrder.size() == 1 ? structureOrder.get(0).getPath() : "";
        };
        Identifier id = Identifier.withDefaultNamespace(of.isEmpty() ? "none" : of);
        return structures.contains(id) ? id : null;
    }

    /** Whether a structure of the world is one of this feature's. */
    public boolean matches(Holder<Structure> structure) {
        if (!isVanillaView()) return structure.value().type() == this;
        return structure.unwrapKey().map(k -> structures.contains(k.identifier())).orElse(false);
    }

    @Override
    public StructureStartFactory1171<FeatureConfiguration> getStartFactory() {
        return new StructureStartFactory1171<>() {
            @Override
            public StructureStart1171<FeatureConfiguration> create(StructureFeature1171<FeatureConfiguration> feature, net.minecraft.world.level.ChunkPos chunk,
                    int references, long seed) {
                return new StructureStart1171<>(feature, chunk, references, seed) {};
            }
        };
    }

    /**
     * 1.16's {@code generate(...)} of a vanilla view with no 1.16 pieces of its own (mineshaft, village, shipwreck, ruined portal, ...), for a generator
     * that places structures itself: on the grid it passes, in a chunk 1.16's own chance picks (mineshaft, buried treasure, pillager outpost), the
     * first of the view's 1.21.1 structures that is valid there (its biomes; the village of the biome) generates as the world's own would.
     */
    @Override
    public StructureStart1171<?> generate(net.minecraft.core.RegistryAccess registries, ChunkGenerator generator, BiomeSource biomeSource,
            net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager templates, long seed, net.minecraft.world.level.ChunkPos chunk,
            Biome biome, int references, net.minecraft.world.level.levelgen.WorldgenRandom random, StructureFeatureConfiguration1171 grid,
            FeatureConfiguration config) {
        if (getClass() != VanillaStructureFeature1171.class || !isVanillaView() || registries == null)
            return super.generate(registries, generator, biomeSource, templates, seed, chunk, biome, references, random, grid, config);
        net.minecraft.world.level.ChunkPos potential = getPotentialFeatureChunk(grid, seed, random, chunk.x(), chunk.z());
        if (chunk.x() != potential.x() || chunk.z() != potential.z() || !chance116(seed, chunk)) return StructureStart1171.INVALID_START;
        RandomState state = randomState(generator);
        if (state == null) return StructureStart1171.INVALID_START;
        LevelHeightAccessor heights = heights(generator);
        var registry = registries.lookupOrThrow(net.minecraft.core.registries.Registries.STRUCTURE);
        for (Identifier id : structureOrder) {
            Structure structure = registry.getValue(id);
            if (structure == null) continue;
            net.minecraft.core.HolderSet<Biome> biomes = structure.biomes();
            net.minecraft.world.level.levelgen.structure.StructureStart start = structure.generate(registries, generator, biomeSource, state, templates, seed,
                    chunk, references, heights, biomes::contains);
            if (start.isValid()) return StructureStart1171.of(start, this);
        }
        return StructureStart1171.INVALID_START;
    }

    /** 1.16's own per-chunk chance of the features placed on a one-chunk grid (their configuration's probability), with 1.16's seeding. */
    private boolean chance116(long seed, net.minecraft.world.level.ChunkPos chunk) {
        net.minecraft.world.level.levelgen.WorldgenRandom random = new net.minecraft.world.level.levelgen.WorldgenRandom(new net.minecraft.world.level.levelgen.LegacyRandomSource(0L));
        switch (name) {
            case "mineshaft" -> {
                random.setLargeFeatureSeed(seed, chunk.x(), chunk.z());
                return random.nextDouble() < 0.004;
            }
            case "buried_treasure" -> {
                random.setLargeFeatureWithSalt(seed, chunk.x(), chunk.z(), 10387320);
                return random.nextFloat() < 0.01F;
            }
            case "pillager_outpost" -> {
                int i = chunk.x() >> 4, j = chunk.z() >> 4;
                random.setSeed((long) (i ^ j << 4) ^ seed);
                random.nextInt();
                return random.nextInt(5) == 0;
            }
            default -> {
                return true;
            }
        }
    }

    @Override
    public String getFeatureName() {
        return name != null ? name : super.getFeatureName();
    }

    @Override
    public String toString() {
        return name != null ? "StructureFeature[" + name + "]" : super.toString();
    }

    // ------------------------------------------------------------------ what 1.16's vanilla features asked the generator

    private static PieceGeneratorSupplier1182.Context<?> context() {
        return StructureFeature1171.CURRENT.get();
    }

    /** The random state of the generator (the start being generated, else the generator's level). */
    static RandomState randomState(ChunkGenerator generator) {
        PieceGeneratorSupplier1182.Context<?> context = context();
        if (context != null && context.generation() != null) return context.generation().randomState();
        return Generators1182.randomState(generator);
    }

    /** The heights of the generator's world (the start being generated, else the generator's own). */
    static LevelHeightAccessor heights(ChunkGenerator generator) {
        PieceGeneratorSupplier1182.Context<?> context = context();
        if (context != null && context.heightAccessor() != null) return context.heightAccessor();
        return LevelHeightAccessor.create(generator.getMinY(), generator.getGenDepth());
    }

    /** 1.16's {@code generator.getFirstOccupiedHeight(x, z, WORLD_SURFACE_WG)}. */
    static int firstOccupiedHeight(ChunkGenerator generator, int x, int z) {
        return generator.getFirstOccupiedHeight(x, z, Heightmap.Types.WORLD_SURFACE_WG, heights(generator), randomState(generator));
    }

    /** 1.16's {@code biomeSource.getBiomesWithin(x, y, z, radius)}. */
    static Set<Holder<Biome>> biomesWithin(BiomeSource source, ChunkGenerator generator, int x, int y, int z, int radius) {
        return source.getBiomesWithin(x, y, z, radius, randomState(generator).sampler());
    }

    /**
     * 1.16's {@code biome.getGenerationSettings().isValidStart(feature)}: the biome is one of the structure's (1.21.1 lists a structure's biomes on the
     * structure; the start being generated knows them). Outside generation every biome is.
     */
    static boolean validStart(Holder<Biome> biome) {
        PieceGeneratorSupplier1182.Context<?> context = context();
        return context == null || context.validBiome() == null || context.validBiome().test(biome);
    }

    static boolean oceanOrRiver(Holder<Biome> biome) {
        return biome.is(net.minecraft.tags.BiomeTags.IS_OCEAN) || biome.is(net.minecraft.tags.BiomeTags.IS_RIVER);
    }
}
