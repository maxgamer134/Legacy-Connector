package org.kylebeep.legacyconnector.v1_17_1.world.structure;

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
import org.kylebeep.legacyconnector.core.pack.GeneratedPack;
import org.kylebeep.legacyconnector.v1_18_2.world.BiomeLoading1182;
import org.kylebeep.legacyconnector.v1_18_2.world.structure.ConfiguredStructureFeature1182;
import org.kylebeep.legacyconnector.v1_18_2.world.structure.StructureFeature1182;
import org.kylebeep.legacyconnector.v1_18_2.world.structure.JigsawConfiguration1182;
import org.kylebeep.legacyconnector.v1_18_2.world.structure.JigsawPlacement1182;
import org.kylebeep.legacyconnector.v1_18_2.world.structure.PieceGenerator1182;
import org.kylebeep.legacyconnector.v1_18_2.world.structure.PieceGeneratorSupplier1182;
import org.kylebeep.legacyconnector.v1_19_2.migrate.WorldgenData1192;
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
    private static final Map<Object, HolderSet<Biome>> RESOLVED = new ConcurrentHashMap<>();
    private static volatile Object resolvedFor;
    static {
        org.kylebeep.legacyconnector.core.WorldStateReset.onServerStopped(() -> {
            synchronized (RESOLVED) {
                resolvedFor = null;
                RESOLVED.clear();
            }
        });
    }
    private static volatile boolean warnedNoContext;
    private static volatile StructureSettings1171 shared;
    private static volatile boolean installed;

    /** Registers the layer's placement type for structures whose feature picks its own chunk ({@link FeatureGridPlacement1171}). */
    public static void registerTypes(net.neoforged.bus.api.IEventBus modBus) {
        modBus.addListener((net.neoforged.neoforge.registries.RegisterEvent e) -> e.register(Registries.STRUCTURE_PLACEMENT,
                helper -> {
                    helper.register(FeatureGridPlacement1171.TYPE_ID, FeatureGridPlacement1171.TYPE);
                    helper.register(org.kylebeep.legacyconnector.v1_15_2.migrate.FeatureChunkPlacement1152.TYPE_ID,
                            org.kylebeep.legacyconnector.v1_15_2.migrate.FeatureChunkPlacement1152.TYPE);
                }));
    }

    /** Called by the mod class: the structure sets of 1.17 structures go into the layer's data pack. */
    public static void install() {
        if (installed) return;
        installed = true;
        GeneratedPack.addContributor((type, out) -> {
            if (type == PackType.SERVER_DATA) structureSets(out);
        });
        // after the mods' own world load handlers (which add their structures to a superflat world's 1.16 settings)
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.LOWEST,
                net.neoforged.neoforge.event.level.LevelEvent.Load.class, e -> {
                    if (e.getLevel() instanceof net.minecraft.server.level.ServerLevel level) {
                        org.kylebeep.legacyconnector.v1_16_5.world.FlatStructures1165.onLevelLoad(level);
                        org.kylebeep.legacyconnector.v1_16_5.world.RuntimeGrids1165.onLevelLoad(level);
                    }
                });
    }

    // ------------------------------------------------------------------ placement

    /** A structure set per 1.17 configured structure registered in code whose feature has a placement grid (1.17 placed no structure without one). */
    private static void structureSets(Map<String, Supplier<byte[]>> out) {
        UnregisteredStructures1171.name();
        for (Map.Entry<ResourceLocation, Object> e : WorldgenData1192.recorded(Registries.STRUCTURE).entrySet()) {
            if (!(e.getValue() instanceof ConfiguredStructureFeature1171<?> c)) continue;
            // a structure of a vanilla feature: the world's own sets place that feature (the defaults are for generators that place structures themselves)
            if (c.feature instanceof VanillaStructureFeature1171 vanilla && vanilla.isVanillaView()
                    && (shared == null || shared.structureConfig == null || !shared.structureConfig.containsKey(vanilla)
                        || shared.structureConfig.get(vanilla) == StructureSettings1171.DEFAULTS.get(vanilla))) continue;
            StructureFeatureConfiguration1171 grid = grid((StructureFeature1171<?>) c.feature);
            // a 1.14/1.15 structure has no grid in the settings: it is asked for every chunk, as those versions did
            // and one that overrides 1.16's or 1.17's generate has one that those versions never looked at
            StructureFeature1171<?> feature = (StructureFeature1171<?>) c.feature;
            boolean asked = grid == null ? feature.asksEveryChunk1152() : feature.startsItself();
            if (grid == null && !asked) {
                noGrid(e.getKey());
                continue;
            }
            JsonObject set = asked ? everyChunkSet(e.getKey().toString())
                    : structureSet(e.getKey().toString(), grid, feature);
            byte[] bytes = set.toString().getBytes(StandardCharsets.UTF_8);
            out.put("data/" + e.getKey().getNamespace() + "/worldgen/structure_set/" + e.getKey().getPath() + ".json", () -> bytes);
        }
    }

    /**
     * The structure set of one structure placed on a 1.16/1.17 grid: a random spread with the grid's spacing, separation and salt (spacing at least 1,
     * separation below the spacing, as 1.21.1's codec requires; 1.17 clamped the same way when it drew the offset).
     */
    static JsonObject structureSet(String structure, StructureFeatureConfiguration1171 grid) {
        return structureSet(structure, grid, null);
    }

    /**
     * As above, for a feature: one that picks its own chunk in a cell (it overrides {@code getPotentialFeatureChunk}) gets the layer's feature grid
     * placement, one whose {@code linearSeparation} is false the spread of end cities and mansions (the mean of two offsets).
     */
    static JsonObject structureSet(String structure, StructureFeatureConfiguration1171 grid, StructureFeature1171<?> feature) {
        boolean ownChunk = feature != null && FeatureGridPlacement1171.picksOwnChunk(feature);
        JsonObject set = new JsonObject();
        JsonArray structures = new JsonArray();
        JsonObject entry = new JsonObject();
        entry.addProperty("structure", structure);
        entry.addProperty("weight", 1);
        structures.add(entry);
        set.add("structures", structures);
        JsonObject placement = new JsonObject();
        placement.addProperty("type", ownChunk ? FeatureGridPlacement1171.TYPE_ID.toString() : "minecraft:random_spread");
        if (ownChunk) placement.addProperty("structure", structure);
        int spacing = Math.max(1, grid.spacing());
        placement.addProperty("spacing", spacing);
        placement.addProperty("separation", Math.max(0, Math.min(grid.separation(), spacing - 1)));
        placement.addProperty("salt", grid.salt());
        if (!ownChunk && feature != null && !feature.linearSeparation()) placement.addProperty("spread_type", "triangular");
        set.add("placement", placement);
        return set;
    }

    /** The structure set of a structure that is asked for every chunk, a 1.14/1.15 one or one with a {@code generate} of its own ({@link org.kylebeep.legacyconnector.v1_15_2.migrate.FeatureChunkPlacement1152}). */
    static JsonObject everyChunkSet(String structure) {
        JsonObject set = structureSet(structure, new StructureFeatureConfiguration1171(1, 0, 0));
        JsonObject placement = new JsonObject();
        placement.addProperty("type", org.kylebeep.legacyconnector.v1_15_2.migrate.FeatureChunkPlacement1152.TYPE_ID.toString());
        placement.addProperty("salt", 0);
        placement.addProperty("structure", structure);
        set.add("placement", placement);
        return set;
    }

    private static final Set<ResourceLocation> NO_GRID = ConcurrentHashMap.newKeySet();

    /** 1.16 and 1.17 placed no structure without a grid either; said once. A grid a mod adds when a world loads gets its set then ({@code RuntimeGrids1165}). */
    private static void noGrid(ResourceLocation structure) {
        if (NO_GRID.add(structure)) LOG.info("Legacy Connector: the structure {} has no spacing in the structure settings before the world loads; it is not placed", structure);
    }

    /** A grid added to the default settings after the shared ones were made from them: they get it too. */
    public static void addDefaultGrid(StructureFeature1171<?> feature, StructureFeatureConfiguration1171 grid) {
        StructureSettings1171 s = shared;
        if (s != null && s.structureConfig != null) s.structureConfig.put(feature, grid);
    }

    static StructureFeatureConfiguration1171 grid(StructureFeature1171<?> feature) {
        StructureSettings1171 s = shared;
        if (s != null && s.structureConfig != null && s.structureConfig.get(feature) != null) return s.structureConfig.get(feature);
        return StructureSettings1171.DEFAULTS.get(feature);
    }

    /** Settings a mod gave one generator (its accessor of the generator's {@code settings} field), by generator; weak, as a generator goes with its level. */
    private static final Map<ChunkGenerator, StructureSettings1171> OWN = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

    /**
     * The settings of the generators of one noise settings object. In 1.16.5 and 1.17.1 such a generator answered {@code noiseSettings.structureSettings()},
     * so a mod that took its structure out of the map (or wrote another map into the settings) while a level loaded changed the dimensions with these noise
     * settings and no other. By identity, weak: a server reads its noise settings anew.
     */
    private static final Map<net.minecraft.world.level.levelgen.NoiseGeneratorSettings, StructureSettings1171> BY_NOISE =
            new com.google.common.collect.MapMaker().weakKeys().makeMap();

    /** The grids each settings object of {@link #BY_NOISE} started with, to tell what a mod wrote into it since. */
    private static final Map<StructureSettings1171, Map<StructureFeature1171<?>, StructureFeatureConfiguration1171>> AS_MADE =
            java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

    /**
     * What mods changed in this generator's settings: a feature with its new grid, or with null when it was taken out of the map. For the settings of a
     * noise settings object that is what was written since they were made; for settings a mod gave the generator ({@link #setSettings}), what differs
     * from the shared ones. Empty when no mod asked for the generator's settings.
     */
    public static Map<StructureFeature1171<?>, StructureFeatureConfiguration1171> written(ChunkGenerator generator) {
        StructureSettings1171 own = generator == null ? null : OWN.get(generator);
        Map<StructureFeature1171<?>, StructureFeatureConfiguration1171> before = null;
        if (own != null) before = settings((ChunkGenerator) null).structureConfig;
        else if (generator instanceof net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator noise) {
            own = BY_NOISE.get(noise.generatorSettings().value());
            if (own != null) before = AS_MADE.get(own);
        }
        if (before == null || own.structureConfig == null) return Map.of();
        return changes(before, own.structureConfig);
    }

    /** The features whose grid is another in {@code now}, with the new one (null: the feature has none any more). */
    static Map<StructureFeature1171<?>, StructureFeatureConfiguration1171> changes(Map<StructureFeature1171<?>, StructureFeatureConfiguration1171> before,
            Map<StructureFeature1171<?>, StructureFeatureConfiguration1171> now) {
        Map<StructureFeature1171<?>, StructureFeatureConfiguration1171> out = new java.util.HashMap<>();
        now.forEach((feature, grid) -> {
            StructureFeatureConfiguration1171 was = before.get(feature);
            if (grid != null && (was == null || was.spacing() != grid.spacing() || was.separation() != grid.separation() || was.salt() != grid.salt())) {
                out.put(feature, grid);
            }
        });
        before.keySet().forEach(feature -> {
            if (now.get(feature) == null) out.put(feature, null);
        });
        return out;
    }

    /**
     * {@code generator.getSettings()}: the settings a mod gave this generator ({@link #setSettings}); a noise generator's, one for each noise settings
     * object, made from the shared ones when first asked for; else the shared instance (see {@link StructureSettings1171}).
     */
    public static StructureSettings1171 settings(ChunkGenerator generator) {
        StructureSettings1171 own = generator == null ? null : OWN.get(generator);
        if (own != null) return own;
        if (generator instanceof net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator noise) {
            StructureSettings1171 from = settings((ChunkGenerator) null);
            return BY_NOISE.computeIfAbsent(noise.generatorSettings().value(), k -> {
                StructureSettings1171 made = new StructureSettings1171(Optional.ofNullable(from.stronghold()), from.structureConfig);
                AS_MADE.put(made, new java.util.HashMap<>(made.structureConfig));
                return made;
            });
        }
        StructureSettings1171 s = shared;
        if (s == null) {
            synchronized (Structures1171.class) {
                if (shared == null) shared = new StructureSettings1171(true);
                s = shared;
            }
        }
        return s;
    }

    /**
     * A mod's write of the generator's {@code settings} field (an {@code @Accessor @Mutable} setter): 1.16 mods gave a dimension's generator its own
     * copy at world load (to add or drop structures in that dimension only). The generator keeps it: {@link #settings(ChunkGenerator)} answers it, and
     * {@link #places} asks it.
     */
    public static void setSettings(ChunkGenerator generator, StructureSettings1171 settings) {
        if (generator == null) return;
        if (settings == null) OWN.remove(generator);
        else OWN.put(generator, settings);
    }

    /**
     * 1.16's and 1.17's {@code ChunkGenerator.createStructures}: a structure feature starts only where the generator's settings give it a grid. A
     * generator a mod gave its own settings ({@link #setSettings}), or a noise generator whose settings a mod asked for, places the 1.16/1.17 structures
     * its map has; every other generator places all of them
     * (the shared settings are every generator's, and the layer writes a structure set only for a feature with a grid).
     */
    public static boolean places(ChunkGenerator generator, StructureFeature1171<?> feature) {
        StructureSettings1171 own = generator == null ? null : OWN.get(generator);
        if (own == null && generator instanceof net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator noise) own = BY_NOISE.get(noise.generatorSettings().value());
        return own == null || own.structureConfig == null || own.structureConfig.get(feature) != null;
    }

    /** A grid a mod's code gave a vanilla feature; {@code everywhere}: its {@code getConfig} answers it, whatever a dimension's settings hold. */
    public record CodeGrid(StructureFeatureConfiguration1171 grid, boolean everywhere) {}

    /**
     * The vanilla features a mod's code spaced otherwise than 1.16.5 and 1.17.1 did, by 1.16 name ({@code minecraft:village}), read the way the old
     * {@code ChunkGenerator.createStructures} read them ({@code settings.getConfig(feature)}, its numbers through the grid's own methods): a grid
     * written into the built-in noise settings before a world exists, or one a mixin of {@code getConfig} answers for every dimension.
     */
    public static Map<String, CodeGrid> vanillaGrids() {
        if (shared == null && !hostsStructureSettings(org.kylebeep.legacyconnector.core.flags.Flags.FORGE1201_SOURCES.get(""))) return Map.of();
        StructureSettings1171 settings = settings((ChunkGenerator) null);
        if (settings.structureConfig == null) return Map.of();
        Map<String, CodeGrid> out = new java.util.LinkedHashMap<>();
        StructureSettings1171.VANILLA.forEach((feature, game) -> {
            StructureFeatureConfiguration1171 grid = settings.getConfig(feature);
            if (grid == null || grid.spacing() == game.spacing() && grid.separation() == game.separation() && grid.salt() == game.salt()) return;
            out.put("minecraft:" + ((VanillaStructureFeature1171) feature).viewName(), new CodeGrid(grid, grid != settings.structureConfig.get(feature)));
        });
        return out;
    }

    /** Whether a mod of a version with structure settings in code (1.16 to 1.18.1) is hosted ({@code id=version,...}). */
    static boolean hostsStructureSettings(String sources) {
        return sources.contains("=1.16") || sources.contains("=1.17") || sources.contains("=1.18");
    }

    private static volatile net.minecraft.world.level.levelgen.NoiseGeneratorSettings bootstrapSettings;

    /**
     * 1.16 and 1.17's static {@code NoiseGeneratorSettings.bootstrap()} (the built-in overworld settings), which mods asked for its
     * {@code structureSettings()} to add their structures' spacing: a settings object whose {@link #settings(net.minecraft.world.level.levelgen.NoiseGeneratorSettings)}
     * is the shared one, as for every generator's settings. 1.21.1's settings are data; the object itself is a placeholder ({@code dummy()}).
     */
    public static net.minecraft.world.level.levelgen.NoiseGeneratorSettings bootstrapSettings() {
        net.minecraft.world.level.levelgen.NoiseGeneratorSettings s = bootstrapSettings;
        if (s == null) bootstrapSettings = s = net.minecraft.world.level.levelgen.NoiseGeneratorSettings.dummy();
        return s;
    }

    /** {@code flatSettings.structureSettings()}: that superflat world's own 1.16 structure list ({@code FlatStructures1165}). */
    public static StructureSettings1171 settings(net.minecraft.world.level.levelgen.flat.FlatLevelGeneratorSettings settings) {
        return org.kylebeep.legacyconnector.v1_16_5.world.FlatStructures1165.settings(settings);
    }

    /** {@code noiseSettings.structureSettings()}: the same shared instance. */
    public static StructureSettings1171 settings(net.minecraft.world.level.levelgen.NoiseGeneratorSettings settings) {
        return settings((ChunkGenerator) null);
    }

    /**
     * 1.16/1.17's {@code StructureSpawnListGatherEvent.getStructure()} (a 1.16/1.17 {@code Structure}): the structure whose spawns are gathered, or
     * null for a structure of a 1.18 mod in the same pack (no 1.16 structure stands for it; 1.16 handlers compare it with their own).
     */
    public static StructureFeature1171<?> gatherStructure(org.kylebeep.legacyconnector.v1_18_2.world.structure.StructureSpawnListGatherEvent1182 event) {
        return event.getStructure() instanceof StructureFeature1171<?> f ? f : null;
    }

    // ------------------------------------------------------------------ biomes

    /** {@code generation.getStructures()}: the structures of the biome being loaded; what a mod adds or takes out changes the biome. */
    public static List<Supplier<?>> structures(BiomeGenerationSettings.PlainBuilder builder) {
        ResourceLocation biome = BiomeLoading1182.biomeOf(builder);
        return biome == null ? new ArrayList<>()
                : org.kylebeep.legacyconnector.v1_16_5.world.BiomeStarts1165.of(org.kylebeep.legacyconnector.v1_18_2.world.GenerationSettingsBuilder1182.unwrap(builder), biome);
    }

    /** What mods took a structure of their own (or another mod's) out of while biomes loaded, and the features they added then. */
    private static final Map<Object, Set<ResourceLocation>> TAKEN_OUT = new ConcurrentHashMap<>();
    private static final Map<ResourceLocation, Set<StructureFeature1171<?>>> LOADED = new ConcurrentHashMap<>();

    /** The biome loads for another world: what mods did to it for the last one is asked again. */
    public static void loadsAgain(ResourceLocation biome) {
        for (Set<ResourceLocation> s : TAKEN_OUT.values()) s.remove(biome);
        UnregisteredStructures1171.loadsAgain(biome);
        Set<StructureFeature1171<?>> added = LOADED.remove(biome);
        if (added != null) for (StructureFeature1171<?> f : added) if (BIOMES.get(f) != null) BIOMES.get(f).remove(biome);
        RESOLVED.clear();
    }

    /** A mod put a structure into the loading biome's list ({@code in}), or took it out. */
    public static void inLoadingBiome(ResourceLocation biome, Object structure, boolean in) {
        if (!(structure instanceof ConfiguredStructureFeature1182<?> c) || !(c.feature instanceof StructureFeature1171<?> f)) return;
        ResourceLocation vanilla = org.kylebeep.legacyconnector.v1_16_5.world.StructureFeatures1165.structureOf(c);
        if (vanilla != null) {
            org.kylebeep.legacyconnector.v1_16_5.world.BiomeStarts1165.change(vanilla, biome, in);
            return;
        }
        UnregisteredStructures1171.inBiome(c, biome, in);
        if (in) {
            if (BIOMES.computeIfAbsent(f, k -> ConcurrentHashMap.newKeySet()).add(biome)) LOADED.computeIfAbsent(biome, k -> ConcurrentHashMap.newKeySet()).add(f);
            Set<ResourceLocation> out = TAKEN_OUT.get(c);
            if (out != null) out.remove(biome);
        } else {
            TAKEN_OUT.computeIfAbsent(c, k -> ConcurrentHashMap.newKeySet()).add(biome);
        }
        RESOLVED.clear();
    }

    /** {@code generation.addStructureStart(configuredStructure)}. */
    public static BiomeGenerationSettings.Builder addStructureStart(BiomeGenerationSettings.PlainBuilder builder, ConfiguredStructureFeature1182<?> structure) {
        ResourceLocation biome = BiomeLoading1182.biomeOf(builder);
        ResourceLocation vanilla = org.kylebeep.legacyconnector.v1_16_5.world.StructureFeatures1165.structureOf(structure);
        // a biome built in code (not loading): the structure joins its biome tag once the biome is registered
        if (biome == null && vanilla != null) org.kylebeep.legacyconnector.v1_16_5.world.BiomeTerrain1165.structureStart(builder, vanilla);
        if (biome != null) structures(builder).add(() -> structure);
        return builder instanceof BiomeGenerationSettings.Builder b ? b : null;
    }

    /** A 1.16/1.17 configured structure added to the biome {@code biome} outside a builder (a write to a built biome's settings). */
    public static void addToBiome(ResourceLocation biome, Object structure) {
        record(biome, structure);
    }

    private static void record(ResourceLocation biome, Object structure) {
        if (biome == null || !(structure instanceof ConfiguredStructureFeature1182<?> c) || !(c.feature instanceof StructureFeature1171<?> f)) return;
        // 1.16's StructureFeatures constants: the vanilla structure's biome tag gets the biome (StructureFeatures1165)
        ResourceLocation vanilla = org.kylebeep.legacyconnector.v1_16_5.world.StructureFeatures1165.structureOf(c);
        if (vanilla != null) {
            org.kylebeep.legacyconnector.v1_16_5.world.StructureFeatures1165.addBiome(vanilla, biome);
            return;
        }
        UnregisteredStructures1171.inBiome(c, biome, true);
        BIOMES.computeIfAbsent(f, k -> ConcurrentHashMap.newKeySet()).add(biome);
        RESOLVED.clear();
    }

    /**
     * The biomes of a 1.17 configured structure in the running world, or null before the server's registries exist: the biomes mods added its
     * feature to while biomes loaded, and the biomes whose 1.16 files list the structure among their {@code starts} (the loader writes those into
     * {@code <mod>:has_structure/<name>}, the name of the configured structure).
     */
    static HolderSet<Biome> biomes(StructureFeature1171<?> feature, ConfiguredStructureFeature1171<?> structure) {
        var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        if (server == null) return null;
        RegistryAccess access = server.registryAccess();
        Registry<Biome> registry = access.registryOrThrow(Registries.BIOME);
        if (resolvedFor != registry) {
            synchronized (RESOLVED) {
                if (org.kylebeep.legacyconnector.core.LevelReleases.isDead(server)) return null;
                if (resolvedFor != registry) {
                    RESOLVED.clear();
                    resolvedFor = registry;
                }
            }
        }
        HolderSet<Biome> known = RESOLVED.get(structure);
        if (known != null) return known;
        ResourceLocation key = access.registryOrThrow(Registries.STRUCTURE).getKey(structure);
        Set<ResourceLocation> ids = UnregisteredStructures1171.biomes(key, BIOMES.get(feature));
        java.util.Optional<HolderSet.Named<Biome>> started = key == null ? java.util.Optional.empty()
                : registry.getTag(net.minecraft.tags.TagKey.create(Registries.BIOME, key.withPrefix("has_structure/")));
        if (ids == null && started.isEmpty()) return null;
        java.util.LinkedHashSet<Holder<Biome>> holders = new java.util.LinkedHashSet<>();
        started.ifPresent(t -> t.forEach(holders::add));
        if (ids != null) for (ResourceLocation id : ids) registry.getHolder(ResourceKey.create(Registries.BIOME, id)).ifPresent(holders::add);
        Set<ResourceLocation> out = TAKEN_OUT.get(structure);
        if (out != null) holders.removeIf(h -> h.unwrapKey().map(k -> out.contains(k.location())).orElse(false));
        HolderSet<Biome> set = HolderSet.direct(new ArrayList<>(holders));
        synchronized (RESOLVED) {
            if (resolvedFor == registry) RESOLVED.put(structure, set);
        }
        return set;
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
     * 1.18.2 assembly in the generation context of the start being generated, without 1.18's question for the biome at the start piece (the feature asked its
     * biome before); the pieces go to the start (or the accessor given).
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
        Optional<PieceGenerator1182<JigsawConfiguration1182>> made = JigsawPlacement1182.addPieces(jigsaw, factory, pos, expansionHack, projectToHeightmap,
                false);
        if (made.isEmpty()) return;
        StructurePiecesBuilder builder = new StructurePiecesBuilder();
        made.get().generatePieces(builder, null);
        builder.build().pieces().forEach(pieces::addPiece);
    }

    // ------------------------------------------------------------------ locate

    /** 1.17's {@code level.findNearestMapFeature(feature, pos, radius, skipKnown)}: the nearest structure of that feature. */
    public static BlockPos findNearest(ServerLevel level, StructureFeature1171<?> feature, BlockPos pos, int radius, boolean skipKnown) {
        if (!level.getServer().getWorldData().worldGenOptions().generateStructures()) return null; // as ServerLevel.findNearestMapFeature did
        Registry<Structure> registry = level.registryAccess().registryOrThrow(Registries.STRUCTURE);
        List<Holder<Structure>> of = new ArrayList<>();
        registry.holders().forEach(h -> {
            if (isOf(h, feature)) of.add(h);
        });
        if (of.isEmpty()) return null;
        Pair<BlockPos, Holder<Structure>> found = level.getChunkSource().getGenerator().findNearestMapStructure(level, HolderSet.direct(of), pos, radius, skipKnown);
        return found == null ? null : found.getFirst();
    }

    /** Whether a structure of the world is of this feature: a vanilla feature is 1.21.1's structures of that kind and those mods made of it. */
    static boolean isOf(Holder<Structure> structure, StructureFeature1171<?> feature) {
        if (!(feature instanceof VanillaStructureFeature1171 view) || !view.isVanillaView()) return structure.value().type() == feature;
        var type = structure.value().type();
        return view.matches(structure) || feature == StructureFeature1171.VILLAGE && type == StructureFeature1182.VILLAGE
                || feature == StructureFeature1171.PILLAGER_OUTPOST && type == StructureFeature1182.PILLAGER_OUTPOST
                || feature == StructureFeature1171.BASTION_REMNANT && type == StructureFeature1182.BASTION_REMNANT;
    }

    /** 1.17's {@code generator.findNearestMapFeature(level, feature, pos, radius, skipKnown)}. */
    public static BlockPos findNearest(ChunkGenerator generator, ServerLevel level, StructureFeature1171<?> feature, BlockPos pos, int radius, boolean skipKnown) {
        return findNearest(level, feature, pos, radius, skipKnown);
    }
}
