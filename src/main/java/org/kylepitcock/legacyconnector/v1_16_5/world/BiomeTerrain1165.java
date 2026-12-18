package org.kylepitcock.legacyconnector.v1_16_5.world;

import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.biome.Biome;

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

    /** 1.16 {@code Biome.Builder.build()}: the biome, remembered with the depth and scale its builder was given. */
    public static Biome build(Biome.BiomeBuilder builder) {
        Biome biome = builder.build();
        float[] terrain = PENDING.get(builder);
        if (terrain != null) BUILT.put(biome, terrain.clone());
        Object surface = SETTINGS_SURFACE.get(biome.getGenerationSettings());
        if (surface != null) BUILT_SURFACE.put(biome, surface);
        return biome;
    }

    /** 1.16 {@code BiomeGenerationSettings.Builder.surfaceBuilder(surface)} (a {@code ConfiguredSurfaceBuilder1165}). */
    public static void surfaceBuilder(Object generationBuilder, Object surface) {
        PENDING_SURFACE.put(generationBuilder, surface);
    }

    /** {@code BiomeGenerationSettings.Builder.build()} (every legacy jar's, through the 1.19.2 stage): the settings keep the builder's surface. */
    public static void settingsBuilt(Object generationBuilder, Object settings) {
        Object surface = PENDING_SURFACE.get(generationBuilder);
        if (surface != null) SETTINGS_SURFACE.put(settings, surface);
    }

    /** The configured surface builder (a {@code ConfiguredSurfaceBuilder1165}) the biome {@code id} was built with in code, or null. */
    /** Whether any 1.16 biome brought its own surface builder. */
    public static boolean hasSurfaces() {
        return !SURFACE_BY_ID.isEmpty();
    }

    public static Object surface(String id) {
        return SURFACE_BY_ID.get(id);
    }

    /** A biome object registered under {@code id} (any registration path of the layer): its recorded terrain, if any, gets the id. */
    public static void named(ResourceLocation id, Object value) {
        if (!(value instanceof Biome biome)) return;
        float[] terrain = BUILT.get(biome);
        if (terrain != null) BY_ID.put(id.toString(), terrain);
        Object surface = BUILT_SURFACE.get(biome);
        if (surface != null) SURFACE_BY_ID.put(id.toString(), surface);
    }

    public static float depth(String id) {
        float[] t = BY_ID.get(id);
        return t != null && !Float.isNaN(t[0]) ? t[0] : infer(id)[0];
    }

    public static float scale(String id) {
        float[] t = BY_ID.get(id);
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
