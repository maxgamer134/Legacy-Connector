package org.kylepitcock.legacyconnector.v1_16_5.world;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeGenerationSettings;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.StructureAccess;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructurePieceAccessor;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import org.kylepitcock.legacyconnector.v1_17_1.world.structure.ConfiguredStructureFeature1171;
import org.kylepitcock.legacyconnector.v1_17_1.world.structure.StructureFeature1171;
import org.kylepitcock.legacyconnector.v1_17_1.world.structure.StructureStart1171;
import org.kylepitcock.legacyconnector.v1_17_1.world.structure.Structures1171;
import org.kylepitcock.legacyconnector.v1_17_1.world.structure.VanillaStructureFeature1171;
import org.kylepitcock.legacyconnector.v1_18_2.migrate.Random1182;
import org.kylepitcock.legacyconnector.v1_18_2.world.structure.JigsawConfiguration1182;
import org.kylepitcock.legacyconnector.v1_18_2.world.structure.JigsawPlacement1182;

/**
 * Forward stage A1 (1.16.5 to 1.17.1), structures: the 1.16 calls on structure features that 1.18 made {@link Structure}s and 1.17 gave a height
 * accessor. A 1.16 feature (a {@link StructureFeature1171}) stands for the structures of the world made with it (its own structure type, or the vanilla
 * structures a {@link VanillaStructureFeature1171} constant names); a start of the world is handed out as the 1.16 start viewing it
 * ({@link StructureStart1171#of}). Template placement takes the 1.16 forms (no second position, no flags, {@code java.util.Random}).
 */
public final class Structures1165 {
    private Structures1165() {}

    // ------------------------------------------------------------------ features and the structures of the world

    /** Whether {@code structure} is one of {@code feature}'s. */
    public static boolean matches(Holder<Structure> structure, StructureFeature1171<?> feature) {
        if (feature == null || structure == null) return false;
        if (feature instanceof VanillaStructureFeature1171 vanilla) return vanilla.matches(structure);
        return structure.value().type() == feature;
    }

    static Predicate<Structure> predicate(RegistryAccess registries, StructureFeature1171<?> feature) {
        var registry = registries.registryOrThrow(Registries.STRUCTURE);
        return s -> registry.getResourceKey(s).flatMap(registry::getHolder).map(h -> matches(h, feature)).orElse(s.type() == feature);
    }

    static List<Holder<Structure>> structuresOf(RegistryAccess registries, StructureFeature1171<?> feature) {
        List<Holder<Structure>> out = new ArrayList<>();
        registries.registryOrThrow(Registries.STRUCTURE).holders().forEach(h -> {
            if (matches(h, feature)) out.add(h);
        });
        return out;
    }

    private static RegistryAccess registries() {
        MinecraftServer server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        return server == null ? null : server.registryAccess();
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static StructureStart1171<?> view(StructureStart start, StructureFeature1171<?> feature) {
        if (start == null || !start.isValid()) return StructureStart1171.INVALID_START;
        return StructureStart1171.of(start, (StructureFeature1171) feature);
    }

    /** 1.16 {@code structures.getStructureAt(pos, insidePiece, feature)}: the start of that feature there (inside one of its pieces if asked). */
    public static StructureStart1171<?> getStructureAt(StructureManager structures, BlockPos pos, boolean insidePiece, StructureFeature1171<?> feature) {
        if (insidePiece) return view(structures.getStructureWithPieceAt(pos, h -> matches(h, feature)), feature);
        for (Holder<Structure> h : structuresOf(structures.registryAccess(), feature)) {
            StructureStart start = structures.getStructureAt(pos, h.value());
            if (start != null && start.isValid()) return view(start, feature);
        }
        return StructureStart1171.INVALID_START;
    }

    /** 1.16 {@code structures.startsForFeature(section, feature)}. */
    public static Stream<? extends StructureStart1171<?>> startsForFeature(StructureManager structures, SectionPos section, StructureFeature1171<?> feature) {
        return structures.startsForStructure(section.chunk(), predicate(structures.registryAccess(), feature)).stream().map(s -> view(s, feature));
    }

    /** 1.16 {@code level.startsForFeature(section, feature)} of a world generation region or a server level. */
    public static Stream<? extends StructureStart1171<?>> startsForFeature(LevelAccessor level, SectionPos section, StructureFeature1171<?> feature) {
        StructureManager manager = managerOf(level);
        return manager == null ? Stream.empty() : startsForFeature(manager, section, feature);
    }

    static StructureManager managerOf(LevelAccessor level) {
        if (level instanceof WorldGenRegion region) return region.getLevel().structureManager().forWorldGenRegion(region);
        if (level instanceof ServerLevel server) return server.structureManager();
        if (level instanceof ServerLevelAccessor accessor) return accessor.getLevel().structureManager();
        return null;
    }

    /** 1.16 {@code structures.getStartForFeature(section, feature, chunk)}. */
    public static StructureStart1171<?> getStartForFeature(StructureManager structures, SectionPos section, StructureFeature1171<?> feature,
            StructureAccess chunk) {
        for (Holder<Structure> h : structuresOf(structures.registryAccess(), feature)) {
            StructureStart start = structures.getStartForStructure(section, h.value(), chunk);
            if (start != null) return view(start, feature);
        }
        return null;
    }

    /** 1.16 {@code chunk.getStartForFeature(feature)}. */
    public static StructureStart1171<?> getStartForFeature(ChunkAccess chunk, StructureFeature1171<?> feature) {
        RegistryAccess registries = registries();
        if (registries == null) return null;
        Predicate<Structure> of = predicate(registries, feature);
        for (Map.Entry<Structure, StructureStart> e : chunk.getAllStarts().entrySet()) {
            if (of.test(e.getKey())) return view(e.getValue(), feature);
        }
        return null;
    }

    /** 1.16 {@code chunk.getReferencesForFeature(feature)}: the references to every structure of the feature. */
    public static LongSet getReferencesForFeature(ChunkAccess chunk, StructureFeature1171<?> feature) {
        RegistryAccess registries = registries();
        LongSet out = new LongOpenHashSet();
        if (registries == null) return out;
        Predicate<Structure> of = predicate(registries, feature);
        for (Map.Entry<Structure, LongSet> e : chunk.getAllReferences().entrySet()) {
            if (of.test(e.getKey())) out.addAll(e.getValue());
        }
        return out;
    }

    /** 1.16 {@code biomeSource.canGenerateStructure(feature)}: whether one of the feature's structures may be in one of the source's biomes. */
    public static boolean canGenerateStructure(BiomeSource source, StructureFeature1171<?> feature) {
        RegistryAccess registries = registries();
        if (registries == null) return true;
        var biomes = source.possibleBiomes();
        for (Holder<Structure> h : structuresOf(registries, feature)) {
            for (Holder<Biome> b : h.value().biomes()) if (biomes.contains(b)) return true;
        }
        return false;
    }

    /** 1.16 {@code settings.isValidStart(feature)}: whether the biome with these settings is one of a structure's of the feature (true when unknown). */
    public static boolean isValidStart(BiomeGenerationSettings settings, StructureFeature1171<?> feature) {
        RegistryAccess registries = registries();
        if (registries == null) return true;
        Holder<Biome> biome = null;
        for (Holder<Biome> b : registries.registryOrThrow(Registries.BIOME).holders().toList()) {
            if (b.value().getGenerationSettings() == settings) {
                biome = b;
                break;
            }
        }
        if (biome == null) return true;
        for (Holder<Structure> h : structuresOf(registries, feature)) if (h.value().biomes().contains(biome)) return true;
        return false;
    }

    /** 1.16 {@code settings.structures()}: 1.18 biomes list no structure starts (structures name their biomes); empty. */
    public static Collection<java.util.function.Supplier<ConfiguredStructureFeature1171<?>>> structures(BiomeGenerationSettings settings) {
        return List.of();
    }

    /**
     * 1.16 {@code FlatLevelGeneratorSettings.STRUCTURE_FEATURES}: the structures a superflat world could have. 1.18 superflat worlds list structure
     * sets in their settings; mods put theirs in this map, which is kept (and read by nothing else).
     */
    public static final Map<StructureFeature1171<?>, ConfiguredStructureFeature1171<?>> FLAT_STRUCTURES = new ConcurrentHashMap<>();

    public static Map<StructureFeature1171<?>, ConfiguredStructureFeature1171<?>> flatStructureFeatures() {
        return FLAT_STRUCTURES;
    }

    // ------------------------------------------------------------------ pieces

    /** The box a 1.16 piece starts with ({@code StructurePiece(type, genDepth)}); the piece sets its own. */
    public static BoundingBox box() {
        return new BoundingBox(0, 0, 0, 0, 0, 0);
    }

    /** A 1.16 start's piece list as the accessor 1.17's assembly fills. */
    public static StructurePieceAccessor accessor(List<StructurePiece> pieces) {
        return new StructurePieceAccessor() {
            @Override
            public void addPiece(StructurePiece piece) {
                pieces.add(piece);
            }

            @Override
            public StructurePiece findCollisionPiece(BoundingBox box) {
                for (StructurePiece p : pieces) if (p.getBoundingBox().intersects(box)) return p;
                return null;
            }
        };
    }

    /** 1.16 {@code JigsawManager.addPieces(registries, config, factory, generator, templates, pos, pieces, random, expansionHack, project)}. */
    public static void addPieces(RegistryAccess registries, JigsawConfiguration1182 config, JigsawPlacement1182.PieceFactory factory, ChunkGenerator generator,
            StructureTemplateManager templates, BlockPos pos, List<StructurePiece> pieces, Random random, boolean expansionHack, boolean projectToHeightmap) {
        Structures1171.addPieces(registries, config, factory, generator, templates, pos, accessor(pieces), random, expansionHack, projectToHeightmap,
                Generators1165.heightOf(generator));
    }

    /** The template manager of a piece's load context (1.16 piece loaders took the template manager). */
    public static StructureTemplateManager templates(StructurePieceSerializationContext context) {
        return context.structureTemplateManager();
    }

    /** The level of a piece's load context (1.17 piece loaders took the server level): the overworld. */
    public static ServerLevel level(StructurePieceSerializationContext context) {
        MinecraftServer server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        return server == null ? null : server.overworld();
    }

    // ------------------------------------------------------------------ templates

    /** 1.16 {@code template.placeInWorld(level, pos, settings, random)}: placed at {@code pos} with block updates to clients (flag 2). */
    public static void placeInWorld(StructureTemplate template, ServerLevelAccessor level, BlockPos pos, StructurePlaceSettings settings, Random random) {
        template.placeInWorld(level, pos, pos, settings, Random1182.source(random), 2);
    }

    /** 1.16 {@code template.placeInWorldChunk(level, pos, settings, random)}: as placeInWorld, within the chunk the settings name. */
    public static void placeInWorldChunk(StructureTemplate template, ServerLevelAccessor level, BlockPos pos, StructurePlaceSettings settings, Random random) {
        placeInWorld(template, level, pos, settings, random);
    }

    /** 1.16 {@code settings.setChunkPos(chunk)}: the placement is limited to that chunk's column (1.17: a bounding box). */
    public static StructurePlaceSettings setChunkPos(StructurePlaceSettings settings, ChunkPos chunk) {
        if (chunk == null) return settings;
        return settings.setBoundingBox(new BoundingBox(chunk.getMinBlockX(), -2048, chunk.getMinBlockZ(), chunk.getMaxBlockX(), 2047, chunk.getMaxBlockZ()));
    }

    // ------------------------------------------------------------------ 1.16 piece lists and boxes

    /** 1.16 {@code piece.addChildren(start, pieces, random)} (1.17: an accessor and, since 1.19, a {@code RandomSource}). */
    public static void addChildren(StructurePiece piece, StructurePiece start, List<StructurePiece> pieces, Random random) {
        piece.addChildren(start, accessor(pieces), Random1182.source(random));
    }

    /**
     * The piece list a 1.16 {@code addChildren(start, pieces, random)} override is given when 1.17's accessor calls it: adding a piece adds it to the
     * accessor; the list holds what was added through it (1.16 pieces look for collisions with {@code StructurePiece.findCollisionPiece(list, box)},
     * which asks the accessor for a list of this kind).
     */
    public static List<StructurePiece> pieceList(StructurePieceAccessor accessor) {
        return new AccessorList(accessor);
    }

    /** 1.16 {@code StructurePiece.findCollisionPiece(pieces, box)}. */
    public static StructurePiece findCollisionPiece(List<StructurePiece> pieces, BoundingBox box) {
        if (pieces instanceof AccessorList list) return list.accessor.findCollisionPiece(box);
        for (StructurePiece p : pieces) if (p.getBoundingBox().intersects(box)) return p;
        return null;
    }

    static final class AccessorList extends java.util.AbstractList<StructurePiece> {
        final StructurePieceAccessor accessor;
        private final List<StructurePiece> added = new ArrayList<>();

        AccessorList(StructurePieceAccessor accessor) {
            this.accessor = accessor;
        }

        @Override
        public StructurePiece get(int index) {
            return added.get(index);
        }

        @Override
        public int size() {
            return added.size();
        }

        @Override
        public void add(int index, StructurePiece piece) {
            added.add(index, piece);
            accessor.addPiece(piece);
        }
    }

    /** 1.16 {@code new MutableBoundingBox(int[])}: {minX, minY, minZ, maxX, maxY, maxZ}. */
    public static BoundingBox box(int[] values) {
        return values.length == 6 ? new BoundingBox(values[0], values[1], values[2], values[3], values[4], values[5]) : box();
    }

    /** 1.16 {@code box.createTag()}: the six bounds as an int array tag. */
    public static net.minecraft.nbt.IntArrayTag createTag(BoundingBox box) {
        return new net.minecraft.nbt.IntArrayTag(new int[] {box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ()});
    }

    /**
     * The structure tag a 1.16 treasure map trade ({@code new TreasureMapForEmeralds(cost, feature, decoration, uses, xp)}) searches: 1.19 maps search a
     * tag. The vanilla features answer vanilla's map tags; a mod's feature a tag of its own name ({@code <mod>:<structure>}), which finds nothing unless
     * a data pack fills it.
     */
    public static net.minecraft.tags.TagKey<net.minecraft.world.level.levelgen.structure.Structure> mapTag(StructureFeature1171<?> feature) {
        String name = feature.getFeatureName().toLowerCase(java.util.Locale.ROOT);
        switch (name.startsWith("minecraft:") ? name.substring(10) : name) {
            case "monument":
                return net.minecraft.tags.StructureTags.ON_OCEAN_EXPLORER_MAPS;
            case "mansion":
                return net.minecraft.tags.StructureTags.ON_WOODLAND_EXPLORER_MAPS;
            case "buried_treasure":
                return net.minecraft.tags.StructureTags.ON_TREASURE_MAPS;
            default:
                break;
        }
        net.minecraft.resources.ResourceLocation id = net.minecraft.resources.ResourceLocation.tryParse(name.contains(":") ? name : "minecraft:" + name);
        if (id == null) id = net.minecraft.resources.ResourceLocation.withDefaultNamespace("on_treasure_maps");
        return net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.STRUCTURE, id);
    }

    /** The map's display name key of a 1.16 treasure map trade ({@code filled_map.<structure>}, as 1.16 named it). */
    public static String mapName(StructureFeature1171<?> feature) {
        String name = feature.getFeatureName().toLowerCase(java.util.Locale.ROOT);
        return "filled_map." + name.substring(name.indexOf(':') + 1);
    }
}
