package org.kylebeep.legacyconnector.v1_16_5.world;

import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.biome.Biome;
import org.kylebeep.legacyconnector.v1_16_5.migrate.ConfiguredSurfaceBuilder1165;

/**
 * The 1.16 depth and scale of biomes a mod builds in code ({@code new Biome.Builder().depth(d).scale(s)...build()}): 1.18 dropped both, so the builder
 * calls are recorded here (forward/1.16.5 mc-calls rows) and tied to the biome's id when the mod registers it, for {@link Terrain1165}. A biome that
 * never told its height gets one inferred from its name, as 1.16's vanilla biomes of that kind had it.
 */
public final class BiomeTerrain1165 {
    private static final Map<Object, float[]> PENDING = Collections.synchronizedMap(new WeakHashMap<>());
    private static final Map<Biome, float[]> BUILT = Collections.synchronizedMap(new WeakHashMap<>());
    private static final Map<String, float[]> BY_ID = new ConcurrentHashMap<>();
    // the configured surface builder a biome built in code was given (BiomeGenerationSettings.Builder.surfaceBuilder), for LegacySurfaceRule1165
    private static final Map<Object, Object> PENDING_SURFACE = Collections.synchronizedMap(new WeakHashMap<>());
    private static final Map<Object, Object> SETTINGS_SURFACE = Collections.synchronizedMap(new WeakHashMap<>());
    private static final Map<Biome, Object> BUILT_SURFACE = Collections.synchronizedMap(new WeakHashMap<>());
    private static final Map<String, Object> SURFACE_BY_ID = new ConcurrentHashMap<>();
    /** 1.16 {@code StructureFeatures} constants a biome built in code was given (their 1.21.1 structure ids), until the biome has its id. */
    private static final Map<Object, java.util.List<Identifier>> PENDING_STARTS = Collections.synchronizedMap(new WeakHashMap<>());
    private static final Map<Object, java.util.List<Identifier>> SETTINGS_STARTS = Collections.synchronizedMap(new WeakHashMap<>());
    private static final Map<Biome, java.util.List<Identifier>> BUILT_STARTS = Collections.synchronizedMap(new WeakHashMap<>());

    private static final Map<Biome.BiomeBuilder, Object> PENDING_CATEGORY = Collections.synchronizedMap(new WeakHashMap<>());
    private static final Map<Biome, Object> BUILT_CATEGORY = Collections.synchronizedMap(new WeakHashMap<>());
    private static final Map<Identifier, Object> CATEGORY_BY_ID = new java.util.concurrent.ConcurrentHashMap<>();

    private BiomeTerrain1165() {}

    /** 1.16 {@code Biome.Builder.depth(depth)}. */
    public static Biome.BiomeBuilder depth(Biome.BiomeBuilder builder, float depth) {
        PENDING.computeIfAbsent(builder, b -> new float[] {Float.NaN, Float.NaN})[0] = depth;
        return builder;
    }

    /** 1.16 {@code Biome.Builder.scale(scale)}. */
    public static Biome.BiomeBuilder scale(Biome.BiomeBuilder builder, float scale) {
        PENDING.computeIfAbsent(builder, b -> new float[] {Float.NaN, Float.NaN})[1] = scale;
        return builder;
    }

    /** The category a builder was given: 1.21.1's biome has none, and one written as data is another object, so it is kept for the biome's id ({@link #categoryOf}). */
    public static void category(Biome.BiomeBuilder builder, Object category) {
        if (category != null) PENDING_CATEGORY.put(builder, category);
    }

    /** The {@code BiomeCategory1182} the biome registered under {@code id} was built with in code, or null. */
    public static Object categoryOf(Identifier id) {
        return CATEGORY_BY_ID.get(id);
    }

    /** 1.16 {@code Biome.Builder.build()}: the biome, remembered with the depth and scale its builder was given. */
    public static Biome build(Biome.BiomeBuilder builder) {
        Biome biome = builder.build();
        float[] terrain = PENDING.get(builder);
        if (terrain != null) BUILT.put(biome, terrain.clone());
        Object surface = SETTINGS_SURFACE.get(biome.getGenerationSettings());
        if (surface != null) BUILT_SURFACE.put(biome, surface);
        java.util.List<Identifier> starts = SETTINGS_STARTS.get(biome.getGenerationSettings());
        if (starts != null) BUILT_STARTS.put(biome, starts);
        Object category = PENDING_CATEGORY.get(builder);
        if (category != null) BUILT_CATEGORY.put(biome, category);
        return biome;
    }

    /** A biome object standing for {@code built} (a 1.15 mod's own biome class): the terrain values of the builder and its surface are its. */
    public static void adopt(Biome built, Biome biome, Object surface) {
        float[] terrain = BUILT.get(built);
        if (terrain != null) BUILT.put(biome, terrain.clone());
        if (surface != null) BUILT_SURFACE.put(biome, surface);
    }

    /** 1.16 {@code BiomeGenerationSettings.Builder.surfaceBuilder(surface)} (a {@code ConfiguredSurfaceBuilder1165}). */
    public static void surfaceBuilder(Object generationBuilder, Object surface) {
        PENDING_SURFACE.put(generationBuilder, surface);
        // a biome being loaded (Forge's BiomeLoadingEvent let a mod change its surface builder): the biome's surface from now on
        Identifier loading = org.kylebeep.legacyconnector.v1_18_2.world.BiomeLoading1182.biomeOf(generationBuilder);
        if (loading != null && surface != null) {
            SURFACE_BY_ID.put(loading.toString(), surface);
            SurfaceExtensions1165.surfaceRecorded();
        }
    }

    /** {@code BiomeGenerationSettings.Builder.build()} (every legacy jar's, through the 1.19.2 stage): the settings keep the builder's surface. */
    public static void settingsBuilt(Object generationBuilder, Object settings) {
        Object surface = PENDING_SURFACE.get(generationBuilder);
        if (surface != null) SETTINGS_SURFACE.put(settings, surface);
        java.util.List<Identifier> starts = PENDING_STARTS.get(generationBuilder);
        if (starts != null) SETTINGS_STARTS.put(settings, starts);
    }

    /** Generation settings made with 1.16's constructor: they keep the surface builder they were given. */
    public static void settingsSurface(Object settings, Object surface) {
        if (surface != null) SETTINGS_SURFACE.put(settings, surface);
    }

    /** A surface builder written to the settings of the biome {@code id} after it was built: the biome's surface from now on. */
    public static void idSurface(String id, Object surface) {
        if (id != null && surface != null) SURFACE_BY_ID.put(id, surface);
    }

    /** A vanilla structure written to settings not yet tied to a biome id: it joins the structure's biome tag with the biome built from them. */
    public static void settingsStart(Object settings, Identifier structure) {
        SETTINGS_STARTS.computeIfAbsent(settings, k -> new java.util.concurrent.CopyOnWriteArrayList<>()).add(structure);
    }

    /** A vanilla structure (1.16 {@code StructureFeatures}) added to a biome built in code: it joins the structure's biome tag once the biome has an id. */
    public static void structureStart(Object generationBuilder, Identifier structure) {
        PENDING_STARTS.computeIfAbsent(generationBuilder, k -> new java.util.concurrent.CopyOnWriteArrayList<>()).add(structure);
    }

    /** The vanilla structures added to a generation builder of a biome built in code, waiting for the biome's id; for tests. */
    static java.util.List<Identifier> pendingStarts(Object generationBuilder) {
        return PENDING_STARTS.getOrDefault(generationBuilder, java.util.List.of());
    }

    /** The ids of the 1.16 biomes built in code that have a surface builder (a copy). */
    static java.util.List<String> surfaceIds() {
        return java.util.List.copyOf(SURFACE_BY_ID.keySet());
    }

    /** Whether any 1.16 biome brought its own surface builder. */
    public static boolean hasSurfaces() {
        return !SURFACE_BY_ID.isEmpty();
    }

    /** The configured surface builder (a {@code ConfiguredSurfaceBuilder1165}) the biome {@code id} was built with in code, or null. */
    public static Object surface(String id) {
        Object surface = SURFACE_BY_ID.get(id);
        Object resolved = resolve(surface);
        if (resolved != surface && resolved != null) SURFACE_BY_ID.put(id, resolved);
        return resolved;
    }

    /** A surface given as 1.16 did ({@code builder.surfaceBuilder(() -> configured)}): the configured builder, read when first needed. */
    private static Object resolve(Object surface) {
        if (surface instanceof java.util.function.Supplier<?> supplier && !(surface instanceof ConfiguredSurfaceBuilder1165)) {
            try {
                return supplier.get();
            } catch (RuntimeException e) {
                return null;
            }
        }
        return surface;
    }

    /** The surface the generation settings were built with in code, or null. */
    public static ConfiguredSurfaceBuilder1165 surfaceOfSettings(Object settings) {
        return resolve(SETTINGS_SURFACE.get(settings)) instanceof ConfiguredSurfaceBuilder1165 configured ? configured : null;
    }

    /** The surface given to a generation builder that has not been built yet (Forge's {@code getSurfaceBuilder()}), or null. */
    public static ConfiguredSurfaceBuilder1165 pendingSurface(Object generationBuilder) {
        Object surface = resolve(PENDING_SURFACE.get(generationBuilder));
        if (surface instanceof ConfiguredSurfaceBuilder1165 configured) return configured;
        // a biome being loaded (Forge's BiomeLoadingEvent): the builder starts with the biome's own surface, as Forge 36's did
        Identifier loading = org.kylebeep.legacyconnector.v1_18_2.world.BiomeLoading1182.biomeOf(generationBuilder);
        return loading != null ? surfaceOfId(loading.toString()) : null;
    }

    /**
     * The surface builder of a biome, as 1.16's {@code biome.getGenerationSettings().getSurfaceBuilder().get()}: the one it was built with in code,
     * else 1.16 vanilla's for a vanilla biome, else grass (1.16's default).
     */
    public static ConfiguredSurfaceBuilder1165 surfaceOf(Biome biome) {
        Object built = resolve(BUILT_SURFACE.get(biome));
        if (built instanceof ConfiguredSurfaceBuilder1165 configured) return configured;
        return surfaceOfId(Biomes1165.idOf(biome));
    }

    /** The surface builder of the biome {@code id} (see {@link #surfaceOf(Biome)}). */
    public static ConfiguredSurfaceBuilder1165 surfaceOfId(String id) {
        if (id != null && surface(id) instanceof ConfiguredSurfaceBuilder1165 configured) return configured;
        return ConfiguredSurfaceBuilder1165.named(vanillaSurface(id));
    }

    /** 1.16 vanilla's {@code ConfiguredSurfaceBuilders} constant of a vanilla biome (1.16's or 1.18's id; 1.16's VanillaBiomes), grass for any other. */
    static String vanillaSurface(String id) {
        if (id == null || !id.startsWith("minecraft:")) return "GRASS";
        return switch (id.substring("minecraft:".length())) {
            case "desert", "desert_hills", "desert_lakes", "beach", "snowy_beach" -> "DESERT";
            case "warm_ocean", "deep_warm_ocean" -> "FULL_SAND";
            case "lukewarm_ocean", "deep_lukewarm_ocean" -> "OCEAN_SAND";
            case "frozen_ocean", "deep_frozen_ocean" -> "FROZEN_OCEAN";
            case "stone_shore", "stony_shore" -> "STONE";
            case "mushroom_fields", "mushroom_field_shore" -> "MYCELIUM";
            case "badlands", "badlands_plateau", "modified_badlands_plateau" -> "BADLANDS";
            case "wooded_badlands_plateau", "modified_wooded_badlands_plateau", "wooded_badlands" -> "WOODED_BADLANDS";
            case "eroded_badlands" -> "ERODED_BADLANDS";
            case "mountains", "wooded_mountains", "windswept_hills", "windswept_forest" -> "MOUNTAIN";
            case "gravelly_mountains", "modified_gravelly_mountains", "windswept_gravelly_hills" -> "GRAVELLY_MOUNTAIN";
            case "shattered_savanna", "shattered_savanna_plateau", "windswept_savanna" -> "SHATTERED_SAVANNA";
            case "giant_tree_taiga", "giant_tree_taiga_hills", "giant_spruce_taiga", "giant_spruce_taiga_hills", "old_growth_pine_taiga",
                    "old_growth_spruce_taiga" -> "GIANT_TREE_TAIGA";
            case "swamp", "swamp_hills" -> "SWAMP";
            case "ice_spikes" -> "ICE_SPIKES";
            case "nether_wastes" -> "NETHER";
            case "crimson_forest" -> "CRIMSON_FOREST";
            case "warped_forest" -> "WARPED_FOREST";
            case "soul_sand_valley" -> "SOUL_SAND_VALLEY";
            case "basalt_deltas" -> "BASALT_DELTAS";
            case "the_end", "small_end_islands", "end_midlands", "end_highlands", "end_barrens" -> "END";
            case "the_void" -> "NOPE";
            default -> "GRASS";
        };
    }

    /** The depth and scale a biome object was built or set with ({@code NaN} where not given), or null. */
    public static float[] builtTerrain(Biome biome) {
        return BUILT.get(biome);
    }

    /** 1.16 {@code biome.depth = d} / {@code biome.scale = s} (a NaN keeps that value): the terrain the biome is generated with from now on. */
    public static void setTerrain(Biome biome, float depth, float scale) {
        String id = Biomes1165.idOf(biome);
        float[] terrain = BUILT.computeIfAbsent(biome, b -> new float[] {Float.NaN, Float.NaN});
        if (!Float.isNaN(depth)) terrain[0] = depth;
        if (!Float.isNaN(scale)) terrain[1] = scale;
        if (id != null) {
            float[] byId = BY_ID.computeIfAbsent(id, k -> new float[] {Float.NaN, Float.NaN});
            if (!Float.isNaN(depth)) byId[0] = depth;
            if (!Float.isNaN(scale)) byId[1] = scale;
        }
    }

    /** A biome object registered under {@code id} (any registration path of the layer): its recorded terrain, if any, gets the id. */
    public static void named(Identifier id, Object value) {
        if (!(value instanceof Biome biome)) return;
        Object category = BUILT_CATEGORY.get(biome);
        if (category != null) CATEGORY_BY_ID.put(id, category);
        float[] terrain = BUILT.get(biome);
        if (terrain != null) BY_ID.put(id.toString(), terrain);
        Object surface = BUILT_SURFACE.get(biome);
        if (surface != null) {
            SURFACE_BY_ID.put(id.toString(), surface);
            SurfaceExtensions1165.surfaceRecorded();
        }
        java.util.List<Identifier> starts = BUILT_STARTS.get(biome);
        if (starts != null) for (Identifier s : starts) StructureFeatures1165.addBiome(s, id);
    }

    /**
     * 1.16 Forge's {@code BiomeLoadingEvent.setDepth}/{@code setScale} for the biome {@code id} (a NaN keeps that value): recorded by id, which
     * {@link Terrain1165} reads again when a level's random state is built (after the biomes loaded), so the terrain follows it as in 1.16.
     */
    public static void setTerrain(String id, float depth, float scale) {
        if (id == null) return;
        float[] byId = BY_ID.computeIfAbsent(id, k -> new float[] {Float.NaN, Float.NaN});
        if (!Float.isNaN(depth)) byId[0] = depth;
        if (!Float.isNaN(scale)) byId[1] = scale;
    }

    /** The depth and scale recorded for {@code id} by a builder or a setter ({@code NaN} where not given), or null: none recorded. */
    static float[] recorded(String id) {
        return id == null || id.isEmpty() ? null : BY_ID.get(id);
    }

    public static float depth(String id) {
        float[] t = recorded(id);
        return t != null && !Float.isNaN(t[0]) ? t[0] : infer(id)[0];
    }

    public static float scale(String id) {
        float[] t = recorded(id);
        return t != null && !Float.isNaN(t[1]) ? t[1] : infer(id)[1];
    }

    /** 1.16's depth and scale for a biome of the kind its name says (the vanilla biome of that kind), a forest-like biome otherwise. */
    static float[] infer(String id) {
        String n = id == null ? "" : id.substring(id.indexOf(':') + 1).toLowerCase(java.util.Locale.ROOT);
        if (n.contains("deep") && (n.contains("ocean") || n.contains("sea"))) return new float[] {-1.8F, 0.1F};
        if (n.contains("ocean") || n.contains("sea") || n.contains("lagoon")) return new float[] {-1.0F, 0.1F};
        if (n.contains("river") || n.contains("stream") || n.contains("creek")) return new float[] {-0.5F, 0.0F};
        if (n.contains("beach") || n.contains("shore") || n.contains("coast")) return new float[] {0.0F, 0.025F};
        if (n.contains("swamp") || n.contains("marsh") || n.contains("bog") || n.contains("bayou") || n.contains("wetland")) return new float[] {-0.2F, 0.1F};
        if (n.contains("plateau") || n.contains("mesa") || n.contains("tableland")) return new float[] {1.5F, 0.025F};
        if (n.contains("peak") || n.contains("mountain") || n.contains("alps") || n.contains("highland") || n.contains("cliff") || n.contains("crag"))
            return new float[] {1.0F, 0.5F};
        if (n.contains("hill") || n.contains("dune")) return new float[] {0.45F, 0.3F};
        if (n.contains("plain") || n.contains("field") || n.contains("meadow") || n.contains("prairie") || n.contains("steppe") || n.contains("desert")
                || n.contains("tundra") || n.contains("savanna") || n.contains("grassland") || n.contains("flat")) return new float[] {0.125F, 0.05F};
        return new float[] {0.1F, 0.2F};
    }
}
