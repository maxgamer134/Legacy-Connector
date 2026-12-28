package org.kylebeep.legacyconnector.v1_15_2.migrate;

import com.mojang.logging.LogUtils;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.carver.ConfiguredWorldCarver;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.server.ServerLifecycleHooks;
import org.kylebeep.legacyconnector.v1_16_5.world.StructureFeatures1165;
import org.kylebeep.legacyconnector.v1_17_1.world.DecoratedFeature1171;
import org.kylebeep.legacyconnector.v1_17_1.world.structure.ConfiguredStructureFeature1171;
import org.kylebeep.legacyconnector.v1_17_1.world.structure.StructureFeature1171;
import org.kylebeep.legacyconnector.v1_18_2.world.BiomeLoading1182;
import org.slf4j.Logger;

/**
 * Forward stage A0 (1.15.2), biomes as 1.15 mods change them: in their setup they walk {@code ForgeRegistries.BIOMES} (or name {@code Biomes.PLAINS}, a
 * biome object then) and call {@code biome.addFeature(step, feature)} and {@code biome.getMobs(category).add(spawn)} on each biome they want. 1.16 made
 * biomes data, so these become the native extension point: what a mod adds is recorded per biome id and handed to the biome's generation and spawn
 * settings by the layer's biome modifier (the 1.18.2 loading event it posts, {@link BiomeLoading1182}), as a 1.21.1 mod's biome modifier would.
 * <ul>
 *   <li>Before a world exists, {@code ForgeRegistries.BIOMES} answers the game's biomes (the objects of its world generation bootstrap, which
 *       1.21.1 ships), and {@code Biomes.X} the biome of that name; once a world runs, the world's own.</li>
 *   <li>Removing from a feature list ({@code biome.getFeaturesForStep(step)}) is carried the same way; removing from {@code getMobs} has no effect.</li>
 *   <li>A structure of a mod joins the biomes it is added to and becomes a structure of the data pack ({@link Structures1152#record}).</li>
 *   <li>A biome a 1.15 mod makes itself ({@link LegacyBiome1152}) collects its additions by object, from its constructor on; they join the game's biome of
 *       the id it was registered under. {@code level.getBiome(pos)} answers the mod's object for it ({@link #getBiome}).</li>
 * </ul>
 */
public final class Biomes1152 {
    private static final Logger LOG = LogUtils.getLogger();
    private static final Map<Object, List<Object[]>> FEATURES = new ConcurrentHashMap<>();
    private static final Map<Object, Set<net.minecraft.resources.ResourceKey<net.minecraft.world.level.levelgen.placement.PlacedFeature>>> REMOVED = new ConcurrentHashMap<>();
    private static final Map<Object, List<Object[]>> SPAWNS = new ConcurrentHashMap<>();
    private static final Map<Object, List<Object[]>> CARVERS = new ConcurrentHashMap<>();
    private static final Map<Object, Set<ConfiguredStructureFeature1171<?>>> STRUCTURES = new ConcurrentHashMap<>();
    private static final Map<List<Object>, ConfiguredFeature<?, ?>> CONFIGURED = new ConcurrentHashMap<>();
    private static final Set<String> WARNED = ConcurrentHashMap.newKeySet();
    private static volatile boolean subscribed;
    private static volatile legacyconnector.v1_20_1.net.minecraftforge.registries.IForgeRegistry<Biome> beforeWorld;

    /** 1.15's biome field names that later versions renamed or merged (the 1.18.2 stage's {@code Biomes} rows, by the 1.15 name). */
    private static final Map<String, String> RENAMED = Map.ofEntries(
            Map.entry("BADLANDS_PLATEAU", "badlands"), Map.entry("BAMBOO_JUNGLE_HILLS", "bamboo_jungle"), Map.entry("BIRCH_FOREST_HILLS", "birch_forest"),
            Map.entry("DARK_FOREST_HILLS", "dark_forest"), Map.entry("DEEP_WARM_OCEAN", "warm_ocean"), Map.entry("DESERT_HILLS", "desert"),
            Map.entry("DESERT_LAKES", "desert"), Map.entry("GIANT_SPRUCE_TAIGA", "old_growth_spruce_taiga"), Map.entry("GIANT_SPRUCE_TAIGA_HILLS", "old_growth_spruce_taiga"),
            Map.entry("GIANT_TREE_TAIGA", "old_growth_pine_taiga"), Map.entry("GIANT_TREE_TAIGA_HILLS", "old_growth_pine_taiga"),
            Map.entry("GRAVELLY_MOUNTAINS", "windswept_gravelly_hills"), Map.entry("JUNGLE_EDGE", "sparse_jungle"), Map.entry("JUNGLE_HILLS", "jungle"),
            Map.entry("MODIFIED_BADLANDS_PLATEAU", "badlands"), Map.entry("MODIFIED_GRAVELLY_MOUNTAINS", "windswept_gravelly_hills"),
            Map.entry("MODIFIED_JUNGLE", "jungle"), Map.entry("MODIFIED_JUNGLE_EDGE", "sparse_jungle"), Map.entry("MODIFIED_WOODED_BADLANDS_PLATEAU", "wooded_badlands"),
            Map.entry("MOUNTAINS", "windswept_hills"), Map.entry("MOUNTAIN_EDGE", "windswept_hills"), Map.entry("MUSHROOM_FIELD_SHORE", "mushroom_fields"),
            Map.entry("SHATTERED_SAVANNA", "windswept_savanna"), Map.entry("SHATTERED_SAVANNA_PLATEAU", "savanna_plateau"), Map.entry("SNOWY_MOUNTAINS", "snowy_plains"),
            Map.entry("SNOWY_TAIGA_HILLS", "snowy_taiga"), Map.entry("SNOWY_TAIGA_MOUNTAINS", "snowy_taiga"), Map.entry("SNOWY_TUNDRA", "snowy_plains"),
            Map.entry("STONE_SHORE", "stony_shore"), Map.entry("SWAMP_HILLS", "swamp"), Map.entry("TAIGA_HILLS", "taiga"), Map.entry("TAIGA_MOUNTAINS", "taiga"),
            Map.entry("TALL_BIRCH_FOREST", "old_growth_birch_forest"), Map.entry("TALL_BIRCH_HILLS", "old_growth_birch_forest"),
            Map.entry("WOODED_BADLANDS_PLATEAU", "wooded_badlands"), Map.entry("WOODED_HILLS", "forest"), Map.entry("WOODED_MOUNTAINS", "windswept_forest"),
            Map.entry("NETHER", "nether_wastes"), Map.entry("DEFAULT", "plains"));

    private Biomes1152() {}

    private static MinecraftServer server() {
        return ServerLifecycleHooks.getCurrentServer();
    }

    /** The 1.21.1 id of a 1.15 {@code Biomes} field. */
    static Identifier idOfField(String name) {
        return Identifier.withDefaultNamespace(RENAMED.getOrDefault(name, name.toLowerCase(java.util.Locale.ROOT)));
    }

    /** A 1.15 {@code Biomes.X} read (a biome object then, a key since 1.16): the world's biome of that id, else the game's own copy of it. */
    public static Biome vanillaField(String name) {
        Identifier id = idOfField(name);
        MinecraftServer server = server();
        if (server != null) {
            Biome biome = server.registryAccess().lookupOrThrow(Registries.BIOME).getValue(id);
            if (biome != null) return biome;
        }
        return (Biome) org.kylebeep.legacyconnector.v1_19_2.migrate.BuiltinRegistries1192.vanillaValue(Registries.BIOME, id);
    }

    /** {@code Biome.EXPLORABLE_BIOMES}: the overworld's biomes, the set "Adventuring Time" asks for (1.21.1 reads it from the overworld's preset). */
    public static java.util.Set<Biome> explorable() {
        java.util.Set<Biome> out = new java.util.LinkedHashSet<>();
        net.minecraft.world.level.biome.MultiNoiseBiomeSourceParameterList.Preset.OVERWORLD.usedBiomes().map(key -> registry().getValue(key.identifier()))
                .filter(java.util.Objects::nonNull).forEach(out::add);
        return out;
    }

    /**
     * A 1.15 jar's {@code ForgeRegistries.BIOMES}: Forge's handle while a world runs; before one (where 1.15 mods add their ores), a registry of the game's
     * own biomes, so walking it reaches every vanilla biome.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static legacyconnector.v1_20_1.net.minecraftforge.registries.IForgeRegistry forgeBiomes() {
        if (server() != null) return legacyconnector.v1_20_1.net.minecraftforge.registries.ForgeRegistries.BIOMES;
        var registry = beforeWorld;
        if (registry == null) {
            synchronized (Biomes1152.class) {
                registry = beforeWorld;
                if (registry == null) beforeWorld = registry = new legacyconnector.v1_20_1.net.minecraftforge.registries.ForgeRegistryWrapper<>(registry());
            }
        }
        registry();   // the biomes mods registered meanwhile
        return registry;
    }

    private static volatile Registry<Biome> vanilla;

    /** A 1.15 jar's {@code Registry.BIOME} (a static registry then): the world's biome registry, else the game's own biomes. */
    public static Registry<Biome> registry() {
        MinecraftServer server = server();
        if (server != null) return server.registryAccess().lookupOrThrow(Registries.BIOME);
        Registry<Biome> r = vanilla;
        if (r == null) {
            synchronized (Biomes1152.class) {
                r = vanilla;
                if (r == null) vanilla = r = vanillaBiomes();
            }
        }
        withModBiomes((MappedRegistry<Biome>) r);
        return r;
    }

    /** The biomes mods registered so far join the list before a world (mods walk it to add their ores to every biome). */
    private static void withModBiomes(MappedRegistry<Biome> registry) {
        synchronized (Biomes1152.class) {
            for (var e : org.kylebeep.legacyconnector.v1_19_2.migrate.WorldgenData1192.recorded(Registries.BIOME).entrySet()) {
                if (e.getValue() instanceof Biome b && !registry.containsKey(e.getKey())) Registry.register(registry, e.getKey(), b);
            }
        }
    }

    /** A biome a mod registers straight into {@code ForgeRegistries.BIOMES} is written as data, as one registered in the register event. */
    private static final class BiomeList extends MappedRegistry<Biome> {
        BiomeList() {
            super(Registries.BIOME, com.mojang.serialization.Lifecycle.stable());
        }

        @Override
        public net.minecraft.core.Holder.Reference<Biome> register(net.minecraft.resources.ResourceKey<Biome> key, Biome biome, net.minecraft.core.RegistrationInfo info) {
            if (org.kylebeep.legacyconnector.v1_19_2.migrate.BuiltinRegistries1192.vanillaName(biome) == null
                    && org.kylebeep.legacyconnector.v1_19_2.migrate.WorldgenData1192.idOf(Registries.BIOME, biome) == null) {
                org.kylebeep.legacyconnector.v1_19_2.migrate.BuiltinRegistries1192.registerData(Registries.BIOME, key.identifier(), biome);
            }
            return super.register(key, biome, info);
        }
    }

    private static Registry<Biome> vanillaBiomes() {
        MappedRegistry<Biome> registry = new BiomeList();
        for (java.lang.reflect.Field f : net.minecraft.world.level.biome.Biomes.class.getFields()) {
            try {
                if (!(f.get(null) instanceof net.minecraft.resources.ResourceKey<?> key)) continue;
                Object biome = org.kylebeep.legacyconnector.v1_19_2.migrate.BuiltinRegistries1192.vanillaValue(Registries.BIOME, key.identifier());
                if (biome instanceof Biome b && !registry.containsKey(key.identifier())) Registry.register(registry, key.identifier(), b);
            } catch (ReflectiveOperationException | RuntimeException e) {
                LOG.debug("1.15 biome list: {} skipped", f.getName(), e);
            }
        }
        return registry;
    }

    /** The name a biome was registered under in code, or has in the list mods walk before a world; null when neither knows it. */
    public static Identifier nameBeforeWorld(Biome biome) {
        Identifier id = org.kylebeep.legacyconnector.v1_19_2.migrate.WorldgenData1192.idOf(Registries.BIOME, biome);
        Registry<Biome> list = vanilla;
        return id == null && list != null ? list.getKey(biome) : id;
    }

    private static Identifier id(Biome biome) {
        MinecraftServer server = server();
        Identifier id = server == null ? null : server.registryAccess().lookupOrThrow(Registries.BIOME).getKey(biome);
        if (id == null) id = org.kylebeep.legacyconnector.v1_19_2.migrate.BuiltinRegistries1192.vanillaName(biome);
        if (id == null) id = org.kylebeep.legacyconnector.v1_19_2.migrate.WorldgenData1192.idOf(Registries.BIOME, biome);
        if (id == null && beforeWorld != null) id = beforeWorld.getKey(biome);
        return id;
    }

    /** What a biome's additions are kept under: a mod's own biome object itself (it has no id yet in its constructor), any other biome's id. */
    static Object owner(Biome biome) {
        return biome instanceof LegacyBiome1152 ? biome : id(biome);
    }

    /** The mod's own biome object registered under {@code id}, or null. */
    private static LegacyBiome1152 own(Identifier id) {
        if (id == null) return null;
        java.util.Optional<LegacyBiome1152> known = OWN.get(id);
        if (known != null) return known.orElse(null);
        LegacyBiome1152 own = org.kylebeep.legacyconnector.v1_19_2.migrate.WorldgenData1192.recordedValue(Registries.BIOME, id) instanceof LegacyBiome1152 b ? b : null;
        if (server() != null) OWN.put(id, java.util.Optional.ofNullable(own));   // registration is over
        return own;
    }

    private static final Map<Identifier, java.util.Optional<LegacyBiome1152>> OWN = new ConcurrentHashMap<>();

    /**
     * 1.15's {@code level.getBiome(pos)}: for a biome a 1.15 mod made, the mod's own object (the game's is the copy read from its data), so that
     * {@code biome == ModBiomes.X}, {@code instanceof} and the class's own methods work.
     */
    public static Biome getBiome(net.minecraft.world.level.LevelReader level, net.minecraft.core.BlockPos pos) {
        var holder = level.getBiome(pos);
        LegacyBiome1152 own = own(holder.unwrapKey().map(net.minecraft.resources.ResourceKey::identifier).orElse(null));
        return own != null ? own : holder.value();
    }

    /** The game's biome a 1.15 biome object stands for: the running world's of its id, else the object. */
    static Biome inWorld(Biome biome) {
        MinecraftServer server = server();
        if (server == null || !(biome instanceof LegacyBiome1152)) return biome;
        Identifier id = id(biome);
        Biome found = id == null ? null : server.registryAccess().lookupOrThrow(Registries.BIOME).getValue(id);
        return found == null ? biome : found;
    }

    /** What {@code BiomeDefaultFeatures.addXxx(biome)} adds ({@link BiomeDefaults1152}), run on the biome's builder when it loads, in the mod's order. */
    static void defaults(Biome biome, java.util.function.Consumer<net.minecraft.world.level.biome.BiomeGenerationSettings.Builder> additions) {
        Object id = target(biome, "default feature");
        if (id == null) return;
        FEATURES.computeIfAbsent(id, k -> new CopyOnWriteArrayList<>()).add(new Object[] {null, additions});
        subscribe();
    }

    /** 1.15's {@code biome.getCarvers(step)}: the configured carvers. */
    public static List<ConfiguredWorldCarver<?>> getCarvers(Biome biome, GenerationStep.Carving step) {
        List<ConfiguredWorldCarver<?>> out = new ArrayList<>();
        for (var carver : inWorld(biome).getGenerationSettings().getCarvers(step)) out.add(carver.value());
        Object id = owner(biome);
        if (server() == null && id != null) {
            for (Object[] c : CARVERS.getOrDefault(id, List.of())) if (c[0] == step) out.add((ConfiguredWorldCarver<?>) c[1]);
        }
        return out;
    }

    /** 1.15's {@code biome.getFlowerFeatures()}. */
    public static List<ConfiguredFeature<?, ?>> getFlowerFeatures(Biome biome) {
        return inWorld(biome).getGenerationSettings().getBoneMealFeatures();
    }

    /** 1.15's {@code biome.getSurfaceBuilder()}. */
    public static org.kylebeep.legacyconnector.v1_16_5.migrate.ConfiguredSurfaceBuilder1165 getSurfaceBuilder(Biome biome) {
        return org.kylebeep.legacyconnector.v1_16_5.world.BiomeTerrain1165.surfaceOf(biome);
    }

    /** 1.15's {@code biome.getSurfaceBuilderConfig()}. */
    public static org.kylebeep.legacyconnector.v1_16_5.migrate.SurfaceBuilderConfiguration1165 getSurfaceBuilderConfig(Biome biome) {
        return getSurfaceBuilder(biome).config();
    }

    /** 1.15's {@code biome.getParent()}: the biome a mod's biome is a variant of; the game's variants are biomes of their own since 1.18. */
    public static String getParent(Biome biome) {
        return biome instanceof LegacyBiome1152 own ? own.getParent() : null;
    }

    /** 1.15's {@code biome.isMutated()}. */
    public static boolean isMutated(Biome biome) {
        return getParent(biome) != null;
    }

    /** 1.15's {@code Biome.getMutatedVariant(biome)}: the biome a mod made whose parent is {@code biome}, or null. */
    public static Biome getMutatedVariant(Biome biome) {
        Identifier id = biome == null ? null : id(biome);
        if (id == null) return null;
        for (Object value : org.kylebeep.legacyconnector.v1_19_2.migrate.WorldgenData1192.recorded(Registries.BIOME).values()) {
            if (value instanceof LegacyBiome1152 b && b.getParent() != null && id.equals(Identifier.tryParse(b.getParent()))) return b;
        }
        return null;
    }

    /** 1.15's {@code biome.generate(step, generator, level, seed, random, pos)}: a mod's chunk generator decorates a chunk with a step of the biome. */
    public static void generate(Biome biome, GenerationStep.Decoration step, net.minecraft.world.level.chunk.ChunkGenerator generator,
            net.minecraft.world.level.LevelAccessor level, long seed, net.minecraft.world.level.levelgen.WorldgenRandom random, net.minecraft.core.BlockPos pos) {
        var steps = inWorld(biome).getGenerationSettings().features();
        if (step.ordinal() >= steps.size() || !(level instanceof net.minecraft.world.level.WorldGenLevel region)) return;
        int index = 0;
        for (var feature : steps.get(step.ordinal())) {
            random.setFeatureSeed(seed, index++, step.ordinal());
            feature.value().placeWithBiomeCheck(region, generator, random, pos);
        }
    }

    /** 1.15 Forge's {@code BiomeManager.addBiome(type, entry)} (nothing answered; whether it was added since 1.16). */
    public static void addBiome(org.kylebeep.legacyconnector.v1_16_5.migrate.BiomeManager1165.BiomeType type,
            org.kylebeep.legacyconnector.v1_16_5.migrate.BiomeManager1165.BiomeEntry entry) {
        org.kylebeep.legacyconnector.v1_16_5.migrate.BiomeManager1165.addBiome(type, entry);
    }

    static Object target(Biome biome, String what) {
        Object id = owner(biome);
        if (id == null && WARNED.add(what)) LOG.warn("A 1.15.2 mod added a {} to a biome the layer has no id for; it is left out", what);
        return id;
    }

    /** 1.15's {@code biome.addFeature(step, feature)}: the feature joins the biome's step when the biome loads. */
    public static void addFeature(Biome biome, GenerationStep.Decoration step, ConfiguredFeature<?, ?> feature) {
        ConfiguredStructureFeature1171<?> structure = structureOf(feature);
        if (structure != null) {
            // the step that built a started structure's pieces: 1.21.1 does that itself, in the structure's step
            if (step != null) StructureFeature1171.STEP.putIfAbsent(structure.feature, step);
            return;
        }
        Object id = target(biome, "feature");
        if (id == null) return;
        FEATURES.computeIfAbsent(id, k -> new CopyOnWriteArrayList<>()).add(new Object[] {step, feature});
        subscribe();
    }

    /**
     * 1.14/1.15's {@code biome.getFeaturesForStep(step)}: the biome's features of the step and what mods added to it. The list was the biome's own, and
     * mods take vanilla's ores out of it or add to it: both are recorded and applied when the biome loads.
     */
    public static List<ConfiguredFeature<?, ?>> featuresForStep(Biome biome, GenerationStep.Decoration step) {
        return new StepFeatures(biome, step);
    }

    private static final class StepFeatures extends java.util.AbstractList<ConfiguredFeature<?, ?>> {
        private final Biome biome;
        private final GenerationStep.Decoration step;
        private final List<ConfiguredFeature<?, ?>> features = new ArrayList<>();
        /** Per entry: the key of the biome's placed feature, or the record of a mod's addition. */
        private final List<Object> sources = new ArrayList<>();

        StepFeatures(Biome biome, GenerationStep.Decoration step) {
            this.biome = biome;
            this.step = step;
            Object id = owner(biome);
            Set<?> removed = id == null ? Set.of() : REMOVED.getOrDefault(id, Set.of());
            var steps = inWorld(biome).getGenerationSettings().features();
            if (step.ordinal() < steps.size()) {
                for (var placed : steps.get(step.ordinal())) {
                    var key = placed.unwrapKey().orElse(null);
                    if (key == null || removed.contains(key) || !placed.isBound() || !placed.value().feature().isBound()) continue;
                    var value = placed.value();
                    features.add(new ConfiguredFeature<>(DecoratedFeature1171.INSTANCE, new DecoratedFeature1171.Config(value.feature(), value.placement())));
                    sources.add(key);
                }
            }
            if (id == null) return;
            for (Object[] added : FEATURES.getOrDefault(id, List.of())) {
                if (added[0] != step) continue;
                features.add((ConfiguredFeature<?, ?>) added[1]);
                sources.add(added);
            }
        }

        @Override
        public ConfiguredFeature<?, ?> get(int index) {
            return features.get(index);
        }

        @Override
        public int size() {
            return features.size();
        }

        @Override
        public void add(int index, ConfiguredFeature<?, ?> feature) {
            addFeature(biome, step, feature);
            Object id = owner(biome);
            Object source = null;
            for (Object[] added : id == null ? List.<Object[]>of() : FEATURES.getOrDefault(id, List.of())) if (added[1] == feature) source = added;
            features.add(index, feature);
            sources.add(index, source);
            modCount++;
        }

        /** A mod that puts its own feature in the place of the game's (the End's gateways and spikes): the game's leaves the biome, the mod's joins it. */
        @Override
        public ConfiguredFeature<?, ?> set(int index, ConfiguredFeature<?, ?> feature) {
            ConfiguredFeature<?, ?> old = remove(index);
            add(index, feature);
            return old;
        }

        @Override
        @SuppressWarnings("unchecked")
        public ConfiguredFeature<?, ?> remove(int index) {
            Object source = sources.remove(index);
            Object id = target(biome, "feature removal");
            if (id != null && source instanceof net.minecraft.resources.ResourceKey<?> key) {
                REMOVED.computeIfAbsent(id, k -> ConcurrentHashMap.newKeySet())
                        .add((net.minecraft.resources.ResourceKey<net.minecraft.world.level.levelgen.placement.PlacedFeature>) key);
                subscribe();
            } else if (id != null && source != null) {
                FEATURES.getOrDefault(id, new ArrayList<>()).remove(source);
            }
            modCount++;
            return features.remove(index);
        }
    }

    /** 1.15's {@code biome.addCarver(step, carver)}: the carver joins the biome's when the biome loads. */
    public static void addCarver(Biome biome, GenerationStep.Carving step, ConfiguredWorldCarver<?> carver) {
        Object id = target(biome, "carver");
        if (id == null) return;
        CARVERS.computeIfAbsent(id, k -> new CopyOnWriteArrayList<>()).add(new Object[] {step, carver});
        subscribe();
    }

    /** 1.15's protected {@code biome.addSpawn(category, spawn)} (mods reach it with an access transformer). */
    public static void addSpawn(Biome biome, MobCategory category, MobSpawnSettings.SpawnerData spawn) {
        Object id = target(biome, "spawn");
        if (id == null) return;
        SPAWNS.computeIfAbsent(id, k -> new CopyOnWriteArrayList<>()).add(new Object[] {category, spawn});
        subscribe();
    }

    /**
     * 1.15's {@code structure.configured(config)}, a configured feature then. Mods call it once per biome in a loop; the same structure and
     * configuration answer the same object, so that it stays one structure in 1.21.1.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static ConfiguredFeature<?, ?> configuredStructure(StructureFeature1171 structure, FeatureConfiguration config) {
        return CONFIGURED.computeIfAbsent(List.of(structure, config), k -> new ConfiguredFeature<>(new LegacyStructureStep1152(structure.configured(config)), NoneFeatureConfiguration.INSTANCE));
    }

    /**
     * The structure of what {@link #configuredStructure} made, also inside {@code decorated(...)}; null for any other feature. A mod's helper that takes
     * its structures as plain {@code Feature}s (Illagers+ 2.2) configures them by the feature's own method, so the structure itself is the feature there.
     */
    static ConfiguredStructureFeature1171<?> structureOf(ConfiguredFeature<?, ?> feature) {
        ConfiguredFeature<?, ?> f = feature;
        for (int depth = 0; f != null && depth < 8; depth++) {
            if (f.feature() instanceof LegacyStructureStep1152 step) return step.structure;
            if (f.feature() instanceof StructureFeature1171<?> structure) return structureOf(configuredStructure(structure, f.config()));
            f = f.config() instanceof DecoratedFeature1171.Config c && c.feature().isBound() ? c.feature().value() : null;
        }
        return null;
    }

    /** 1.15's {@code biome.addStructureStart(configuredStructure)}: the structure may start in the biome (its biomes since 1.18). */
    public static void addStructureStart(Biome biome, ConfiguredFeature<?, ?> feature) {
        addStructureStart(biome, structureOf(feature));
    }

    /** 1.16.1's {@code biome.addStructureStart(configuredStructureFeature)}: the same, with the configured structure itself. */
    public static void addStructureStart(Biome biome, ConfiguredStructureFeature1171<?> structure) {
        Object id = target(biome, "structure");
        if (id == null || structure == null) return;
        Identifier vanilla = StructureFeatures1165.structureOf(structure);
        if (vanilla != null) {
            StructureFeatures1165.addBiome(vanilla, () -> id(biome));   // the biome joins the structure's own biome tag
        } else {
            Structures1152.record(structure);
        }
        STRUCTURES.computeIfAbsent(id, k -> ConcurrentHashMap.newKeySet()).add(structure);
        subscribe();
    }

    /** The configured structure of that feature a mod started in the biome, or null. */
    static ConfiguredStructureFeature1171<?> started(Biome biome, StructureFeature1171<?> structure) {
        Object id = owner(biome);
        if (id == null) return null;
        for (ConfiguredStructureFeature1171<?> s : STRUCTURES.getOrDefault(id, Set.of())) if (s.feature == structure) return s;
        return null;
    }

    /** 1.15's {@code biome.isValidStart(structure)}: whether the structure starts in the biome: one a mod added, or one of the running world. */
    public static boolean isValidStart(Biome biome, StructureFeature1171<?> structure) {
        Object id = owner(biome);
        if (id == null) return false;
        for (ConfiguredStructureFeature1171<?> s : STRUCTURES.getOrDefault(id, Set.of())) if (s.feature == structure) return true;
        MinecraftServer server = server();
        if (server == null) return false;
        var holder = server.registryAccess().lookupOrThrow(Registries.BIOME).wrapAsHolder(inWorld(biome));
        for (var s : server.registryAccess().lookupOrThrow(Registries.STRUCTURE)) {
            if (s instanceof ConfiguredStructureFeature1171<?> c && c.feature == structure && s.biomes().contains(holder)) return true;
        }
        return false;
    }

    /**
     * 1.15's {@code biome.getMobs(category)} (a mutable list then): the biome's spawns of the category; what the mod adds to the list joins the biome's
     * spawns when the biome loads.
     */
    public static List<MobSpawnSettings.SpawnerData> getMobs(Biome biome, MobCategory category) {
        Object id = owner(biome);
        List<MobSpawnSettings.SpawnerData> current = new ArrayList<>(inWorld(biome).getMobSettings().getMobs(category).unwrap());
        // before a world, the spawns the mod gave its own biome so far
        if (server() == null && id != null) for (Object[] s : SPAWNS.getOrDefault(id, List.of())) if (s[0] == category) current.add((MobSpawnSettings.SpawnerData) s[1]);
        return new Additions(current, id, category);
    }

    private static final class Additions extends ArrayList<MobSpawnSettings.SpawnerData> {
        private final Object biome;
        private final MobCategory category;

        Additions(Collection<MobSpawnSettings.SpawnerData> current, Object biome, MobCategory category) {
            super(current);
            this.biome = biome;
            this.category = category;
        }

        private void record(MobSpawnSettings.SpawnerData spawn) {
            if (biome == null || spawn == null) return;
            SPAWNS.computeIfAbsent(biome, k -> new CopyOnWriteArrayList<>()).add(new Object[] {category, spawn});
            subscribe();
        }

        @Override
        public boolean add(MobSpawnSettings.SpawnerData spawn) {
            record(spawn);
            return super.add(spawn);
        }

        @Override
        public void add(int index, MobSpawnSettings.SpawnerData spawn) {
            record(spawn);
            super.add(index, spawn);
        }

        @Override
        public boolean addAll(Collection<? extends MobSpawnSettings.SpawnerData> spawns) {
            spawns.forEach(this::record);
            return super.addAll(spawns);
        }
    }

    static void subscribe() {
        if (subscribed) return;
        synchronized (Biomes1152.class) {
            if (subscribed) return;
            NeoForge.EVENT_BUS.addListener(Biomes1152::onBiomeLoading);
            subscribed = true;
        }
    }

    /** The layer's biome modifier loads a biome: the features and spawns 1.15 mods added to it. */
    private static void onBiomeLoading(BiomeLoading1182 event) {
        LegacyBiome1152 own = own(event.getName());
        if (own != null) {
            var colors = own.ownColors(event.getEffects());
            if (colors != null) event.layerEffects(colors);
            apply(event, own);
        }
        apply(event, event.getName());
    }

    /** The additions kept under {@code id} (a biome id, or a mod's own biome object). */
    @SuppressWarnings("unchecked")
    private static void apply(BiomeLoading1182 event, Object id) {
        BiomeFields1152.apply(event, id);
        Set<net.minecraft.resources.ResourceKey<net.minecraft.world.level.levelgen.placement.PlacedFeature>> removed = REMOVED.get(id);
        if (removed != null) {
            for (GenerationStep.Decoration step : GenerationStep.Decoration.values()) {
                event.getGeneration().getFeatures(step).removeIf(h -> h.unwrapKey().filter(removed::contains).isPresent());
            }
        }
        for (Object[] f : FEATURES.getOrDefault(id, List.of())) {
            try {
                if (f[0] == null) {
                    ((java.util.function.Consumer<net.minecraft.world.level.biome.BiomeGenerationSettings.Builder>) f[1]).accept(event.getGeneration());
                    continue;
                }
                org.kylebeep.legacyconnector.v1_17_1.world.Features1171.addFeature(event.getGeneration(), (GenerationStep.Decoration) f[0], (ConfiguredFeature<?, ?>) f[1]);
            } catch (RuntimeException | LinkageError e) {
                if (WARNED.add("f" + id)) LOG.warn("A 1.15.2 feature could not be added to biome {}: {}", event.getName(), e.toString());
            }
        }
        for (Object[] c : CARVERS.getOrDefault(id, List.of())) {
            event.getGeneration().addCarver((GenerationStep.Carving) c[0], net.minecraft.core.Holder.direct((ConfiguredWorldCarver<?>) c[1]));
        }
        for (ConfiguredStructureFeature1171<?> s : STRUCTURES.getOrDefault(id, Set.of())) {
            if (StructureFeatures1165.structureOf(s) != null) continue;   // in the structure's biome tag
            org.kylebeep.legacyconnector.v1_17_1.world.structure.Structures1171.addStructureStart(event.getGeneration(), s);
        }
        for (Object[] s : SPAWNS.getOrDefault(id, List.of())) event.getSpawns().addSpawn((MobCategory) s[0], (MobSpawnSettings.SpawnerData) s[1]);
    }

    /** 1.15's {@code biome.getDescriptionId()}: {@code biome.<namespace>.<path>} of its id. */
    public static String getDescriptionId(Biome biome) {
        Identifier id = id(biome);
        return id == null ? "biome.minecraft.plains" : net.minecraft.util.Util.makeDescriptionId("biome", id);
    }

    /** 1.15's {@code biome.getName()}: the translated name of its id. */
    public static net.minecraft.network.chat.Component getName(Biome biome) {
        return net.minecraft.network.chat.Component.translatable(getDescriptionId(biome));
    }

    /** 1.15's {@code biome.getCreatureProbability()} (1.16 moved it to the spawn settings). */
    public static float getCreatureProbability(Biome biome) {
        return inWorld(biome).getMobSettings().getCreatureProbability();
    }

    /** {@code BiomeDictionary.getBiomes(type)} up to 1.15: the biomes themselves, not their keys. */
    public static java.util.Set<Biome> ofType(org.kylebeep.legacyconnector.v1_18_2.world.BiomeDictionary1182.Type type) {
        java.util.Set<Biome> out = new java.util.LinkedHashSet<>();
        for (net.minecraft.resources.ResourceKey<Biome> key : org.kylebeep.legacyconnector.v1_18_2.world.BiomeDictionary1182.getBiomes(type)) {
            Biome biome = registry().getValue(key.identifier());
            if (biome != null) out.add(biome);
        }
        return out;
    }

    /** The key of a 1.15 biome object, for calls that take a key since 1.16 ({@code BiomeDictionary}). */
    public static net.minecraft.resources.ResourceKey<Biome> key(Biome biome) {
        Identifier id = id(biome);
        return id == null ? net.minecraft.world.level.biome.Biomes.PLAINS : net.minecraft.resources.ResourceKey.create(Registries.BIOME, id);
    }
}
