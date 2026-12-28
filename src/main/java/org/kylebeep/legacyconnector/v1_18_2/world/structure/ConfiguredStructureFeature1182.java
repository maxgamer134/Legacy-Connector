package org.kylebeep.legacyconnector.v1_18_2.world.structure;

import java.util.Map;
import java.util.Optional;
import net.minecraft.core.HolderSet;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureSpawnOverride;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.TerrainAdjustment;
import net.minecraft.world.level.levelgen.structure.pieces.PiecesContainer;

/**
 * Minecraft 1.18.2's {@code ConfiguredStructureFeature}: a structure feature with its configuration, biomes, spawn overrides and noise adaptation.
 * It is a 1.21.1 {@link Structure}: the world places it the native way (structure sets, starts, references, locate); its start is decided by the
 * feature's 1.18.2 piece generator supplier, which checks the biomes itself as in 1.18.2, and its pieces come from the 1.18.2 piece generator.
 */
public class ConfiguredStructureFeature1182<C extends FeatureConfiguration> extends Structure {
    public final StructureFeature1182<C> feature;
    public final C config;
    /**
     * 1.18.2's field {@code spawnOverrides}: mods widened it with an access transformer and replaced it to add their mobs to a structure (an
     * {@code ImmutableMap} copy with one more category). {@link #spawnOverrides()} reads it, so such a write takes effect.
     */
    public volatile Map<MobCategory, StructureSpawnOverride> spawnOverrides;

    public ConfiguredStructureFeature1182(StructureFeature1182<C> feature, C config, HolderSet<Biome> biomes, boolean adaptNoise,
            Map<MobCategory, StructureSpawnOverride> spawnOverrides) {
        this(feature, config, new StructureSettings(biomes, spawnOverrides, feature.step(), adaptNoise ? TerrainAdjustment.BEARD_THIN : TerrainAdjustment.NONE));
    }

    /** The structure as decoded from data (a subclass's codec makes its own: 1.17's ConfiguredStructureFeature1171). */
    protected ConfiguredStructureFeature1182(StructureFeature1182<C> feature, C config, StructureSettings settings) {
        super(settings);
        this.feature = feature;
        this.config = config;
        this.spawnOverrides = settings.spawnOverrides();
    }

    /** The step of the feature (1.18.2 read it from the feature, which a mod may set after the structure was made). */
    @Override
    public GenerationStep.Decoration step() {
        return feature.step();
    }

    /** The structure's own spawn overrides, plus what mods gathered for its feature (Forge 1.18.2's event); the structure's own win. */
    @Override
    public Map<MobCategory, StructureSpawnOverride> spawnOverrides() {
        Map<MobCategory, StructureSpawnOverride> own = spawnOverrides;
        Map<MobCategory, StructureSpawnOverride> gathered = feature.gatheredSpawns();
        if (gathered.isEmpty()) return own;
        Map<MobCategory, StructureSpawnOverride> out = new java.util.EnumMap<>(MobCategory.class);
        out.putAll(gathered);
        out.putAll(own);
        return out;
    }

    @Override
    public StructureType<?> type() {
        return feature;
    }

    /** 1.18.2's start check: the supplier decides, with its own biome checks (1.21.1 would also test the biome at the start position). */
    @Override
    public Optional<GenerationStub> findValidGenerationPoint(GenerationContext context) {
        return findGenerationPoint(context);
    }

    @Override
    protected Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
        PieceGeneratorSupplier1182.Context<C> supplierContext = new PieceGeneratorSupplier1182.Context<>(context.chunkGenerator(), context.biomeSource(),
                context.seed(), context.chunkPos(), config, context.heightAccessor(), context.validBiome(), context.structureTemplateManager(),
                context.registryAccess(), context);
        Optional<PieceGenerator1182<C>> generator;
        try {
            generator = Generators1182.with(context.randomState(), () -> feature.pieceGeneratorSupplier().createGenerator(supplierContext));
        } catch (RuntimeException | LinkageError e) {
            failed(e);
            return Optional.empty();
        }
        if (generator.isEmpty()) return Optional.empty();
        PieceGenerator1182<C> pieces = generator.get();
        ChunkPos chunk = context.chunkPos();
        return Optional.of(new GenerationStub(chunk.getMiddleBlockPosition(context.heightAccessor().getMinY()), builder -> {
            try {
                Generators1182.with(context.randomState(), () -> {
                    pieces.generatePieces(builder, new PieceGenerator1182.Context<>(config, context.chunkGenerator(), context.structureTemplateManager(), chunk,
                            context.heightAccessor(), context.random(), context.seed()));
                    return null;
                });
            } catch (RuntimeException | LinkageError e) {
                builder.clear();   // no half structure: an empty start is no structure
                failed(e);
            }
        }));
    }

    private static final org.slf4j.Logger LOGGER = org.slf4j.LoggerFactory.getLogger("LegacyConnector");
    private volatile boolean reported;

    /**
     * A failure in the 1.18.2 structure's own start or piece code: the structure is left out of this chunk, and the first failure of each structure is
     * logged (attributed to its mod). A chunk generation task that throws is never finished, which stalls a world (the server waits for the chunk).
     */
    private void failed(Throwable e) {
        if (reported) return;
        reported = true;
        LOGGER.error("1.18.2 structure {} ({}) failed to generate and is left out where it fails",
                net.minecraft.core.registries.BuiltInRegistries.STRUCTURE_TYPE.getKey(feature), feature.getClass().getName(), e);
    }

    @Override
    public void afterPlace(WorldGenLevel level, StructureManager structures, ChunkGenerator generator, RandomSource random, BoundingBox box, ChunkPos chunk,
            PiecesContainer pieces) {
        feature.getPostPlacementProcessor().afterPlace(level, structures, generator, random, box, chunk, pieces);
    }
}
