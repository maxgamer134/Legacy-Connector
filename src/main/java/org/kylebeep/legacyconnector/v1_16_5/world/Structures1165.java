package org.kylebeep.legacyconnector.v1_16_5.world;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Random;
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
import org.kylebeep.legacyconnector.v1_17_1.world.structure.ConfiguredStructureFeature1171;
import org.kylebeep.legacyconnector.v1_17_1.world.structure.StructureFeature1171;
import org.kylebeep.legacyconnector.v1_17_1.world.structure.StructureStart1171;
import org.kylebeep.legacyconnector.v1_17_1.world.structure.Structures1171;
import org.kylebeep.legacyconnector.v1_17_1.world.structure.VanillaStructureFeature1171;
import org.kylebeep.legacyconnector.v1_18_2.migrate.Random1182;
import org.kylebeep.legacyconnector.v1_18_2.world.structure.JigsawConfiguration1182;
import org.kylebeep.legacyconnector.v1_18_2.world.structure.JigsawPlacement1182;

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

    /**
     * The 1.21.1 structure a 1.16 start of {@code feature} is stored under: the one it was generated as or views, else the feature's only
     * structure, else its first (a 1.16 chunk kept one start per feature; 1.21.1 keeps one per structure).
     */
    static Structure structureFor(RegistryAccess registries, StructureFeature1171<?> feature, StructureStart1171<?> start) {
        Structure known = start == null ? null : start.structure();
        if (registries == null) return known;
        var registry = registries.registryOrThrow(Registries.STRUCTURE);
        if (known != null && registry.getKey(known) != null) return known;
        // generated by a 1.16 StructureFeatures constant (not a registered structure): the 1.21.1 structure the constant stands for
        net.minecraft.resources.ResourceLocation standsFor = known == null ? null : StructureFeatures1165.structureOf(known);
        if (standsFor != null && registry.containsKey(standsFor)) return registry.get(standsFor);
        if (known != null) return known;
        List<Holder<Structure>> of = structuresOf(registries, feature);
        return of.isEmpty() ? null : of.get(0).value();
    }

    /** 1.16 {@code chunk.setStartForFeature(feature, start)}: the start is stored under its 1.21.1 structure. */
    public static void setStartForFeature(ChunkAccess chunk, StructureFeature1171<?> feature, StructureStart1171<?> start) {
        Structure structure = structureFor(registries(), feature, start);
        if (structure == null || start == null) return;
        chunk.setStartForStructure(structure, start.toModern(structure));
    }

    /** 1.16 {@code structures.setStartForFeature(section, feature, start, chunk)}. */
    public static void setStartForFeature(StructureManager structures, SectionPos section, StructureFeature1171<?> feature, StructureStart1171<?> start,
            StructureAccess chunk) {
        Structure structure = structureFor(structures.registryAccess(), feature, start);
        if (structure == null || start == null) return;
        structures.setStartForStructure(section, structure, start.toModern(structure), chunk);
    }

    /**
     * 1.16 {@code chunk.addReferenceForFeature(feature, startChunk)}: 1.16 referenced the feature's start in that chunk; 1.21.1 references are per
     * structure, so the reference is added for each structure of the feature (a lookup of a structure without a start there finds none, as before).
     */
    public static void addReferenceForFeature(ChunkAccess chunk, StructureFeature1171<?> feature, long startChunk) {
        RegistryAccess registries = registries();
        if (registries == null) return;
        for (Holder<Structure> h : structuresOf(registries, feature)) chunk.addReferenceForStructure(h.value(), startChunk);
    }

    /** 1.16 {@code structures.addReferenceForFeature(section, feature, startChunk, chunk)}. */
    public static void addReferenceForFeature(StructureManager structures, SectionPos section, StructureFeature1171<?> feature, long startChunk,
            StructureAccess chunk) {
        for (Holder<Structure> h : structuresOf(structures.registryAccess(), feature)) structures.addReferenceForStructure(section, h.value(), startChunk, chunk);
    }

    /**
     * 1.16 {@code LocationPredicate.inFeature(feature)}: inside one of the feature's structures. Without a running server (a mod's data provider)
     * the structures are unknown and the predicate tests no structure.
     */
    public static net.minecraft.advancements.critereon.LocationPredicate inFeature(StructureFeature1171<?> feature) {
        var builder = net.minecraft.advancements.critereon.LocationPredicate.Builder.location();
        RegistryAccess registries = registries();
        if (registries != null) builder.setStructures(net.minecraft.core.HolderSet.direct(structuresOf(registries, feature)));
        return builder.build();
    }

    /** 1.16 {@code LocateCommand.locate(source, feature)}: the nearest structure of the feature within 100 chunks, told like the vanilla command. */
    public static int locate(net.minecraft.commands.CommandSourceStack source, StructureFeature1171<?> feature)
            throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        BlockPos from = BlockPos.containing(source.getPosition());
        BlockPos found = Structures1171.findNearest(source.getLevel(), feature, from, 100, false);
        if (found == null) {
            throw new com.mojang.brigadier.exceptions.SimpleCommandExceptionType(net.minecraft.network.chat.Component.translatable(
                    "commands.locate.structure.not_found", feature.getFeatureName())).create();
        }
        return showLocateResult(source, feature.getFeatureName(), from, found, "commands.locate.success");
    }

    /**
     * 1.16 {@code LocateCommand.showLocateResult(source, name, from, found, key)}: the green coordinates with the teleport suggestion and the
     * distance; 1.16's {@code commands.locate.success} key is 1.21.1's {@code commands.locate.structure.success}.
     */
    public static int showLocateResult(net.minecraft.commands.CommandSourceStack source, String name, BlockPos from, BlockPos found, String key) {
        int distance = net.minecraft.util.Mth.floor(Math.sqrt((double) (found.getX() - from.getX()) * (found.getX() - from.getX())
                + (double) (found.getZ() - from.getZ()) * (found.getZ() - from.getZ())));
        net.minecraft.network.chat.Component coords = net.minecraft.network.chat.ComponentUtils.wrapInSquareBrackets(
                net.minecraft.network.chat.Component.translatable("chat.coordinates", found.getX(), "~", found.getZ())).withStyle(style -> style
                        .withColor(net.minecraft.ChatFormatting.GREEN)
                        .withClickEvent(new net.minecraft.network.chat.ClickEvent(net.minecraft.network.chat.ClickEvent.Action.SUGGEST_COMMAND,
                                "/tp @s " + found.getX() + " ~ " + found.getZ()))
                        .withHoverEvent(new net.minecraft.network.chat.HoverEvent(net.minecraft.network.chat.HoverEvent.Action.SHOW_TEXT,
                                net.minecraft.network.chat.Component.translatable("chat.coordinates.tooltip"))));
        String modernKey = "commands.locate.success".equals(key) ? "commands.locate.structure.success" : key;
        source.sendSuccess(() -> net.minecraft.network.chat.Component.translatable(modernKey, name, coords, distance), false);
        return distance;
    }

    /**
     * 1.16 {@code chunk.getAllStarts()}: the chunk's starts by 1.16 feature (1.21.1 keeps them by structure; a feature with several structures, such as
     * the villages, shows its first valid start, as a 1.16 chunk held one start per feature). A structure with no 1.16 feature is left out.
     */
    public static Map<StructureFeature1171<?>, StructureStart1171<?>> getAllStarts(ChunkAccess chunk) {
        RegistryAccess registries = registries();
        Map<StructureFeature1171<?>, StructureStart1171<?>> out = new java.util.LinkedHashMap<>();
        if (registries == null) return out;
        var registry = registries.registryOrThrow(Registries.STRUCTURE);
        for (Map.Entry<Structure, StructureStart> e : chunk.getAllStarts().entrySet()) {
            StructureFeature1171<?> feature = registry.getResourceKey(e.getKey()).flatMap(registry::getHolder).map(Locate1165::featureOf).orElse(null);
            if (feature == null || e.getValue() == null || !e.getValue().isValid()) continue;
            out.putIfAbsent(feature, view(e.getValue(), feature));
        }
        return out;
    }

    /** 1.16 {@code chunk.getAllReferences()}: the chunk's references by 1.16 feature (the references to each of the feature's structures). */
    public static Map<StructureFeature1171<?>, LongSet> getAllReferences(ChunkAccess chunk) {
        RegistryAccess registries = registries();
        Map<StructureFeature1171<?>, LongSet> out = new java.util.LinkedHashMap<>();
        if (registries == null) return out;
        var registry = registries.registryOrThrow(Registries.STRUCTURE);
        for (Map.Entry<Structure, LongSet> e : chunk.getAllReferences().entrySet()) {
            StructureFeature1171<?> feature = registry.getResourceKey(e.getKey()).flatMap(registry::getHolder).map(Locate1165::featureOf).orElse(null);
            if (feature != null && e.getValue() != null) out.computeIfAbsent(feature, k -> new LongOpenHashSet()).addAll(e.getValue());
        }
        return out;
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
        Holder<Biome> biome = biomeOf(registries, settings);
        if (biome == null) return true;
        for (Holder<Structure> h : structuresOf(registries, feature)) if (h.value().biomes().contains(biome)) return true;
        return false;
    }

    /** The running world's biome with these generation settings, or null. */
    private static Holder<Biome> biomeOf(RegistryAccess registries, BiomeGenerationSettings settings) {
        for (Holder<Biome> b : registries.registryOrThrow(Registries.BIOME).holders().toList()) {
            if (b.value().getGenerationSettings() == settings) return b;
        }
        return null;
    }

    /**
     * 1.16 {@code settings.structures()}: the configured structures that may start in the biome. Since 1.18 a structure names its biomes, so this is
     * the reverse lookup: every structure of the running world whose biomes hold the biome with these settings, as the 1.16 object a mod knows (a
     * mod's own configured structure itself, a vanilla structure as its {@code StructureFeatures} constant; structures of modern mods have no 1.16
     * form and are left out). Unmodifiable, as 1.16's list was; empty before a world runs or for settings no biome has.
     */
    public static Collection<java.util.function.Supplier<ConfiguredStructureFeature1171<?>>> structures(BiomeGenerationSettings settings) {
        RegistryAccess registries = registries();
        Holder<Biome> biome = registries == null ? null : biomeOf(registries, settings);
        if (biome != null) return structures(registries, biome);
        // settings of no biome of the world: the structures they were built with in code
        List<java.util.function.Supplier<?>> built = BiomeTerrain1165.settingsStarts(settings);
        if (built == null) return List.of();
        List<java.util.function.Supplier<ConfiguredStructureFeature1171<?>>> out = new ArrayList<>();
        for (java.util.function.Supplier<?> s : built) if (s != null) out.add(() -> (ConfiguredStructureFeature1171<?>) s.get());
        return java.util.Collections.unmodifiableList(out);
    }

    /** The same for a biome by its id, while it loads. */
    static Collection<java.util.function.Supplier<ConfiguredStructureFeature1171<?>>> structures(net.minecraft.resources.ResourceLocation biome) {
        RegistryAccess registries = registries();
        return registries == null ? List.of() : structures(registries, registries.registryOrThrow(Registries.BIOME)
                .getHolder(net.minecraft.resources.ResourceKey.create(Registries.BIOME, biome)).orElse(null));
    }

    private static Collection<java.util.function.Supplier<ConfiguredStructureFeature1171<?>>> structures(RegistryAccess registries, Holder<Biome> biome) {
        if (biome == null) return List.of();
        List<java.util.function.Supplier<ConfiguredStructureFeature1171<?>>> out = new ArrayList<>();
        registries.registryOrThrow(Registries.STRUCTURE).holders().forEach(h -> {
            if (!h.value().biomes().contains(biome)) return;
            ConfiguredStructureFeature1171<?> configured = h.value() instanceof ConfiguredStructureFeature1171<?> own ? own
                    : StructureFeatures1165.constantFor(h.key().location());
            if (configured != null) out.add(() -> configured);
        });
        return java.util.Collections.unmodifiableList(out);
    }

    /**
     * 1.16 {@code FlatLevelGeneratorSettings.STRUCTURE_FEATURES}: the structures a superflat world could have. 1.16 built the flat world's biome with
     * the configured structure of each feature its settings listed and this map held. 1.18 superflat worlds list structure sets in their settings, and
     * a listed structure still has to allow the flat biome: a structure of a feature in this map is allowed in any biome of a superflat world
     * ({@link #flatAllows}, {@code ChunkGeneratorFlatStructures1165Mixin}), as 1.16's flat biome had it. 1.16's was a plain HashMap: a mod may put null
     * (a configured structure it only makes in its queued setup work); such an entry places nothing.
     */
    public static final Map<StructureFeature1171<?>, ConfiguredStructureFeature1171<?>> FLAT_STRUCTURES =
            java.util.Collections.synchronizedMap(new java.util.HashMap<>());

    public static Map<StructureFeature1171<?>, ConfiguredStructureFeature1171<?>> flatStructureFeatures() {
        return FLAT_STRUCTURES;
    }

    /**
     * A write of 1.16's {@code STRUCTURE_FEATURES} (a mod replacing the map with a copy holding its structure): the layer's map takes the written
     * entries, as reads of the field answer that map.
     */
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static void setFlatStructureFeatures(Map map) {
        if (map == null || map == FLAT_STRUCTURES) return;
        for (Object o : map.entrySet()) {
            Map.Entry e = (Map.Entry) o;
            if (e.getKey() instanceof StructureFeature1171<?> feature && e.getValue() instanceof ConfiguredStructureFeature1171<?> configured) {
                FLAT_STRUCTURES.put(feature, configured);
            }
        }
        FLAT_STRUCTURES.keySet().retainAll(map.keySet());
    }

    /** Whether a superflat world places {@code structure} in any of its biomes: its 1.16 feature is in {@link #FLAT_STRUCTURES}. */
    public static boolean flatAllows(net.minecraft.world.level.levelgen.structure.Structure structure) {
        if (FLAT_STRUCTURES.isEmpty()) return false;
        if (structure instanceof ConfiguredStructureFeature1171<?> configured) return FLAT_STRUCTURES.get(configured.feature) != null;
        return FLAT_STRUCTURES.containsValue(structure);
    }

    // ------------------------------------------------------------------ pieces

    /** The box a 1.16 piece starts with ({@code StructurePiece(type, genDepth)}); the piece sets its own. */
    public static BoundingBox box() {
        return new BoundingBox(0, 0, 0, 0, 0, 0);
    }

    /**
     * The tag of {@code StructurePiece(type, tag)}: 1.16 read the box only from a tag that had one (a mod's piece made from an empty tag sets its box
     * afterwards), 1.17 and later refuse a tag without it. A box saved upside down ({@code boxAsGiven}) is handed on in order, which 1.17 insists on, beside the
     * six numbers as they were; the piece gets those back ({@link #ownBox}).
     */
    public static net.minecraft.nbt.CompoundTag withBox(net.minecraft.nbt.CompoundTag tag) {
        int[] b = tag.getIntArray("BB");
        if (b.length == 6 && (b[3] < b[0] || b[4] < b[1] || b[5] < b[2])) {
            net.minecraft.nbt.CompoundTag ordered = tag.copy();
            ordered.putIntArray("BB", new int[] {Math.min(b[0], b[3]), Math.min(b[1], b[4]), Math.min(b[2], b[5]),
                    Math.max(b[0], b[3]), Math.max(b[1], b[4]), Math.max(b[2], b[5])});
            ordered.putIntArray(BOX_AS_GIVEN, b);
            return ordered;
        }
        if (tag.contains("BB")) return tag;
        net.minecraft.nbt.CompoundTag with = tag.copy();
        with.put("BB", createTag(box()));
        return with;
    }

    private static final String BOX_AS_GIVEN = "legacyconnector:BB";

    /** The box of a piece made from the tag {@link #withBox} answered, when its numbers stood upside down there; null for every other tag. */
    public static BoundingBox ownBox(net.minecraft.nbt.CompoundTag tag) {
        return tag.contains(BOX_AS_GIVEN) ? box(tag.getIntArray(BOX_AS_GIVEN)) : null;
    }

    /** A 1.16 start's piece list as the accessor 1.17's assembly fills. */
    public static StructurePieceAccessor accessor(List<StructurePiece> pieces) {
        return pieces instanceof AccessorList list ? list.accessor : new ListAccessor(pieces);
    }

    /** {@link #accessor}: keeps the list, which the next piece is given again. */
    private record ListAccessor(List<StructurePiece> pieces) implements StructurePieceAccessor {
        @Override
        public void addPiece(StructurePiece piece) {
            pieces.add(piece);
        }

        @Override
        public StructurePiece findCollisionPiece(BoundingBox box) {
            return Structures1165.findCollisionPiece(pieces, box);
        }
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
     * The piece list a 1.16 {@code addChildren(start, pieces, random)} override is given when 1.17's accessor calls it: the list of the structure being
     * assembled itself, as in 1.16. Pieces ask its first one, go through those made so far, and take some out again when a wing does not fit. An accessor of
     * another kind shows only what is added through it.
     */
    public static List<StructurePiece> pieceList(StructurePieceAccessor accessor) {
        if (accessor instanceof ListAccessor list) return list.pieces;
        if (accessor instanceof StructureStart1171<?> start) return start.getPieces();
        if (accessor instanceof net.minecraft.world.level.levelgen.structure.pieces.StructurePiecesBuilder builder) return builder.pieces;
        return new AccessorList(accessor);
    }

    /** 1.16 {@code StructurePiece.findCollisionPiece(pieces, box)}. */
    public static StructurePiece findCollisionPiece(List<StructurePiece> pieces, BoundingBox box) {
        if (pieces instanceof AccessorList list) return list.accessor.findCollisionPiece(box);
        for (StructurePiece p : pieces) if (p.getBoundingBox() != null && p.getBoundingBox().intersects(box)) return p;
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
        return values.length == 6 ? org.kylebeep.legacyconnector.v1_16_5.migrate.Misc1165.boxAsGiven(values[0], values[1], values[2], values[3], values[4], values[5]) : box();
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
