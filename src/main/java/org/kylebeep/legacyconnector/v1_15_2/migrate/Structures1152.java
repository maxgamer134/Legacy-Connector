package org.kylebeep.legacyconnector.v1_15_2.migrate;

import com.mojang.datafixers.util.Either;
import com.mojang.datafixers.util.Pair;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pools.StructurePoolElement;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorList;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import org.kylebeep.legacyconnector.v1_16_5.world.Biomes1165;
import org.kylebeep.legacyconnector.v1_16_5.world.Structures1165;
import org.kylebeep.legacyconnector.v1_17_1.world.structure.ConfiguredStructureFeature1171;
import org.kylebeep.legacyconnector.v1_17_1.world.structure.StructureFeature1171;
import org.kylebeep.legacyconnector.v1_17_1.world.structure.StructureStart1171;
import org.kylebeep.legacyconnector.v1_17_1.world.structure.Structures1171;
import org.kylebeep.legacyconnector.v1_18_2.migrate.RegistryNames1182;
import org.kylebeep.legacyconnector.v1_18_2.world.structure.JigsawPlacement1182;
import org.kylebeep.legacyconnector.v1_19_2.migrate.BuiltinRegistries1192;
import org.kylebeep.legacyconnector.v1_19_2.migrate.Pools1192;
import org.kylebeep.legacyconnector.v1_19_2.migrate.WorldgenData1192;

/**
 * Structures of 1.14 and 1.15 mods (forward stages Z0 and A0): their pieces' block helpers (which took any {@code LevelAccessor}), their jigsaw pools
 * and pool elements, and the id a structure started in a biome gets as a 1.21.1 structure. The structure class itself is {@link StructureFeature1171}
 * with the old methods, its placement {@link FeatureChunkPlacement1152}.
 */
public final class Structures1152 {
    private Structures1152() {}

    // ------------------------------------------------------------------ the structure as data

    /**
     * Records a structure a mod starts in a biome as a structure of the layer's data pack. 1.15 needed no id for it (its registry name was the feature's);
     * the structure takes that one, a second configuration of the same feature a number behind it.
     */
    private static final java.util.Set<Identifier> OWN_CONFIG = new java.util.HashSet<>();

    static synchronized void record(ConfiguredStructureFeature1171<?> structure) {
        if (org.kylebeep.legacyconnector.v1_16_5.world.StructureFeatures1165.structureOf(structure) != null) return;   // a vanilla structure
        if (WorldgenData1192.idOf(Registries.STRUCTURE, structure) != null) return;
        Identifier id = idOf(structure.feature);
        if (id == null) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/1.15.2").warn("Legacy Connector: the structure {} was started in a biome before it had a name; it is left out",
                    structure.feature.getClass().getName());
            return;
        }
        if (id.getNamespace().equals("minecraft")) {
            // a vanilla structure with a configuration of the mod's own, e.g. a village with its own pool
            if (OWN_CONFIG.add(id)) {
                org.slf4j.LoggerFactory.getLogger("LegacyConnector/1.15.2").warn("Legacy Connector: a mod starts {} in a biome with a configuration of its own ({}); it is left out",
                        id, structure.config == null ? "none" : structure.config.getClass().getSimpleName());
            }
            return;
        }
        Identifier free = id;
        for (int n = 2; WorldgenData1192.recordedValue(Registries.STRUCTURE, free) != null; n++) free = id.withSuffix("_" + n);
        BuiltinRegistries1192.registerData(Registries.STRUCTURE, free, structure);
    }

    /** The id of a structure feature: its registry's, the name the mod gave it, or 1.15's structure name. */
    static Identifier idOf(StructureFeature1171<?> feature) {
        Identifier id = BuiltInRegistries.STRUCTURE_TYPE.getKey(feature);
        if (id == null) id = RegistryNames1182.getRegistryName(feature);
        if (id == null) id = Identifier.tryParse(feature.getFeatureName().toLowerCase(java.util.Locale.ROOT));
        return id;
    }

    /** {@code generator.isBiomeValidStartForStructure(biome, structure)}: whether the biome starts the structure. */
    public static boolean isValidStart(ChunkGenerator generator, Biome biome, StructureFeature1171<?> structure) {
        return Biomes1152.isValidStart(biome, structure);
    }

    /** {@code generator.getStructureConfiguration(biome, structure)}: the configuration a mod started the structure with in the biome, or null. */
    public static net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration configuration(ChunkGenerator generator, Biome biome,
            StructureFeature1171<?> structure) {
        ConfiguredStructureFeature1171<?> started = Biomes1152.started(biome, structure);
        return started == null ? null : started.config;
    }

    /** {@code generator.findNearestMapFeature(level, name, pos, radius, skipKnown)}: 1.15 named the structure ({@code "Village"}). */
    public static BlockPos findNearestMapFeature(ChunkGenerator generator, net.minecraft.world.level.Level level, String name, BlockPos pos, int radius,
            boolean skipKnown) {
        StructureFeature1171<?> structure = named(name);
        return structure == null ? null : structure.getNearestGeneratedFeature(level, generator, pos, radius, skipKnown);
    }

    /** The biome manager 1.15 handed to {@code isFeatureChunk}: the generator's own biomes. */
    public static BiomeManager biomeManager(ChunkGenerator generator) {
        var source = generator.getBiomeSource();
        var sampler = Biomes1165.samplerFor(source);
        return new BiomeManager((x, y, z) -> source.getNoiseBiome(x, y, z, sampler), BiomeManager.obfuscateSeed(Misc1152.worldSeed(generator)));
    }

    /** The structure manager of a world generation level (1.15's calls did not pass it on). */
    public static StructureManager structures(LevelAccessor level) {
        if (level instanceof WorldGenRegion region) return region.getLevel().structureManager().forWorldGenRegion(region);
        return Misc1152.genLevel(level).getLevel().structureManager();
    }

    // ------------------------------------------------------------------ pieces

    /** {@code piece.generateAirColumnUp(level, x, y, z, box)} (gone in 1.17): air from there up to the first air block. */
    public static void generateAirColumnUp(StructurePiece piece, LevelAccessor level, int x, int y, int z, BoundingBox box) {
        BlockPos.MutableBlockPos pos = world(piece, x, y, z).mutable();
        if (!box.isInside(pos)) return;
        while (!level.isEmptyBlock(pos) && pos.getY() < (level.getMaxY() + 1) - 1) {
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
            pos.move(Direction.UP);
        }
    }

    /** {@code piece.createDoor(level, box, random, x, y, z, facing, door)} (gone in 1.16): both halves of the door. */
    public static void createDoor(StructurePiece piece, LevelAccessor level, BoundingBox box, Random random, int x, int y, int z, Direction facing, DoorBlock door) {
        BlockState lower = door.defaultBlockState().setValue(DoorBlock.FACING, facing);
        place(piece, level, lower, x, y, z, box);
        place(piece, level, lower.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER), x, y + 1, z, box);
    }

    private static void place(StructurePiece piece, LevelAccessor level, BlockState state, int x, int y, int z, BoundingBox box) {
        BlockPos pos = world(piece, x, y, z);
        if (!box.isInside(pos)) return;
        level.setBlock(pos, state.mirror(piece.getMirror()).rotate(piece.getRotation()), 2);
    }

    /** A piece's own coordinates in the world, as {@code StructurePiece.getWorldPos} (protected) turns them. */
    static BlockPos world(StructurePiece piece, int x, int y, int z) {
        Direction facing = piece.getOrientation();
        if (facing == null) return new BlockPos(x, y, z);
        BoundingBox box = piece.getBoundingBox();
        return switch (facing) {
            case NORTH -> new BlockPos(box.minX() + x, box.minY() + y, box.maxZ() - z);
            case SOUTH -> new BlockPos(box.minX() + x, box.minY() + y, box.minZ() + z);
            case WEST -> new BlockPos(box.maxX() - z, box.minY() + y, box.minZ() + x);
            case EAST -> new BlockPos(box.minX() + z, box.minY() + y, box.minZ() + x);
            default -> new BlockPos(x, box.minY() + y, z);
        };
    }

    // ------------------------------------------------------------------ jigsaw

    /**
     * {@code JigsawPlacement.addPieces(pool, size, factory, generator, templates, pos, pieces, random)}: 1.15 always stood the start piece on the ground
     * and always grew the boxes of small pieces, which 1.16 made two switches.
     */
    public static void addPieces(Identifier pool, int size, JigsawPlacement1182.PieceFactory factory, ChunkGenerator generator,
            StructureTemplateManager templates, BlockPos pos, List<StructurePiece> pieces, Random random) {
        var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        if (server == null) return;
        StructureTemplatePool start = server.registryAccess().lookupOrThrow(Registries.TEMPLATE_POOL).getValue(pool);
        if (start == null) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/1.15.2").warn("Legacy Connector: the template pool {} does not exist; its structure is left out", pool);
            return;
        }
        Structures1165.addPieces(server.registryAccess(), Structures1171.jigsawConfiguration(() -> start, size), factory, generator, templates, pos, pieces,
                random, true, true);
    }

    /** {@code new StructureTemplatePool(name, fallback, elements, projection)}: 1.15's list held elements, each of which took the projection. */
    public static StructureTemplatePool newPool(Identifier name, Identifier fallback, List<Pair<StructurePoolElement, Integer>> elements,
            StructureTemplatePool.Projection projection) {
        List<Pair<StructurePoolElement, Integer>> projected = new ArrayList<>();
        for (Pair<StructurePoolElement, Integer> e : elements) projected.add(Pair.of(e.getFirst().setProjection(projection), e.getSecond()));
        return Pools1192.newPool(name, fallback, projected);
    }

    /** {@code StructureTemplatePool.EMPTY} and {@code INVALID}. */
    public static StructureTemplatePool emptyPool() {
        return Pools1192.newPool(net.minecraft.data.worldgen.Pools.EMPTY.identifier(), null, List.of());
    }

    /** A 1.15 element's list of processors as the holder of a processor list. */
    public static Holder<StructureProcessorList> processors(List<StructureProcessor> processors) {
        return Holder.direct(new StructureProcessorList(List.copyOf(processors)));
    }

    public static Holder<StructureProcessorList> noProcessors() {
        return processors(List.of());
    }

    /** The template of a 1.15 single element (its name as a string). */
    public static Either<Identifier, StructureTemplate> template(String location) {
        return Either.left(Identifier.parse(location));
    }

    public static StructureTemplatePool.Projection rigid() {
        return StructureTemplatePool.Projection.RIGID;
    }

    /**
     * {@code new SinglePoolElement(location[, processors[, projection]])}: 1.15's element left the template's air out, which is 1.16's "legacy" single
     * element (1.16's plain one places it).
     */
    public static net.minecraft.world.level.levelgen.structure.pools.SinglePoolElement single(String location) {
        return single(location, List.of());
    }

    public static net.minecraft.world.level.levelgen.structure.pools.SinglePoolElement single(String location, List<StructureProcessor> processors) {
        return single(location, processors, StructureTemplatePool.Projection.RIGID);
    }

    public static net.minecraft.world.level.levelgen.structure.pools.SinglePoolElement single(String location, List<StructureProcessor> processors,
            StructureTemplatePool.Projection projection) {
        return StructurePoolElement.legacy(location, processors(processors)).apply(projection);
    }

    /** {@code new FeaturePoolElement(configuredFeature[, projection])}: the feature placed where the element is. */
    public static Holder<net.minecraft.world.level.levelgen.placement.PlacedFeature> featureHolder(ConfiguredFeature<?, ?> feature) {
        return org.kylebeep.legacyconnector.v1_16_5.world.PoolElements1165.featureHolder(() -> feature);
    }

    public static java.util.Optional<net.minecraft.world.level.levelgen.structure.templatesystem.LiquidSettings> liquid() {
        return java.util.Optional.of(net.minecraft.world.level.levelgen.structure.templatesystem.LiquidSettings.APPLY_WATERLOGGING);
    }

    public static net.minecraft.world.level.levelgen.structure.templatesystem.LiquidSettings pieceLiquid() {
        return net.minecraft.world.level.levelgen.structure.templatesystem.LiquidSettings.APPLY_WATERLOGGING;
    }

    // ------------------------------------------------------------------ a chunk's structures, by name until 1.16

    /** The structure feature of a 1.15 structure name ({@code "Village"}, or what a mod's {@code getFeatureName} answers), or null. */
    public static StructureFeature1171<?> named(String name) {
        if (name == null) return null;
        StructureFeature1171<?> structure = StructureFeature1171.STRUCTURES_REGISTRY.get(name.toLowerCase(java.util.Locale.ROOT));
        if (structure == null) structure = StructureFeature1171.STRUCTURES_REGISTRY.get(name);
        if (structure != null) return structure;
        for (Object type : BuiltInRegistries.STRUCTURE_TYPE) {
            if (type instanceof StructureFeature1171<?> feature && name.equalsIgnoreCase(feature.getFeatureName())) return feature;
        }
        return null;
    }

    public static StructureStart1171<?> getStartForFeature(ChunkAccess chunk, String name) {
        StructureFeature1171<?> structure = named(name);
        return structure == null ? null : Structures1165.getStartForFeature(chunk, structure);
    }

    public static void setStartForFeature(ChunkAccess chunk, String name, StructureStart1171<?> start) {
        StructureFeature1171<?> structure = named(name);
        if (structure != null) Structures1165.setStartForFeature(chunk, structure, start);
    }

    public static it.unimi.dsi.fastutil.longs.LongSet getReferencesForFeature(ChunkAccess chunk, String name) {
        StructureFeature1171<?> structure = named(name);
        return structure == null ? new it.unimi.dsi.fastutil.longs.LongOpenHashSet() : Structures1165.getReferencesForFeature(chunk, structure);
    }

    public static void addReferenceForFeature(ChunkAccess chunk, String name, long start) {
        StructureFeature1171<?> structure = named(name);
        if (structure != null) Structures1165.addReferenceForFeature(chunk, structure, start);
    }

    /** {@code chunk.getAllStarts()}: the names are the map's keys. */
    public static java.util.Map<String, StructureStart1171<?>> getAllStarts(ChunkAccess chunk) {
        java.util.Map<String, StructureStart1171<?>> out = new java.util.LinkedHashMap<>();
        Structures1165.getAllStarts(chunk).forEach((structure, start) -> out.put(structure.getFeatureName(), start));
        return out;
    }

    public static java.util.Map<String, it.unimi.dsi.fastutil.longs.LongSet> getAllReferences(ChunkAccess chunk) {
        java.util.Map<String, it.unimi.dsi.fastutil.longs.LongSet> out = new java.util.LinkedHashMap<>();
        Structures1165.getAllReferences(chunk).forEach((structure, starts) -> out.put(structure.getFeatureName(), starts));
        return out;
    }

    /** {@code pool.rawTemplates}, an {@code ImmutableList} in 1.14 and 1.15. */
    public static com.google.common.collect.ImmutableList<Pair<StructurePoolElement, Integer>> rawTemplates(StructureTemplatePool pool) {
        return com.google.common.collect.ImmutableList.copyOf(org.kylebeep.legacyconnector.v1_16_5.world.WorldgenData1165.poolRawTemplates(pool));
    }

    public static void setRawTemplates(StructureTemplatePool pool, com.google.common.collect.ImmutableList<Pair<StructurePoolElement, Integer>> list) {
        org.kylebeep.legacyconnector.v1_16_5.world.WorldgenData1165.setPoolRawTemplates(pool, list);
    }
}
