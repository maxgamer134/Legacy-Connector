package org.kylebeep.legacyconnector.loader.resource;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The 1.21 {@code noise_settings} for one written for 1.16 or 1.17. 1.18 replaced the 1.16 noise configuration (3D noise sampling, a density gradient,
 * top and bottom slides, surface builders per biome) with a noise router of density functions and a surface rule per dimension. The land is 1.16's
 * block for block: the router reads the layer's own function, which runs 1.16's column code on the file's values. The surface of biomes written as
 * files and bedrock follow 1.16's patterns, not each block, so the converter counts the settings as an approximation
 * ({@code noise_settings_approximated}), not as a translation.
 *
 * <ul>
 *   <li>Terrain: {@code legacyconnector:noise_terrain_1165} (runtime {@code TerrainFunction1165}) with the file's sampling, slides, density factor and
 *       offset, random density offset, island noise and {@code amplified}, under 1.21's interpolation between noise cells and 1.16's
 *       {@code density / 200} squeeze (which 1.21's terrain adaption of structures expects). 1.17's settings differ in two points: the lowest cell
 *       ({@code min_y}) and a gradient of always 32 cells.</li>
 *   <li>Seeds: 1.16 seeded the noises with the seeds written in the dimension file (the generator's, the biome source's), not with the world's. With
 *       the dimension file in the same jar ({@link #applyAll}) they go into the functions; settings no dimension names take the world seed.</li>
 *   <li>Biomes: 1.16 blended the depth and scale of the 5x5 biomes around a column. They are read from the biomes' files; the function finds the
 *       biomes itself for checkerboard and 1.16 multi-noise sources, whose climate noises ({@code legacyconnector:climate_noise_1165}) become the
 *       router's (and a 1.21 multi-noise source with the same points).</li>
 *   <li>Surface: bedrock as 1.16 placed it from {@code bedrock_floor_position}/{@code bedrock_roof_position} (negative: none), and each biome's
 *       1.16 surface builder as the 1.21 surface rules vanilla keeps its pattern in ({@link SurfaceRules1165}: badlands bands, mountain stone,
 *       taiga podzol, swamp water, nether layers, ...) with the builder's configured blocks; without biome files, grass over dirt where the default
 *       block is stone.</li>
 *   <li>Biomes built in code: their depth and scale come from the mod's builder at run time ({@code BiomeTerrain1165}), inferred from the biome's
 *       name when the mod gave none.</li>
 *   <li>Structures: the biomes' 1.16 {@code starts} become 1.21 structure biome tags, limited to the structures the dimension's settings list;
 *       spacing is vanilla's (1.21 spaces per structure set, alike in every dimension; a dimension with other spacing is counted).</li>
 *   <li>Eroded badlands pillars and frozen ocean icebergs: the biome goes into the layer's surface extension tag ({@link #surfaceExtensions}).</li>
 *   <li>Lost: simplex surface noise for 1.21 surface rules (they read their own noises; the 1.16 builders get 1.16's, simplex or not),
 *       a mod's own surface builder code (its configured blocks, default pattern); 1.17's noise caves, noodle caves, aquifers and ore veins
 *       (1.16 had none).</li>
 * </ul>
 */
final class NoiseSettings1165 {
    private NoiseSettings1165() {}

    /** True for a 1.16/1.17 noise settings object: a noise configuration and no noise router. */
    static boolean isOld(JsonObject o) {
        if (o.has("noise_router") || !(o.get("noise") instanceof JsonObject noise)) return false;
        return noise.has("sampling") || noise.has("top_slide") || noise.has("bottom_slide") || noise.has("density_factor");
    }

    static JsonObject approximate(JsonObject old) {
        return approximate(old, null);
    }

    /** One biome as the 1.16 terrain saw it: depth, scale, climate point, surface materials (null: unknown). */
    record Biome(String id, float depth, float scale, boolean known, float[] climate, String builder, JsonObject top, JsonObject under,
            JsonObject underwater, List<String> starts) {}

    /**
     * What the dimension using the settings told: its biome source kind, biomes, checkerboard shift, climate noise functions (temperature, humidity,
     * altitude, weirdness; null: none) and the generator's seed (null: not given).
     */
    record Context(String source, int checkerShift, List<Biome> biomes, List<JsonObject> climate, Long seed) {}

    static JsonObject approximate(JsonObject old, Context ctx) {
        JsonObject noise = old.getAsJsonObject("noise");
        // 1.17's settings: they say whether there are aquifers (required there, unknown to 1.16). A 1.16 file may carry a min_y, which 1.16 did not
        // read; 1.17 took the height gradient over 32 cells whatever the height
        boolean is1171 = old.has("aquifers_enabled");
        int minY = is1171 ? floor16(intOf(noise, "min_y", 0)) : 0;
        int height = Math.max(16, floor16(intOf(noise, "height", 256)));
        int sizeH = clamp(intOf(noise, "size_horizontal", 1), 1, 4);
        int sizeV = clamp(intOf(noise, "size_vertical", 2), 1, 4);

        JsonObject out = new JsonObject();
        out.addProperty("sea_level", intOf(old, "sea_level", 63));
        out.addProperty("disable_mob_generation", old.has("disable_mob_generation") && old.get("disable_mob_generation").getAsBoolean());
        out.addProperty("aquifers_enabled", false);
        out.addProperty("ore_veins_enabled", false);
        out.addProperty("legacy_random_source", true);
        out.add("default_block", old.has("default_block") ? old.get("default_block") : block("minecraft:stone"));
        out.add("default_fluid", old.has("default_fluid") ? old.get("default_fluid") : block("minecraft:water"));
        JsonObject shape = new JsonObject();
        shape.addProperty("min_y", minY);
        shape.addProperty("height", height);
        shape.addProperty("size_horizontal", sizeH);
        shape.addProperty("size_vertical", sizeV);
        out.add("noise", shape);

        JsonObject router = new JsonObject();
        for (String k : new String[] {"barrier", "fluid_level_floodedness", "fluid_level_spread", "lava", "temperature", "vegetation", "continents",
                "erosion", "depth", "ridges", "vein_toggle", "vein_ridged", "vein_gap"}) {
            router.addProperty(k, 0.0);
        }
        if (ctx != null && ctx.climate() != null) {
            String[] fields = {"temperature", "vegetation", "continents", "ridges"};
            for (int i = 0; i < 4; i++) router.add(fields[i], flatCache(ctx.climate().get(i)));
        }
        // the plain height of the land without the 3D noise: where the surface roughly is
        router.add("initial_density_without_jaggedness", terrainFunction(noise, shape, is1171, ctx, false));
        JsonObject interpolated = new JsonObject();
        interpolated.addProperty("type", "minecraft:interpolated");
        interpolated.add("argument", terrainFunction(noise, shape, is1171, ctx, true));
        // 1.16 made d = clamp(density / 200, -1, 1), d / 2 - d^3 / 24 of it before structures added theirs: 1.21's squeeze
        JsonObject squeeze = new JsonObject();
        squeeze.addProperty("type", "minecraft:squeeze");
        squeeze.add("argument", mul(interpolated, 0.005));
        router.add("final_density", squeeze);
        out.add("noise_router", router);
        out.add("spawn_target", new JsonArray());
        out.add("surface_rule", surfaceRule(old, out.getAsJsonObject("default_block"), ctx));
        return out;
    }

    /** 1.16's terrain on the file's values (runtime {@code TerrainFunction1165}); {@code withNoise} false: without the 3D noise. */
    private static JsonObject terrainFunction(JsonObject noise, JsonObject shape, boolean is1171, Context ctx, boolean withNoise) {
        JsonObject f = new JsonObject();
        f.addProperty("type", "legacyconnector:noise_terrain_1165");
        if (ctx != null && ctx.seed() != null) f.addProperty("seed", ctx.seed());
        if (!withNoise) f.addProperty("noise", false);
        for (var e : shape.entrySet()) f.add(e.getKey(), e.getValue());
        if (is1171) f.addProperty("gradient_cells", 32);
        JsonObject sampling = noise.get("sampling") instanceof JsonObject s ? s : new JsonObject();
        JsonObject scales = new JsonObject();
        scales.addProperty("xz_scale", clampD(doubleOf(sampling, "xz_scale", 1.0), 0.001, 1000));
        scales.addProperty("y_scale", clampD(doubleOf(sampling, "y_scale", 1.0), 0.001, 1000));
        scales.addProperty("xz_factor", clampD(doubleOf(sampling, "xz_factor", 80.0), 0.001, 1000));
        scales.addProperty("y_factor", clampD(doubleOf(sampling, "y_factor", 160.0), 0.001, 1000));
        f.add("sampling", scales);
        f.add("top_slide", slide(noise.get("top_slide")));
        f.add("bottom_slide", slide(noise.get("bottom_slide")));
        f.addProperty("density_factor", doubleOf(noise, "density_factor", 1.0));
        f.addProperty("density_offset", doubleOf(noise, "density_offset", -0.46875));
        for (String k : new String[] {"simplex_surface_noise", "random_density_offset", "island_noise_override", "amplified"}) {
            if (noise.has(k)) f.addProperty(k, noise.get(k).getAsBoolean());
        }
        JsonObject terrain = new JsonObject();
        if (ctx != null) {
            terrain.addProperty("source", ctx.source());
            terrain.addProperty("checker_shift", ctx.checkerShift());
            JsonArray list = new JsonArray();
            for (Biome b : ctx.biomes()) {
                JsonObject e = new JsonObject();
                e.addProperty("biome", b.id());
                if (b.known()) {
                    // a biome built in code tells its depth and scale at run time (Terrain1165 reads them from BiomeTerrain1165)
                    e.addProperty("depth", b.depth());
                    e.addProperty("scale", b.scale());
                }
                if (b.climate() != null) {
                    String[] keys = {"temperature", "humidity", "altitude", "weirdness", "offset"};
                    for (int i = 0; i < 5; i++) e.addProperty(keys[i], b.climate()[i]);
                }
                list.add(e);
            }
            terrain.add("biomes", list);
            if (ctx.climate() != null) {
                JsonArray climate = new JsonArray();
                for (JsonObject n : ctx.climate()) {
                    JsonObject plain = n.deepCopy();
                    plain.remove("type");
                    climate.add(plain);
                }
                terrain.add("climate", climate);
            }
        }
        f.add("terrain", terrain);
        return f;
    }

    /** A 1.16 slide (towards {@code target} over {@code size} cells, {@code offset} cells from the edge); size 0: none. */
    private static JsonObject slide(JsonElement slideJson) {
        JsonObject s = slideJson instanceof JsonObject o ? o : new JsonObject();
        JsonObject out = new JsonObject();
        out.addProperty("target", intOf(s, "target", 0));
        out.addProperty("size", intOf(s, "size", 0));
        out.addProperty("offset", intOf(s, "offset", 0));
        return out;
    }

    /** The {@code index}th climate noise (temperature, humidity, altitude, weirdness) of a 1.16 multi-noise source: seeded with its seed plus the index. */
    private static JsonObject climateNoise(Long seed, int index, JsonObject parameters) {
        JsonObject o = new JsonObject();
        o.addProperty("type", "legacyconnector:climate_noise_1165");
        if (seed != null) o.addProperty("seed", seed);
        o.addProperty("add", index);
        o.add("noise", parameters);
        return o;
    }

    private static JsonObject flatCache(JsonElement argument) {
        JsonObject o = new JsonObject();
        o.addProperty("type", "minecraft:flat_cache");
        o.add("argument", argument);
        return o;
    }

    private static JsonObject surfaceRule(JsonObject old, JsonObject defaultBlock, Context ctx) {
        JsonArray rules = new JsonArray();
        int floor = intOf(old, "bedrock_floor_position", 0);
        int roof = intOf(old, "bedrock_roof_position", -10);
        builderRules(old, defaultBlock, ctx, floor, roof, rules);
        if (roof >= 0) {
            JsonObject gradient = verticalGradient("minecraft:bedrock_roof", anchor("below_top", roof + 5), anchor("below_top", roof));
            JsonObject not = new JsonObject();
            not.addProperty("type", "minecraft:not");
            not.add("invert", gradient);
            rules.add(condition(not, blockRule("minecraft:bedrock")));
        }
        if (floor >= 0) {
            rules.add(condition(verticalGradient("minecraft:bedrock_floor", anchor("above_bottom", floor), anchor("above_bottom", floor + 5)),
                    blockRule("minecraft:bedrock")));
        }
        boolean surfaces = false;
        if (ctx != null) {
            // biomes with the same builder and materials share one rule: the 1.16 builder's pattern (SurfaceRules1165)
            Map<String, JsonArray> groups = new LinkedHashMap<>();
            Map<String, Biome> materials = new LinkedHashMap<>();
            for (Biome b : ctx.biomes()) {
                if (b.top() == null) continue;
                String key = b.builder() + "|" + b.top() + "|" + b.under() + "|" + b.underwater();
                groups.computeIfAbsent(key, k -> new JsonArray());
                if (!groups.get(key).contains(new com.google.gson.JsonPrimitive(b.id()))) groups.get(key).add(b.id());
                materials.putIfAbsent(key, b);
            }
            int seaLevel = intOf(old, "sea_level", 63);
            for (var g : groups.entrySet()) {
                Biome b = materials.get(g.getKey());
                JsonObject rule = SurfaceRules1165.rule(b.builder(), b.top(), b.under(), b.underwater(), seaLevel);
                if (rule == null) continue;
                rules.add(condition(biomeIs(g.getValue()), rule));
                surfaces = true;
            }
        }
        if (!surfaces && defaultBlock != null && defaultBlock.has("Name") && "minecraft:stone".equals(defaultBlock.get("Name").getAsString())) {
            JsonObject onFloor = stoneDepth(0, false);
            JsonObject aboveWater = new JsonObject();
            aboveWater.addProperty("type", "minecraft:water");
            aboveWater.addProperty("offset", -1);
            aboveWater.addProperty("surface_depth_multiplier", 0);
            aboveWater.addProperty("add_stone_depth", false);
            rules.add(condition(onFloor, condition(aboveWater, blockRule("minecraft:grass_block"))));
            rules.add(condition(stoneDepth(0, true), blockRule("minecraft:dirt")));
        }
        JsonObject sequence = new JsonObject();
        sequence.addProperty("type", "minecraft:sequence");
        sequence.add("sequence", rules);
        return sequence;
    }

    /**
     * The game's 1.16 builders whose own code lays the ground, not the surface rule that keeps their pattern. The badlands builders stop after 15 blocks of
     * a column. A surface rule has no such end: it covered every floor of a layered dimension with terracotta, which a nether cave does not dig through.
     * The eroded one has no end either, but its pillars come from noises of its own, and a floor below the sea level gets only the plain thickness.
     */
    private static final java.util.Set<String> OWN_CODE = java.util.Set.of("minecraft:badlands", "minecraft:wooded_badlands", "minecraft:eroded_badlands");

    /** Whether the biome's ground is laid by one of them (and its pillars raised: {@code SurfaceExtensions1165Mixin} keeps the game from raising its own). */
    private static boolean ownCode(Biome b) {
        return b.top() != null && b.builder() != null && OWN_CODE.contains(b.builder());
    }

    /**
     * The biomes whose 1.16 surface builder runs at run time: with a mod's builder or one of {@link #OWN_CODE} in their file, or built in code (the builder their code gave
     * them, or the configured one their file names and their code registered). These come before the bedrock rules, since such a rule lays a whole
     * column with its bedrock; a column no builder laid falls through to bedrock and the patterns. Where the file does not tell the dimension's biomes
     * (a mod's own biome source, settings no dimension file names), the rule stands for every biome: 1.16 asked the biome of each column.
     */
    private static void builderRules(JsonObject old, JsonObject defaultBlock, Context ctx, int floor, int roof, JsonArray rules) {
        JsonObject bedrock = new JsonObject();
        JsonObject noise = old.getAsJsonObject("noise");
        int minY = old.has("aquifers_enabled") ? floor16(intOf(noise, "min_y", 0)) : 0;
        if (floor >= 0) bedrock.addProperty("floor", minY + floor);
        if (roof >= 0) bedrock.addProperty("roof", minY + Math.max(16, floor16(intOf(noise, "height", 256))) - 1 - roof);
        int seaLevel = intOf(old, "sea_level", 63);
        JsonArray code = new JsonArray();
        for (Biome b : ctx == null ? List.<Biome>of() : ctx.biomes()) {
            JsonArray id = new JsonArray();
            id.add(b.id());
            if (!b.known() || b.top() == null && !b.id().startsWith("minecraft:")) {
                if (!code.contains(id.get(0))) code.add(b.id());
            } else if (b.top() != null && b.builder() != null && (!b.builder().startsWith("minecraft:") || ownCode(b))) {
                JsonObject own = legacyRule(old, defaultBlock, seaLevel, ctx.seed());
                own.addProperty("builder", b.builder());
                own.add("top", b.top());
                own.add("under", b.under());
                own.add("underwater", b.underwater());
                if (!bedrock.isEmpty()) own.add("bedrock", bedrock);
                rules.add(condition(biomeIs(id), own));
            }
        }
        boolean any = ctx == null || ctx.source().equals("average");
        if (any || !code.isEmpty()) {
            JsonObject own = legacyRule(old, defaultBlock, seaLevel, ctx == null ? null : ctx.seed());
            if (!bedrock.isEmpty()) own.add("bedrock", bedrock);
            rules.add(any ? own : condition(biomeIs(code), own));
        }
    }

    /** 1.16 asked for the biome once per column, one block above the ground; the game's condition asks at the height of every block. */
    private static JsonObject biomeIs(JsonArray ids) {
        JsonObject is = new JsonObject();
        is.addProperty("type", "legacyconnector:column_biome_1165");
        is.add("biome_is", ids);
        return is;
    }

    /** The layer's rule that runs a 1.16 surface builder's code (runtime {@code LegacySurfaceRule1165}). */
    private static JsonObject legacyRule(JsonObject old, JsonObject defaultBlock, int seaLevel, Long seed) {
        JsonObject o = new JsonObject();
        o.addProperty("type", "legacyconnector:surface_builder_1165");
        o.add("default_block", defaultBlock != null ? defaultBlock : block("minecraft:stone"));
        o.add("default_fluid", old.get("default_fluid") instanceof JsonObject f ? state(f) : block("minecraft:water"));
        o.addProperty("sea_level", seaLevel);
        // 1.16's surface noise for the builders: simplex unless the settings turned it off (the nether's and the end's did)
        if (old.get("noise") instanceof JsonObject noise && noise.has("simplex_surface_noise") && !noise.get("simplex_surface_noise").getAsBoolean())
            o.addProperty("simplex_surface_noise", false);
        if (seed != null) o.addProperty("seed", seed);
        return o;
    }

    private static JsonObject aboveWater() {
        JsonObject o = new JsonObject();
        o.addProperty("type", "minecraft:water");
        o.addProperty("offset", -1);
        o.addProperty("surface_depth_multiplier", 0);
        o.addProperty("add_stone_depth", false);
        return o;
    }

    private static JsonObject sequence(JsonArray rules) {
        JsonObject o = new JsonObject();
        o.addProperty("type", "minecraft:sequence");
        o.add("sequence", rules);
        return o;
    }

    private static JsonObject stateRule(JsonObject state) {
        JsonObject o = new JsonObject();
        o.addProperty("type", "minecraft:block");
        o.add("result_state", state);
        return o;
    }

    private static JsonObject stoneDepth(int offset, boolean addSurfaceDepth) {
        JsonObject o = new JsonObject();
        o.addProperty("type", "minecraft:stone_depth");
        o.addProperty("offset", offset);
        o.addProperty("add_surface_depth", addSurfaceDepth);
        o.addProperty("secondary_depth_range", 0);
        o.addProperty("surface_type", "floor");
        return o;
    }

    private static JsonObject verticalGradient(String name, JsonObject trueAtAndBelow, JsonObject falseAtAndAbove) {
        JsonObject o = new JsonObject();
        o.addProperty("type", "minecraft:vertical_gradient");
        o.addProperty("random_name", name);
        o.add("true_at_and_below", trueAtAndBelow);
        o.add("false_at_and_above", falseAtAndAbove);
        return o;
    }

    private static JsonObject anchor(String kind, int value) {
        JsonObject o = new JsonObject();
        o.addProperty(kind, value);
        return o;
    }

    private static JsonObject condition(JsonObject ifTrue, JsonObject then) {
        JsonObject o = new JsonObject();
        o.addProperty("type", "minecraft:condition");
        o.add("if_true", ifTrue);
        o.add("then_run", then);
        return o;
    }

    private static JsonObject blockRule(String id) {
        JsonObject o = new JsonObject();
        o.addProperty("type", "minecraft:block");
        o.add("result_state", block(id));
        return o;
    }

    private static JsonObject block(String id) {
        JsonObject o = new JsonObject();
        o.addProperty("Name", id);
        return o;
    }

    private static JsonElement constant(double v) {
        JsonObject o = new JsonObject();
        o.addProperty("type", "minecraft:constant");
        o.addProperty("argument", clampD(v, -1000000, 1000000));
        return o;
    }

    private static JsonObject mul(JsonElement a, double factor) {
        return binary("minecraft:mul", a, constant(factor));
    }

    private static JsonObject binary(String type, JsonElement a, JsonElement b) {
        JsonObject o = new JsonObject();
        o.addProperty("type", type);
        o.add("argument1", a);
        o.add("argument2", b);
        return o;
    }

    private static int floor16(int v) {
        return Math.floorDiv(v, 16) * 16;
    }

    private static int clamp(int v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    private static double clampD(double v, double lo, double hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    private static int intOf(JsonObject o, String key, int fallback) {
        try {
            return o.has(key) ? o.get(key).getAsInt() : fallback;
        } catch (RuntimeException e) {
            return fallback;
        }
    }

    /** The number under {@code key}, or null. */
    private static Long longOf(JsonObject o, String key) {
        try {
            return o.has(key) ? o.get(key).getAsLong() : null;
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static double doubleOf(JsonObject o, String key, double fallback) {
        try {
            return o.has(key) ? o.get(key).getAsDouble() : fallback;
        } catch (RuntimeException e) {
            return fallback;
        }
    }

    // ---- the jar as a whole: the dimensions that use old settings tell which biomes the terrain blends ----

    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();

    /** 1.16's vanilla configured surface builders by name: builder type, top, under, underwater. */
    private static final Map<String, String[]> VANILLA_SURFACES = Map.ofEntries(
            Map.entry("badlands", new String[] {"badlands", "red_sand", "white_terracotta", "gravel"}),
            Map.entry("wooded_badlands", new String[] {"wooded_badlands", "red_sand", "white_terracotta", "gravel"}),
            Map.entry("eroded_badlands", new String[] {"eroded_badlands", "red_sand", "white_terracotta", "gravel"}),
            Map.entry("basalt_deltas", new String[] {"basalt_deltas", "blackstone", "basalt", "magma_block"}),
            Map.entry("crimson_forest", new String[] {"nether_forest", "crimson_nylium", "netherrack", "nether_wart_block"}),
            Map.entry("warped_forest", new String[] {"nether_forest", "warped_nylium", "netherrack", "warped_wart_block"}),
            Map.entry("soul_sand_valley", new String[] {"soul_sand_valley", "soul_sand", "soul_sand", "soul_sand"}),
            Map.entry("nether", new String[] {"nether", "netherrack", "netherrack", "netherrack"}),
            Map.entry("end", new String[] {"default", "end_stone", "end_stone", "end_stone"}),
            Map.entry("desert", new String[] {"default", "sand", "sand", "gravel"}),
            Map.entry("full_sand", new String[] {"default", "sand", "sand", "sand"}),
            Map.entry("ocean_sand", new String[] {"default", "grass_block", "dirt", "sand"}),
            Map.entry("mycelium", new String[] {"default", "mycelium", "dirt", "gravel"}),
            Map.entry("giant_tree_taiga", new String[] {"giant_tree_taiga", "grass_block", "dirt", "gravel"}),
            Map.entry("gravelly_mountain", new String[] {"gravelly_mountain", "grass_block", "dirt", "gravel"}),
            Map.entry("mountain", new String[] {"mountain", "grass_block", "dirt", "gravel"}),
            Map.entry("shattered_savanna", new String[] {"shattered_savanna", "grass_block", "dirt", "gravel"}),
            Map.entry("swamp", new String[] {"swamp", "grass_block", "dirt", "gravel"}),
            Map.entry("frozen_ocean", new String[] {"frozen_ocean", "grass_block", "dirt", "gravel"}),
            Map.entry("grass", new String[] {"default", "grass_block", "dirt", "gravel"}),
            Map.entry("ice_spikes", new String[] {"default", "snow_block", "dirt", "gravel"}),
            Map.entry("stone", new String[] {"default", "stone", "stone", "gravel"}),
            Map.entry("nope", new String[] {"nope", "stone", "stone", "gravel"}));

    /** Depth and scale of every 1.16 vanilla biome (a mod dimension may name them without shipping their files). */
    private static final Map<String, float[]> VANILLA_TERRAIN = Map.ofEntries(
            Map.entry("ocean", new float[] {-1.0F, 0.1F}), Map.entry("plains", new float[] {0.125F, 0.05F}),
            Map.entry("desert", new float[] {0.125F, 0.05F}), Map.entry("mountains", new float[] {1.0F, 0.5F}),
            Map.entry("forest", new float[] {0.1F, 0.2F}), Map.entry("taiga", new float[] {0.2F, 0.2F}),
            Map.entry("swamp", new float[] {-0.2F, 0.1F}), Map.entry("river", new float[] {-0.5F, 0.0F}),
            Map.entry("nether_wastes", new float[] {0.1F, 0.2F}), Map.entry("the_end", new float[] {0.1F, 0.2F}),
            Map.entry("frozen_ocean", new float[] {-1.0F, 0.1F}), Map.entry("frozen_river", new float[] {-0.5F, 0.0F}),
            Map.entry("snowy_tundra", new float[] {0.125F, 0.05F}), Map.entry("snowy_mountains", new float[] {0.45F, 0.3F}),
            Map.entry("mushroom_fields", new float[] {0.2F, 0.3F}), Map.entry("mushroom_field_shore", new float[] {0.0F, 0.025F}),
            Map.entry("beach", new float[] {0.0F, 0.025F}), Map.entry("desert_hills", new float[] {0.45F, 0.3F}),
            Map.entry("wooded_hills", new float[] {0.45F, 0.3F}), Map.entry("taiga_hills", new float[] {0.45F, 0.3F}),
            Map.entry("mountain_edge", new float[] {0.8F, 0.3F}), Map.entry("jungle", new float[] {0.1F, 0.2F}),
            Map.entry("jungle_hills", new float[] {0.45F, 0.3F}), Map.entry("jungle_edge", new float[] {0.1F, 0.2F}),
            Map.entry("deep_ocean", new float[] {-1.8F, 0.1F}), Map.entry("stone_shore", new float[] {0.1F, 0.8F}),
            Map.entry("snowy_beach", new float[] {0.0F, 0.025F}), Map.entry("birch_forest", new float[] {0.1F, 0.2F}),
            Map.entry("birch_forest_hills", new float[] {0.45F, 0.3F}), Map.entry("dark_forest", new float[] {0.1F, 0.2F}),
            Map.entry("snowy_taiga", new float[] {0.2F, 0.2F}), Map.entry("snowy_taiga_hills", new float[] {0.45F, 0.3F}),
            Map.entry("giant_tree_taiga", new float[] {0.2F, 0.2F}), Map.entry("giant_tree_taiga_hills", new float[] {0.45F, 0.3F}),
            Map.entry("wooded_mountains", new float[] {1.0F, 0.5F}), Map.entry("savanna", new float[] {0.125F, 0.05F}),
            Map.entry("savanna_plateau", new float[] {1.5F, 0.025F}), Map.entry("badlands", new float[] {0.1F, 0.2F}),
            Map.entry("wooded_badlands_plateau", new float[] {1.5F, 0.025F}), Map.entry("badlands_plateau", new float[] {1.5F, 0.025F}),
            Map.entry("small_end_islands", new float[] {0.1F, 0.2F}), Map.entry("end_midlands", new float[] {0.1F, 0.2F}),
            Map.entry("end_highlands", new float[] {0.1F, 0.2F}), Map.entry("end_barrens", new float[] {0.1F, 0.2F}),
            Map.entry("warm_ocean", new float[] {-1.0F, 0.1F}), Map.entry("lukewarm_ocean", new float[] {-1.0F, 0.1F}),
            Map.entry("cold_ocean", new float[] {-1.0F, 0.1F}), Map.entry("deep_warm_ocean", new float[] {-1.8F, 0.1F}),
            Map.entry("deep_lukewarm_ocean", new float[] {-1.8F, 0.1F}), Map.entry("deep_cold_ocean", new float[] {-1.8F, 0.1F}),
            Map.entry("deep_frozen_ocean", new float[] {-1.8F, 0.1F}), Map.entry("the_void", new float[] {0.1F, 0.2F}),
            Map.entry("sunflower_plains", new float[] {0.125F, 0.05F}), Map.entry("desert_lakes", new float[] {0.225F, 0.25F}),
            Map.entry("gravelly_mountains", new float[] {1.0F, 0.5F}), Map.entry("flower_forest", new float[] {0.1F, 0.4F}),
            Map.entry("taiga_mountains", new float[] {0.3F, 0.4F}), Map.entry("swamp_hills", new float[] {-0.1F, 0.3F}),
            Map.entry("ice_spikes", new float[] {0.425F, 0.45F}), Map.entry("modified_jungle", new float[] {0.2F, 0.4F}),
            Map.entry("modified_jungle_edge", new float[] {0.2F, 0.4F}), Map.entry("tall_birch_forest", new float[] {0.2F, 0.4F}),
            Map.entry("tall_birch_hills", new float[] {0.55F, 0.5F}), Map.entry("dark_forest_hills", new float[] {0.2F, 0.4F}),
            Map.entry("snowy_taiga_mountains", new float[] {0.3F, 0.4F}), Map.entry("giant_spruce_taiga", new float[] {0.2F, 0.2F}),
            Map.entry("giant_spruce_taiga_hills", new float[] {0.2F, 0.2F}), Map.entry("modified_gravelly_mountains", new float[] {1.0F, 0.5F}),
            Map.entry("shattered_savanna", new float[] {0.3625F, 1.225F}), Map.entry("shattered_savanna_plateau", new float[] {1.05F, 1.2125F}),
            Map.entry("eroded_badlands", new float[] {0.1F, 0.2F}), Map.entry("modified_wooded_badlands_plateau", new float[] {0.45F, 0.3F}),
            Map.entry("modified_badlands_plateau", new float[] {0.45F, 0.3F}), Map.entry("bamboo_jungle", new float[] {0.1F, 0.2F}),
            Map.entry("bamboo_jungle_hills", new float[] {0.45F, 0.3F}), Map.entry("soul_sand_valley", new float[] {0.1F, 0.2F}),
            Map.entry("crimson_forest", new float[] {0.1F, 0.2F}), Map.entry("warped_forest", new float[] {0.1F, 0.2F}),
            Map.entry("basalt_deltas", new float[] {0.1F, 0.2F}));

    /** 1.16's nether preset: biome, temperature, humidity, altitude, weirdness, offset. */
    private static final Object[][] NETHER_PRESET = {
            {"minecraft:nether_wastes", 0F, 0F, 0F, 0F, 0F}, {"minecraft:soul_sand_valley", 0F, -0.5F, 0F, 0F, 0F},
            {"minecraft:crimson_forest", 0.4F, 0F, 0F, 0F, 0F}, {"minecraft:warped_forest", 0F, 0.5F, 0F, 0F, 0.375F},
            {"minecraft:basalt_deltas", -0.5F, 0F, 0F, 0F, 0.175F}};

    /** 1.16 structure feature (the key of a settings' structure map) of a vanilla configured structure, and the 1.21 tag its biomes go in. */
    private static final Map<String, String[]> VANILLA_STARTS = Map.ofEntries(
            Map.entry("pillager_outpost", new String[] {"pillager_outpost", "pillager_outpost"}),
            Map.entry("mineshaft", new String[] {"mineshaft", "mineshaft"}), Map.entry("mineshaft_mesa", new String[] {"mineshaft", "mineshaft_mesa"}),
            Map.entry("mansion", new String[] {"mansion", "woodland_mansion"}), Map.entry("jungle_pyramid", new String[] {"jungle_pyramid", "jungle_temple"}),
            Map.entry("desert_pyramid", new String[] {"desert_pyramid", "desert_pyramid"}), Map.entry("igloo", new String[] {"igloo", "igloo"}),
            Map.entry("shipwreck", new String[] {"shipwreck", "shipwreck"}), Map.entry("shipwreck_beached", new String[] {"shipwreck", "shipwreck_beached"}),
            Map.entry("swamp_hut", new String[] {"swamp_hut", "swamp_hut"}), Map.entry("stronghold", new String[] {"stronghold", "stronghold"}),
            Map.entry("monument", new String[] {"monument", "ocean_monument"}),
            Map.entry("ocean_ruin_cold", new String[] {"ocean_ruin", "ocean_ruin_cold"}), Map.entry("ocean_ruin_warm", new String[] {"ocean_ruin", "ocean_ruin_warm"}),
            Map.entry("fortress", new String[] {"fortress", "nether_fortress"}), Map.entry("nether_fossil", new String[] {"nether_fossil", "nether_fossil"}),
            Map.entry("end_city", new String[] {"endcity", "end_city"}), Map.entry("buried_treasure", new String[] {"buried_treasure", "buried_treasure"}),
            Map.entry("bastion_remnant", new String[] {"bastion_remnant", "bastion_remnant"}),
            Map.entry("village_plains", new String[] {"village", "village_plains"}), Map.entry("village_desert", new String[] {"village", "village_desert"}),
            Map.entry("village_savanna", new String[] {"village", "village_savanna"}), Map.entry("village_snowy", new String[] {"village", "village_snowy"}),
            Map.entry("village_taiga", new String[] {"village", "village_taiga"}),
            Map.entry("ruined_portal", new String[] {"ruined_portal", "ruined_portal_standard"}),
            Map.entry("ruined_portal_desert", new String[] {"ruined_portal", "ruined_portal_desert"}),
            Map.entry("ruined_portal_jungle", new String[] {"ruined_portal", "ruined_portal_jungle"}),
            Map.entry("ruined_portal_swamp", new String[] {"ruined_portal", "ruined_portal_swamp"}),
            Map.entry("ruined_portal_mountain", new String[] {"ruined_portal", "ruined_portal_mountain"}),
            Map.entry("ruined_portal_ocean", new String[] {"ruined_portal", "ruined_portal_ocean"}),
            Map.entry("ruined_portal_nether", new String[] {"ruined_portal", "ruined_portal_nether"}));

    /** 1.16's vanilla structure spacing (spacing, separation, salt) by structure feature: 1.21's vanilla structure sets keep it. */
    private static final Map<String, int[]> VANILLA_SPACING = Map.ofEntries(
            Map.entry("village", new int[] {32, 8, 10387312}), Map.entry("desert_pyramid", new int[] {32, 8, 14357617}),
            Map.entry("igloo", new int[] {32, 8, 14357618}), Map.entry("jungle_pyramid", new int[] {32, 8, 14357619}),
            Map.entry("swamp_hut", new int[] {32, 8, 14357620}), Map.entry("pillager_outpost", new int[] {32, 8, 165745296}),
            Map.entry("monument", new int[] {32, 5, 10387313}), Map.entry("endcity", new int[] {20, 11, 10387313}),
            Map.entry("mansion", new int[] {80, 20, 10387319}), Map.entry("ruined_portal", new int[] {40, 15, 34222645}),
            Map.entry("shipwreck", new int[] {24, 4, 165745295}), Map.entry("ocean_ruin", new int[] {20, 8, 14357621}),
            Map.entry("bastion_remnant", new int[] {27, 4, 30084232}), Map.entry("fortress", new int[] {27, 4, 30084232}),
            Map.entry("nether_fossil", new int[] {2, 1, 14357921}), Map.entry("buried_treasure", new int[] {1, 0, 0}),
            Map.entry("mineshaft", new int[] {1, 0, 0}));

    /**
     * Converts the jar's 1.16 noise settings with what its dimensions say about them (biomes, their depth, scale and surfaces), rewrites 1.16
     * multi-noise biome sources to 1.21 ones on the same climate points and adds their climate noises. Settings written into the dimension file
     * itself are converted in place. Settings no dimension of the jar names are left to the per-file conversion (no biome data). Then the
     * biomes' 1.16 structure starts become 1.21 structure biome tags ({@link #structureStarts}).
     */
    static Map<String, byte[]> applyAll(Map<String, byte[]> entries, DataConverter1201.Stats stats) {
        Map<String, JsonObject> oldSettings = new LinkedHashMap<>();
        Map<String, JsonObject> biomeFiles = new LinkedHashMap<>();
        Map<String, JsonObject> dimensions = new LinkedHashMap<>();
        for (var e : entries.entrySet()) {
            String id = idOf(e.getKey(), "worldgen/noise_settings");
            String biome = idOf(e.getKey(), "worldgen/biome");
            String dim = idOf(e.getKey(), "dimension");
            if (id == null && biome == null && dim == null) continue;
            JsonObject o = parse(e.getValue());
            if (o == null) continue;
            if (id != null && isOld(o)) oldSettings.put(id, o);
            else if (biome != null && o.has("depth")) biomeFiles.put(biome, o);
            else if (dim != null) dimensions.put(e.getKey(), o);
        }
        if (biomeFiles.isEmpty() && oldSettings.isEmpty() && dimensions.values().stream().noneMatch(NoiseSettings1165::hasInlineOld)) return entries;
        Map<String, byte[]> out = new LinkedHashMap<>(entries);
        Map<String, Context> contexts = new LinkedHashMap<>();
        // the biomes whose builder lays their ground and raises their pillars itself
        java.util.Set<String> laid = new java.util.HashSet<>();
        // the structures each biome's dimensions allow (1.16 placed a structure where the settings listed it and the biome started it)
        Map<String, java.util.Set<String>> allowed = new LinkedHashMap<>();
        for (var d : dimensions.entrySet()) {
            JsonObject gen = d.getValue().get("generator") instanceof JsonObject g ? g : null;
            if (gen == null) continue;
            JsonObject source = gen.get("biome_source") instanceof JsonObject b ? b : new JsonObject();
            String dimId = idOf(d.getKey(), "dimension");
            // a mod's own generator that carries 1.16's structure settings itself (its placement grids, no noise settings), as a field of its own or as
            // its settings: the grids stand as well
            modGrids(gen);
            if (gen.get("settings") instanceof JsonObject own && !isOld(own) && own.get("structures") instanceof JsonObject) {
                JsonObject wrapper = new JsonObject();
                wrapper.add("structures", own);
                modGrids(wrapper);
            }
            if (gen.get("settings") instanceof JsonObject inline && isOld(inline)) {
                vanillaGrids(dimId, inline, out, stats);
                Context ctx = context(source, biomeFiles, entries, gen);
                gen.add("settings", approximate(inline, ctx));
                out.put(d.getKey(), GSON.toJson(d.getValue()).getBytes(StandardCharsets.UTF_8));
                allow(allowed, ctx, inline, stats);
                for (Biome b : ctx.biomes()) if (ownCode(b)) laid.add(b.id());
                count(ctx, stats);
                continue;
            }
            if (!(gen.get("settings") instanceof com.google.gson.JsonPrimitive p) || !p.isString()) continue;
            String settings = withNamespace(p.getAsString());
            if (oldSettings.get(settings) != null) vanillaGrids(dimId, oldSettings.get(settings), out, stats);
            if (!oldSettings.containsKey(settings)) continue;
            Context ctx = context(source, biomeFiles, entries, gen);
            allow(allowed, ctx, oldSettings.get(settings), stats);
            for (Biome b : ctx.biomes()) if (ownCode(b)) laid.add(b.id());
            Context first = contexts.putIfAbsent(settings, ctx);
            if (first != null && !sameLand(first, ctx)) {
                // a second dimension on the same settings with another seed or other biomes: its land is its own, so are its settings
                String[] own = dimId.split(":", 2);
                String copy = own[0] + ":legacy_1165/" + own[1];
                oldSettings.put(copy, oldSettings.get(settings));
                contexts.put(copy, ctx);
                gen.addProperty("settings", copy);
            }
            out.put(d.getKey(), GSON.toJson(d.getValue()).getBytes(StandardCharsets.UTF_8));
        }
        for (var c : contexts.entrySet()) {
            String[] parts = c.getKey().split(":", 2);
            String path = "data/" + parts[0] + "/worldgen/noise_settings/" + parts[1] + ".json";
            out.put(path, GSON.toJson(approximate(oldSettings.get(c.getKey()), c.getValue())).getBytes(StandardCharsets.UTF_8));
            count(c.getValue(), stats);
        }
        structureStarts(biomeFiles, allowed, out, stats);
        modStructureSets(biomeFiles, out, stats);
        surfaceExtensions(biomeFiles, entries, laid, out, stats);
        return out;
    }

    /** Whether two dimensions' settings come out alike: the same seeds, biome source and biomes. */
    private static boolean sameLand(Context a, Context b) {
        return java.util.Objects.equals(a.seed(), b.seed()) && a.source().equals(b.source()) && a.checkerShift() == b.checkerShift()
                && java.util.Objects.equals(a.climate(), b.climate())
                && a.biomes().stream().map(k -> k.id() + java.util.Arrays.toString(k.climate())).toList()
                        .equals(b.biomes().stream().map(k -> k.id() + java.util.Arrays.toString(k.climate())).toList());
    }

    /**
     * 1.16's eroded badlands and frozen ocean surface builders also raised terracotta pillars and packed ice icebergs; 1.21 runs that code (the
     * surface system's two extensions) for the vanilla biomes and for the biomes in the layer's tags {@code legacyconnector:surface_1165/...}
     * (runtime {@code SurfaceExtensions1165}). Each biome file with one of those builders goes into its tag, except one whose builder runs
     * itself ({@code laid}).
     */
    private static void surfaceExtensions(Map<String, JsonObject> biomeFiles, Map<String, byte[]> entries, java.util.Set<String> laid,
            Map<String, byte[]> out, DataConverter1201.Stats stats) {
        Map<String, java.util.TreeSet<String>> tags = new java.util.TreeMap<>();
        for (String id : biomeFiles.keySet()) {
            String builder = biome(id, null, biomeFiles, entries).builder();
            String tag = switch (builder == null ? "" : builder) {
                case "minecraft:eroded_badlands" -> "eroded_badlands";
                case "minecraft:frozen_ocean" -> "frozen_ocean";
                default -> null;
            };
            if (tag == null || laid.contains(id)) continue;
            tags.computeIfAbsent(tag, k -> new java.util.TreeSet<>()).add(id);
            stats.add("surface_extension_tagged");
        }
        for (var t : tags.entrySet()) {
            String path = "data/legacyconnector/tags/worldgen/biome/surface_1165/" + t.getKey() + ".json";
            JsonObject tag = parse(out.get(path));
            if (tag == null) {
                tag = new JsonObject();
                tag.addProperty("replace", false);
                tag.add("values", new JsonArray());
            }
            JsonArray values = tag.get("values") instanceof JsonArray v ? v : new JsonArray();
            for (String id : t.getValue()) {
                JsonObject v = new JsonObject();
                v.addProperty("id", id);
                v.addProperty("required", false);
                if (!values.contains(v)) values.add(v);
            }
            tag.add("values", values);
            out.put(path, GSON.toJson(tag).getBytes(StandardCharsets.UTF_8));
        }
    }

    private static boolean hasInlineOld(JsonObject dimension) {
        return dimension.get("generator") instanceof JsonObject g && g.get("settings") instanceof JsonObject s && isOld(s);
    }

    private static void count(Context ctx, DataConverter1201.Stats stats) {
        stats.add("noise_settings_approximated");
        if (ctx.biomes().size() > 1) stats.add("noise_settings_biome_terrain");
        if (ctx.biomes().stream().anyMatch(b -> !b.known())) stats.add("noise_settings_biome_terrain_from_code");
    }

    /**
     * The structures a dimension's settings list, for each biome of the dimension (intersected when a biome is in several). A vanilla structure
     * whose 1.16 spacing differs from vanilla's keeps it in that dimension ({@link #vanillaGrids}).
     */
    private static void allow(Map<String, java.util.Set<String>> allowed, Context ctx, JsonObject settings, DataConverter1201.Stats stats) {
        modGrids(settings);
        if ("average".equals(ctx.source())) return;   // the dimension's biomes are not known
        java.util.Set<String> names = new java.util.HashSet<>();
        if (settings.get("structures") instanceof JsonObject structures) {
            if (structures.has("stronghold")) names.add("stronghold");
            if (structures.get("structures") instanceof JsonObject map) {
                for (var e : map.entrySet()) {
                    String name = e.getKey().substring(e.getKey().indexOf(':') + 1);
                    names.add(name);
                }
            }
        }
        names.add("mineshaft");   // 1.16 placed mineshafts by chance in every dimension whose biomes started them
        for (Biome b : ctx.biomes()) {
            java.util.Set<String> had = allowed.get(b.id());
            if (had == null) allowed.put(b.id(), new java.util.HashSet<>(names));
            else had.retainAll(names);
        }
    }

    /** Where a dimension's own grids for vanilla structures go: {@code data/<namespace>/<this>/<path>.json} of the dimension's id. */
    public static final String VANILLA_GRIDS_FOLDER = "legacyconnector/structure_spacing_1165";

    /**
     * 1.16 spaced each structure by the grid of the dimension's settings; 1.21 spaces a vanilla structure set alike in every dimension. The grids
     * a dimension's settings give vanilla structures that differ from 1.16's own (spacing, separation and salt; the stronghold rings' distance,
     * spread and count) are written beside the dimension, keyed by the 1.16 structure feature; the runtime gives that dimension's structure state
     * those grids (StructureSpacing1165). A grid equal to 1.16's own keeps 1.21's, as the overworld does. The grids it gives mods' structures are
     * written too: a mod structure's one set takes one grid (registered in code, or the first dimension's, {@link #modStructureSets}), and a dimension
     * whose settings space it otherwise gets its own copy of the set at runtime (one equal to the set's changes nothing).
     */
    private static void vanillaGrids(String dimId, JsonObject settings, Map<String, byte[]> out, DataConverter1201.Stats stats) {
        if (dimId == null || !(settings.get("structures") instanceof JsonObject structures)) return;
        JsonObject grids = new JsonObject();
        if (structures.get("stronghold") instanceof JsonObject sh && (intOf(sh, "distance", 32) != 32 || intOf(sh, "spread", 3) != 3
                || intOf(sh, "count", 128) != 128)) {
            grids.add("minecraft:stronghold", sh.deepCopy());
        }
        if (structures.get("structures") instanceof JsonObject map) {
            for (var e : map.entrySet()) {
                String id = withNamespace(e.getKey());
                if (!(e.getValue() instanceof JsonObject sp)) continue;
                if (!id.startsWith("minecraft:")) {
                    if (sp.has("spacing")) grids.add(id, sp.deepCopy());
                    continue;
                }
                int[] vanilla = VANILLA_SPACING.get(id.substring(10));
                if (vanilla == null) continue;
                if (intOf(sp, "spacing", vanilla[0]) != vanilla[0] || intOf(sp, "separation", vanilla[1]) != vanilla[1]
                        || intOf(sp, "salt", vanilla[2]) != vanilla[2]) {
                    grids.add(id, sp.deepCopy());
                }
            }
        }
        if (grids.size() == 0) return;
        String[] parts = dimId.split(":", 2);
        out.put("data/" + parts[0] + "/" + VANILLA_GRIDS_FOLDER + "/" + parts[1] + ".json", GSON.toJson(grids).getBytes(StandardCharsets.UTF_8));
        stats.add("structure_spacing_per_dimension");
    }

    /** The placement grids a dimension's settings give mods' structures, by structure id (the first dimension's grid for a structure in several). */
    private static final ThreadLocal<Map<String, JsonObject>> MOD_GRIDS = ThreadLocal.withInitial(java.util.LinkedHashMap::new);

    private static void modGrids(JsonObject settings) {
        if (!(settings.get("structures") instanceof JsonObject structures) || !(structures.get("structures") instanceof JsonObject map)) return;
        for (var e : map.entrySet()) {
            String id = withNamespace(e.getKey());
            if (!id.startsWith("minecraft:") && e.getValue() instanceof JsonObject grid && grid.has("spacing")) MOD_GRIDS.get().putIfAbsent(id, grid);
        }
    }

    /**
     * A mod structure whose placement grid a dimension's settings give (1.16's {@code structures} map, keyed by the structure feature) and that
     * biomes start under the same id (the configured structure, registered in code under the feature's name): a structure set with that grid, a
     * random spread as the layer makes from a grid registered in code. 1.21 spaces a structure set alike in every dimension; the structure's biomes
     * keep it to the mod's dimensions. A structure set the layer makes from a grid registered in code has the same path and stands for the same
     * structure.
     */
    private static void modStructureSets(Map<String, JsonObject> biomeFiles, Map<String, byte[]> out, DataConverter1201.Stats stats) {
        Map<String, JsonObject> grids = MOD_GRIDS.get();
        try {
            if (grids.isEmpty()) return;
            java.util.Set<String> started = new java.util.HashSet<>();
            for (JsonObject b : biomeFiles.values()) {
                if (b.get("starts") instanceof JsonArray a) for (JsonElement e : a) if (e.isJsonPrimitive()) started.add(withNamespace(e.getAsString()));
            }
            for (var g : grids.entrySet()) {
                if (!started.contains(g.getKey())) continue;
                String[] id = g.getKey().split(":", 2);
                String path = "data/" + id[0] + "/worldgen/structure_set/" + id[1] + ".json";
                if (out.containsKey(path)) continue;
                JsonObject set = new JsonObject();
                JsonArray structures = new JsonArray();
                JsonObject entry = new JsonObject();
                entry.addProperty("structure", g.getKey());
                entry.addProperty("weight", 1);
                structures.add(entry);
                set.add("structures", structures);
                JsonObject placement = new JsonObject();
                placement.addProperty("type", "minecraft:random_spread");
                int spacing = Math.max(1, intOf(g.getValue(), "spacing", 1));
                placement.addProperty("spacing", spacing);
                placement.addProperty("separation", Math.max(0, Math.min(intOf(g.getValue(), "separation", 0), spacing - 1)));
                placement.addProperty("salt", intOf(g.getValue(), "salt", 0));
                set.add("placement", placement);
                out.put(path, GSON.toJson(set).getBytes(StandardCharsets.UTF_8));
                stats.add("structure_sets_from_dimension_grid");
            }
        } finally {
            grids.clear();
        }
    }

    /**
     * 1.16 biomes listed the configured structures that could start in them ({@code starts}); 1.21 structures list their biomes through a tag
     * instead. Each vanilla start of a biome file becomes the biome's entry in that structure's {@code has_structure} tag, unless a dimension the
     * biome generates in does not list the structure. A mod's configured structure (registered in code, placed by the layer's structure set) gets
     * the biomes that start it in {@code <mod>:has_structure/<name>}, which the layer's structure reads beside the biomes mods add it to while
     * biomes load; its dimensions are not checked here: a mod adds its own structures to a dimension's settings in code (at world load), and the
     * biomes already keep it to the mod's dimensions.
     */
    private static void structureStarts(Map<String, JsonObject> biomeFiles, Map<String, java.util.Set<String>> allowed, Map<String, byte[]> out,
            DataConverter1201.Stats stats) {
        Map<String, JsonArray> tags = new java.util.TreeMap<>();
        for (var b : biomeFiles.entrySet()) {
            if (!(b.getValue().get("starts") instanceof JsonArray starts)) continue;
            java.util.Set<String> allow = allowed.get(b.getKey());
            // a jar's copy of a vanilla biome: vanilla's structures have vanilla's biome already, a mod's get the biome by its 1.21.1 name
            boolean vanillaBiome = b.getKey().startsWith("minecraft:");
            String biome = VanillaBiomes.current(b.getKey());
            if (biome == null) continue;
            for (JsonElement s : starts) {
                if (!s.isJsonPrimitive()) continue;
                String id = withNamespace(s.getAsString());
                if (!id.startsWith("minecraft:")) {
                    // a mod's structure: registered in code, placed by the layer's structure set in the biomes of this tag
                    // not required: a biome left out at load (a part 1.21.1 cannot read) must not void the others
                    JsonArray values = tags.computeIfAbsent(id, k -> new JsonArray());
                    JsonObject optional = new JsonObject();
                    optional.addProperty("id", biome);
                    optional.addProperty("required", false);
                    if (!values.contains(optional)) values.add(optional);
                    stats.add("structure_starts_tagged_mod");
                    continue;
                }
                if (vanillaBiome) continue;
                String[] vanilla = VANILLA_STARTS.get(id.substring(10));
                if (vanilla == null || allow != null && !allow.contains(vanilla[0])) continue;
                JsonArray values = tags.computeIfAbsent("minecraft:" + vanilla[1], k -> new JsonArray());
                if (!values.contains(new com.google.gson.JsonPrimitive(b.getKey()))) values.add(b.getKey());
                stats.add("structure_starts_tagged");
            }
        }
        for (var t : tags.entrySet()) {
            String[] key = t.getKey().split(":", 2);
            String path = "data/" + key[0] + "/tags/worldgen/biome/has_structure/" + key[1] + ".json";
            JsonObject tag = parse(out.get(path));
            if (tag == null) {
                tag = new JsonObject();
                tag.addProperty("replace", false);
                tag.add("values", new JsonArray());
            }
            JsonArray values = tag.get("values") instanceof JsonArray v ? v : new JsonArray();
            for (JsonElement e : t.getValue()) if (!values.contains(e)) values.add(e);
            tag.add("values", values);
            out.put(path, GSON.toJson(tag).getBytes(StandardCharsets.UTF_8));
        }
    }

    private static Context context(JsonObject source, Map<String, JsonObject> biomeFiles, Map<String, byte[]> entries, JsonObject generator) {
        String type = source.has("type") ? withNamespace(source.get("type").getAsString()) : "";
        List<Biome> biomes = new ArrayList<>();
        Long seed = longOf(generator, "seed");
        if (type.equals("minecraft:fixed") && source.has("biome")) {
            biomes.add(biome(source.get("biome").getAsString(), null, biomeFiles, entries));
            return new Context("fixed", 0, biomes, null, seed);
        }
        if (type.equals("minecraft:checkerboard") && source.get("biomes") instanceof JsonArray list) {
            for (JsonElement b : list) biomes.add(biome(b.getAsString(), null, biomeFiles, entries));
            return new Context("checkerboard", intOf(source, "scale", 2) + 2, biomes, null, seed);
        }
        boolean nether = source.has("preset") && withNamespace(source.get("preset").getAsString()).equals("minecraft:nether");
        if (nether || (source.get("biomes") instanceof JsonArray points && points.size() > 0 && points.get(0) instanceof JsonObject first
                && first.get("parameters") instanceof JsonObject params && params.has("altitude"))) {
            if (nether) {
                for (Object[] p : NETHER_PRESET) {
                    biomes.add(biome((String) p[0], new float[] {(float) p[1], (float) p[2], (float) p[3], (float) p[4], (float) p[5]}, biomeFiles,
                            entries));
                }
            } else {
                for (JsonElement el : source.getAsJsonArray("biomes")) {
                    if (!(el instanceof JsonObject point) || !(point.get("parameters") instanceof JsonObject p)) continue;
                    float[] climate = {(float) doubleOf(p, "temperature", 0), (float) doubleOf(p, "humidity", 0), (float) doubleOf(p, "altitude", 0),
                            (float) doubleOf(p, "weirdness", 0), (float) doubleOf(p, "offset", 0)};
                    biomes.add(biome(point.get("biome").getAsString(), climate, biomeFiles, entries));
                }
            }
            // the climate noises (1.16 defaults: first octave -7, amplitudes 1, 1), which the router and the terrain both read
            Long sourceSeed = longOf(source, "seed");
            String[] keys = {"temperature", "humidity", "altitude", "weirdness"};
            List<JsonObject> climate = new ArrayList<>();
            for (int i = 0; i < 4; i++) {
                JsonObject params = !nether && source.get(keys[i] + "_noise") instanceof JsonObject n ? n.deepCopy() : null;
                if (params == null) {
                    params = new JsonObject();
                    params.addProperty("firstOctave", -7);
                    JsonArray amplitudes = new JsonArray();
                    amplitudes.add(1.0);
                    amplitudes.add(1.0);
                    params.add("amplitudes", amplitudes);
                }
                climate.add(climateNoise(sourceSeed, i, params));
            }
            // the 1.21 multi-noise source on the same points: humidity reads vegetation, altitude continentalness (the router's mapping)
            JsonObject modern = new JsonObject();
            modern.addProperty("type", "minecraft:multi_noise");
            if (nether) {
                modern.addProperty("preset", "minecraft:nether");
            } else {
                JsonArray list = new JsonArray();
                for (Biome b : biomes) {
                    JsonObject entry = new JsonObject();
                    entry.addProperty("biome", b.id());
                    JsonObject p = new JsonObject();
                    p.addProperty("temperature", clampD(b.climate()[0], -2, 2));
                    p.addProperty("humidity", clampD(b.climate()[1], -2, 2));
                    p.addProperty("continentalness", clampD(b.climate()[2], -2, 2));
                    p.addProperty("erosion", 0.0);
                    p.addProperty("weirdness", clampD(b.climate()[3], -2, 2));
                    p.addProperty("depth", 0.0);
                    p.addProperty("offset", clampD(Math.abs(b.climate()[4]), 0, 1));
                    entry.add("parameters", p);
                    list.add(entry);
                }
                modern.add("biomes", list);
            }
            generator.add("biome_source", modern);
            return new Context("multi_noise", 0, biomes, climate, seed);
        }
        // another source (a mod's, or one 1.21 lost): the average of the jar's own biomes
        for (String id : biomeFiles.keySet()) biomes.add(biome(id, null, biomeFiles, entries));
        return new Context("average", 0, biomes, null, seed);
    }

    private static Biome biome(String name, float[] climate, Map<String, JsonObject> biomeFiles, Map<String, byte[]> entries) {
        String id = withNamespace(name);
        JsonObject file = biomeFiles.get(id);
        if (file == null) {
            float[] t = id.startsWith("minecraft:") ? VANILLA_TERRAIN.get(id.substring(10)) : null;
            // a biome the jar does not ship: vanilla's 1.16 values, or (a biome built in code) its own at run time (Terrain1165); no surface rule
            // names it (it may not exist)
            return t != null ? new Biome(id, t[0], t[1], true, climate, null, null, null, null, List.of())
                    : new Biome(id, 0.1F, 0.2F, false, climate, null, null, null, null, List.of());
        }
        float depth = (float) doubleOf(file, "depth", 0.1);
        float scale = (float) doubleOf(file, "scale", 0.2);
        JsonObject config = null;
        String builder = "minecraft:default";
        JsonElement sb = file.get("surface_builder");
        if (sb instanceof JsonObject inline) {
            config = inline.get("config") instanceof JsonObject c ? c : null;
            if (inline.has("type")) builder = withNamespace(inline.get("type").getAsString());
        } else if (sb != null && sb.isJsonPrimitive()) {
            String sbId = withNamespace(sb.getAsString());
            String[] parts = sbId.split(":", 2);
            JsonObject configured = parse(entries.get("data/" + parts[0] + "/worldgen/configured_surface_builder/" + parts[1] + ".json"));
            if (configured != null && configured.get("config") instanceof JsonObject c) {
                config = c;
                if (configured.has("type")) builder = withNamespace(configured.get("type").getAsString());
            } else if (parts[0].equals("minecraft")) {
                String[] m = VANILLA_SURFACES.getOrDefault(parts[1], new String[] {"default", "grass_block", "dirt", "gravel"});
                builder = "minecraft:" + m[0];
                config = new JsonObject();
                config.add("top_material", block("minecraft:" + m[1]));
                config.add("under_material", block("minecraft:" + m[2]));
                config.add("underwater_material", block("minecraft:" + m[3]));
            }
        }
        JsonObject top = config != null && config.get("top_material") instanceof JsonObject a ? state(a) : null;
        JsonObject under = config != null && config.get("under_material") instanceof JsonObject b ? state(b) : null;
        JsonObject underwater = config != null && config.get("underwater_material") instanceof JsonObject c ? state(c) : null;
        if (top == null || under == null) {
            top = null;
            under = null;
            underwater = null;
        } else if (underwater == null) {
            underwater = under;
        }
        List<String> starts = new ArrayList<>();
        if (file.get("starts") instanceof JsonArray a) for (JsonElement e : a) if (e.isJsonPrimitive()) starts.add(e.getAsString());
        return new Biome(id, depth, scale, true, climate, builder, top, under, underwater, starts);
    }

    /** A block state as 1.21 reads it (1.16 wrote the same shape: Name, Properties). */
    private static JsonObject state(JsonObject s) {
        JsonObject o = new JsonObject();
        o.add("Name", s.get("Name"));
        if (s.get("Properties") instanceof JsonObject p && p.size() > 0) o.add("Properties", p);
        return o;
    }

    /** {@code ns:path} of {@code data/ns/<dir>/path.json}, or null. */
    private static String idOf(String path, String dir) {
        if (!path.startsWith("data/") || !path.endsWith(".json")) return null;
        int slash = path.indexOf('/', 5);
        if (slash < 0) return null;
        String rest = path.substring(slash + 1);
        if (!rest.startsWith(dir + "/")) return null;
        return path.substring(5, slash) + ":" + rest.substring(dir.length() + 1, rest.length() - 5);
    }

    private static String withNamespace(String id) {
        return id.indexOf(':') < 0 ? "minecraft:" + id : id;
    }

    private static JsonObject parse(byte[] data) {
        if (data == null) return null;
        try {
            JsonElement e = JsonParser.parseString(new String(data, StandardCharsets.UTF_8));
            return e.isJsonObject() ? e.getAsJsonObject() : null;
        } catch (RuntimeException ex) {
            return null;
        }
    }
}
