package org.kylepitcock.legacyconnector.v1_17_1.world.structure;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.datafixers.util.Pair;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeGenerationSettings;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePieceAccessor;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePiecesBuilder;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import net.minecraft.server.packs.PackType;
import org.kylepitcock.legacyconnector.core.pack.GeneratedPack;
import org.kylepitcock.legacyconnector.v1_18_2.world.BiomeLoading1182;
import org.kylepitcock.legacyconnector.v1_18_2.world.structure.ConfiguredStructureFeature1182;
import org.kylepitcock.legacyconnector.v1_18_2.world.structure.JigsawConfiguration1182;
import org.kylepitcock.legacyconnector.v1_18_2.world.structure.JigsawPlacement1182;
import org.kylepitcock.legacyconnector.v1_18_2.world.structure.PieceGenerator1182;
import org.kylepitcock.legacyconnector.v1_18_2.world.structure.PieceGeneratorSupplier1182;
import org.kylepitcock.legacyconnector.v1_19_2.migrate.WorldgenData1192;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * Forward stage A2 (1.17.1 to 1.18.2), structures: what 1.17 kept in code and 1.18 made data. A structure's placement grid ({@link StructureSettings1171})
 * becomes the structure set of its configured structure in the layer's data pack; the biomes mods add it to while biomes load (Forge 37's
 * {@code BiomeLoadingEvent}, {@code getStructures().add(...)}) become its biomes; and 1.17's jigsaw call assembles through the 1.18.2 path.
 */
public final class Structures1171 {
    private Structures1171() {
    }

    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/1.17.1");
    private static final Map<StructureFeature1171<?>, Set<ResourceLocation>> BIOMES = new ConcurrentHashMap<>();
    private static final Set<StructureFeature1171<?>> ADAPTS = ConcurrentHashMap.newKeySet();
    private static final Map<StructureFeature1171<?>, HolderSet<Biome>> RESOLVED = new ConcurrentHashMap<>();
    private static volatile Object resolvedFor;
    private static volatile boolean warnedNoContext;
    private static volatile StructureSettings1171 shared;
    private static volatile boolean installed;

    /** Called by the mod class: the structure sets of 1.17 structures go into the layer's data pack. */
    public static void install() {
        if (installed) return;
        installed = true;
        GeneratedPack.addContributor((type, out) -> {
            if (type == PackType.SERVER_DATA) structureSets(out);
        });
    }

    // ------------------------------------------------------------------ placement

    /** A structure set per 1.17 configured structure registered in code whose feature has a placement grid (1.17 placed no structure without one). */
    private static void structureSets(Map<String, Supplier<byte[]>> out) {
        for (Map.Entry<ResourceLocation, Object> e : WorldgenData1192.recorded(Registries.STRUCTURE).entrySet()) {
            if (!(e.getValue() instanceof ConfiguredStructureFeature1171<?> c)) continue;
            StructureFeatureConfiguration1171 grid = grid((StructureFeature1171<?>) c.feature);
            if (grid == null) continue;
            JsonObject set = structureSet(e.getKey().toString(), grid);
            byte[] bytes = set.toString().getBytes(StandardCharsets.UTF_8);
            out.put("data/" + e.getKey().getNamespace() + "/worldgen/structure_set/" + e.getKey().getPath() + ".json", () -> bytes);
        }
    }

    /**
     * The structure set of one structure placed on a 1.16/1.17 grid: a random spread with the grid's spacing, separation and salt (spacing at least 1,
     * separation below the spacing, as 1.21.1's codec requires; 1.17 clamped the same way when it drew the offset).
     */
    static JsonObject structureSet(String structure, StructureFeatureConfiguration1171 grid) {
        JsonObject set = new JsonObject();
        JsonArray structures = new JsonArray();
        JsonObject entry = new JsonObject();
        entry.addProperty("structure", structure);
        entry.addProperty("weight", 1);
        structures.add(entry);
        set.add("structures", structures);
        JsonObject placement = new JsonObject();
        placement.addProperty("type", "minecraft:random_spread");
        int spacing = Math.max(1, grid.spacing());
        placement.addProperty("spacing", spacing);
        placement.addProperty("separation", Math.max(0, Math.min(grid.separation(), spacing - 1)));
        placement.addProperty("salt", grid.salt());
        set.add("placement", placement);
        return set;
    }

    private static StructureFeatureConfiguration1171 grid(StructureFeature1171<?> feature) {
        StructureSettings1171 s = shared;
        if (s != null && s.structureConfig != null && s.structureConfig.get(feature) != null) return s.structureConfig.get(feature);
        return StructureSettings1171.DEFAULTS.get(feature);
    }

    /** {@code generator.getSettings()}: one shared instance (see {@link StructureSettings1171}). */
    public static StructureSettings1171 settings(ChunkGenerator generator) {
        StructureSettings1171 s = shared;
        if (s == null) {
            synchronized (Structures1171.class) {
                if (shared == null) shared = new StructureSettings1171(true);
                s = shared;
            }
        }
        return s;
    }

    /** {@code noiseSettings.structureSettings()}: the same shared instance. */
    public static StructureSettings1171 settings(net.minecraft.world.level.levelgen.NoiseGeneratorSettings settings) {
        return settings((ChunkGenerator) null);
    }

    // ------------------------------------------------------------------ biomes

    /** {@code generation.getStructures()}: a list whose additions put the structure into the biome being loaded. */
    public static List<Supplier<?>> structures(BiomeGenerationSettings.PlainBuilder builder) {
        ResourceLocation biome = BiomeLoading1182.biomeOf(builder);
        return new ArrayList<>() {
            @Override
            public boolean add(Supplier<?> s) {
                record(biome, s == null ? null : s.get());
                return super.add(s);
            }
        };
    }

    /** {@code generation.addStructureStart(configuredStructure)}. */
    public static BiomeGenerationSettings.Builder addStructureStart(BiomeGenerationSettings.PlainBuilder builder, ConfiguredStructureFeature1182<?> structure) {
        record(BiomeLoading1182.biomeOf(builder), structure);
        return builder instanceof BiomeGenerationSettings.Builder b ? b : null;
    }

    private static void record(ResourceLocation biome, Object structure) {
        if (biome == null || !(structure instanceof ConfiguredStructureFeature1182<?> c) || !(c.feature instanceof StructureFeature1171<?> f)) return;
        BIOMES.computeIfAbsent(f, k -> ConcurrentHashMap.newKeySet()).add(biome);
        RESOLVED.remove(f);
    }

    /** The biomes of a 1.17 feature in the running world, or null before biomes loaded. */
    static HolderSet<Biome> biomes(StructureFeature1171<?> feature) {
        Set<ResourceLocation> ids = BIOMES.get(feature);
        if (ids == null) return null;
        var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        if (server == null) return null;
        Registry<Biome> registry = server.registryAccess().registryOrThrow(Registries.BIOME);
        if (resolvedFor != registry) {
            RESOLVED.clear();
            resolvedFor = registry;
        }
        return RESOLVED.computeIfAbsent(feature, f -> {
            List<Holder<Biome>> holders = new ArrayList<>();
            for (ResourceLocation id : ids) registry.getHolder(ResourceKey.create(Registries.BIOME, id)).ifPresent(holders::add);
            return HolderSet.direct(holders);
        });
    }

    static void adaptsTerrain(StructureFeature1171<?> feature) {
        ADAPTS.add(feature);
    }

    static boolean adaptsTerrain1171(StructureFeature1171<?> feature) {
        return ADAPTS.contains(feature) || StructureFeature1171.NOISE_AFFECTING_FEATURES.contains(feature);
    }

    // ------------------------------------------------------------------ jigsaw

    /** 1.17's {@code new JigsawConfiguration(() -> pool, size)}. */
    public static JigsawConfiguration1182 jigsawConfiguration(Supplier<StructureTemplatePool> startPool, int size) {
        return new JigsawConfiguration1182(Holder.direct(startPool.get()), size);
    }

    /** 1.17's {@code config.startPool()} (a supplier). */
    public static Supplier<StructureTemplatePool> startPool(JigsawConfiguration1182 config) {
        Holder<StructureTemplatePool> pool = config.startPool();
        return pool::value;
    }

    /**
     * 1.17's {@code JigsawPlacement.addPieces(registries, config, factory, generator, templates, pos, pieces, random, expansionHack, project, level)}: the
     * 1.18.2 assembly in the generation context of the start being generated; the pieces go to the start (or the accessor given).
     */
    public static void addPieces(RegistryAccess registries, JigsawConfiguration1182 config, JigsawPlacement1182.PieceFactory factory, ChunkGenerator generator,
            StructureTemplateManager templates, BlockPos pos, StructurePieceAccessor pieces, Random random, boolean expansionHack, boolean projectToHeightmap,
            LevelHeightAccessor level) {
        PieceGeneratorSupplier1182.Context<?> context = StructureFeature1171.CURRENT.get();
        if (context == null) {
            if (!warnedNoContext) {
                warnedNoContext = true;
                LOG.warn("Legacy Connector: a 1.17 jigsaw structure was assembled outside a structure start; it is left out");
            }
            return;
        }
        PieceGeneratorSupplier1182.Context<JigsawConfiguration1182> jigsaw = new PieceGeneratorSupplier1182.Context<>(context.chunkGenerator(),
                context.biomeSource(), context.seed(), context.chunkPos(), config, context.heightAccessor(), context.validBiome(), context.structureManager(),
                context.registryAccess(), context.generation());
        Optional<PieceGenerator1182<JigsawConfiguration1182>> made = JigsawPlacement1182.addPieces(jigsaw, factory, pos, expansionHack, projectToHeightmap);
        if (made.isEmpty()) return;
        StructurePiecesBuilder builder = new StructurePiecesBuilder();
        made.get().generatePieces(builder, null);
        builder.build().pieces().forEach(pieces::addPiece);
    }

    // ------------------------------------------------------------------ locate

    /** 1.17's {@code level.findNearestMapFeature(feature, pos, radius, skipKnown)}: the nearest structure of that feature. */
    public static BlockPos findNearest(ServerLevel level, StructureFeature1171<?> feature, BlockPos pos, int radius, boolean skipKnown) {
        Registry<Structure> registry = level.registryAccess().registryOrThrow(Registries.STRUCTURE);
        List<Holder<Structure>> of = new ArrayList<>();
        registry.holders().forEach(h -> {
            if (h.value().type() == feature) of.add(h);
        });
        if (of.isEmpty()) return null;
        Pair<BlockPos, Holder<Structure>> found = level.getChunkSource().getGenerator().findNearestMapStructure(level, HolderSet.direct(of), pos, radius, skipKnown);
        return found == null ? null : found.getFirst();
    }

    /** 1.17's {@code generator.findNearestMapFeature(level, feature, pos, radius, skipKnown)}. */
    public static BlockPos findNearest(ChunkGenerator generator, ServerLevel level, StructureFeature1171<?> feature, BlockPos pos, int radius, boolean skipKnown) {
        return findNearest(level, feature, pos, radius, skipKnown);
    }
}
