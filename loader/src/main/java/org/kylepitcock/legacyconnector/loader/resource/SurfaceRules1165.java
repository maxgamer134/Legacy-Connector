package org.kylepitcock.legacyconnector.loader.resource;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

/**
 * The patterns of 1.16's surface builders as 1.21 surface rules, for the noise settings {@link NoiseSettings1165} approximates. 1.18 replaced the
 * surface builders with a surface rule per dimension; vanilla's own rules kept each pattern under the new biome names (windswept hills stone,
 * old growth taiga podzol, badlands bands, swamp water, the nether's soul sand and gravel layers, ...). This rebuilds the rule of each 1.16 builder
 * type from those, with the materials of the biome's 1.16 configuration where 1.16 took them from it, and heights relative to the dimension's sea
 * level. Builders the rules cannot express: eroded badlands pillars and frozen ocean icebergs (1.21 hard codes both to the vanilla biomes); a mod's own
 * builder type gets the default pattern with its configured materials.
 */
final class SurfaceRules1165 {
    private SurfaceRules1165() {}

    /** The rule of one 1.16 builder type for a biome group: null when the builder places nothing (nope). */
    static JsonObject rule(String type, JsonObject top, JsonObject under, JsonObject underwater, int seaLevel) {
        String t = type == null ? "minecraft:default" : type;
        return switch (t) {
            case "minecraft:nope" -> null;
            case "minecraft:mountain" -> seq(ifTrue(surfaceAbove(1.0), plain(state("stone"), state("stone"), state("gravel"))),
                    plain(top, under, underwater));
            case "minecraft:shattered_savanna" -> seq(ifTrue(surfaceAbove(1.75), plain(state("stone"), state("stone"), state("gravel"))),
                    ifTrue(surfaceAbove(-0.5), plain(state("coarse_dirt"), state("dirt"), state("gravel"))), plain(top, under, underwater));
            case "minecraft:gravelly_mountain" -> {
                JsonObject gravel = plain(state("gravel"), state("gravel"), state("gravel"));
                yield seq(ifTrue(surfaceAbove(2.0), gravel), ifTrue(surfaceAbove(1.0), plain(state("stone"), state("stone"), state("gravel"))),
                        ifTrue(surfaceAbove(-1.0), plain(top, under, underwater)), gravel);
            }
            case "minecraft:giant_tree_taiga" -> seq(ifTrue(surfaceAbove(1.75), plain(state("coarse_dirt"), state("dirt"), state("gravel"))),
                    ifTrue(surfaceAbove(-0.95), plain(state("podzol"), state("dirt"), state("gravel"))), plain(top, under, underwater));
            case "minecraft:swamp" -> seq(ifTrue(ON_FLOOR(), ifTrue(yBlock(seaLevel - 1, 0), ifTrue(not(yBlock(seaLevel, 0)),
                    ifTrue(noise("minecraft:surface_swamp", 0.0, Double.MAX_VALUE), state("water"))))), plain(top, under, underwater));
            case "minecraft:badlands", "minecraft:wooded_badlands", "minecraft:eroded_badlands" ->
                    badlands(t.equals("minecraft:wooded_badlands"), top, under, underwater, seaLevel);
            case "minecraft:frozen_ocean" -> seq(ifTrue(ON_FLOOR(), ifTrue(water(-1, 0, false), ifTrue(HOLE(),
                    seq(ifTrue(water(0, 0, false), state("air")), ifTrue(TEMPERATURE(), state("ice")), state("water"))))), plain(top, under, underwater));
            case "minecraft:nether" -> nether(seaLevel);
            case "minecraft:nether_forest" -> netherForest(top, underwater, seaLevel);
            case "minecraft:soul_sand_valley" -> valley(state("soul_sand"), state("soul_soil"), seaLevel);
            case "minecraft:basalt_deltas" -> valley(state("basalt"), state("blackstone"), seaLevel);
            default -> plain(top, under, underwater);
        };
    }

    /**
     * 1.16's default builder: the top block where the floor is at or above the water, the under block down to the surface depth, the underwater block
     * on floors under water; sand and red sand get sandstone below them, as 1.16 did.
     */
    static JsonObject plain(JsonObject top, JsonObject under, JsonObject underwater) {
        JsonArray floor = new JsonArray();
        floor.add(ifTrue(water(-1, 0, false), sandAware(top)));
        floor.add(ifTrue(water(-6, -1, true), sandAware(under)));
        floor.add(underwater);
        JsonArray all = new JsonArray();
        all.add(ifTrue(ON_FLOOR(), seq(floor)));
        all.add(ifTrue(water(-6, -1, true), ifTrue(UNDER_FLOOR(), sandAware(under))));
        String sandstone = sandstoneOf(under);
        if (sandstone != null) all.add(ifTrue(DEEP_UNDER_FLOOR(), state(sandstone)));
        return seq(all);
    }

    private static JsonObject badlands(boolean wooded, JsonObject top, JsonObject under, JsonObject underwater, int sea) {
        int shift = sea - 63;
        JsonObject band1 = noise("minecraft:surface", -0.909, -0.5454);
        JsonObject band2 = noise("minecraft:surface", -0.1818, 0.1818);
        JsonObject band3 = noise("minecraft:surface", 0.5454, 0.909);
        JsonArray onFloor = new JsonArray();
        if (wooded) {
            onFloor.add(ifTrue(yBlock(97 + shift, 2), seq(ifTrue(band1, state("coarse_dirt")), ifTrue(band2, state("coarse_dirt")),
                    ifTrue(band3, state("coarse_dirt")), seq(ifTrue(water(0, 0, false), state("grass_block")), state("dirt")))));
        }
        onFloor.add(ifTrue(yBlock(256 + shift, 0), state("orange_terracotta")));
        onFloor.add(ifTrue(yStart(74 + shift, 1), seq(ifTrue(band1, state("terracotta")), ifTrue(band2, state("terracotta")),
                ifTrue(band3, state("terracotta")), BANDLANDS())));
        onFloor.add(ifTrue(water(-1, 0, false), seq(ifTrue(ON_CEILING(), state(sandstoneOrSelf(top))), top)));
        onFloor.add(ifTrue(not(HOLE()), state("orange_terracotta")));
        onFloor.add(ifTrue(water(-6, -1, true), under));
        onFloor.add(seq(ifTrue(ON_CEILING(), state("stone")), underwater));
        return seq(ifTrue(ON_FLOOR(), seq(onFloor)),
                ifTrue(yStart(63 + shift, -1), seq(ifTrue(yBlock(63 + shift, 0), ifTrue(not(yStart(74 + shift, 1)), state("orange_terracotta"))),
                        BANDLANDS())),
                ifTrue(UNDER_FLOOR(), ifTrue(water(-6, -1, true), under)));
    }

    /** 1.16's nether builder: soul sand and gravel layers around the sea level, lava in floor holes below it. */
    private static JsonObject nether(int sea) {
        JsonObject gravelPatch = ifTrue(noise("minecraft:patch", -0.012, Double.MAX_VALUE), ifTrue(yStart(sea - 2, 0), ifTrue(not(yStart(sea + 3, 0)),
                state("gravel"))));
        return seq(netherLava(sea),
                ifTrue(UNDER_FLOOR(), ifTrue(noise("minecraft:soul_sand_layer", -0.012, Double.MAX_VALUE), seq(ifTrue(not(HOLE()),
                        ifTrue(yStart(sea - 2, 0), ifTrue(not(yStart(sea + 3, 0)), state("soul_sand")))), state("netherrack")))),
                ifTrue(ON_FLOOR(), ifTrue(yBlock(sea - 1, 0), ifTrue(not(yStart(sea + 3, 0)), ifTrue(not(HOLE()),
                        ifTrue(noise("minecraft:gravel_layer", -0.012, Double.MAX_VALUE), seq(ifTrue(yBlock(sea, 0), state("gravel")),
                                gravelPatch)))))));
    }

    /** 1.16's nether forest builder: nylium on the floors (wart blocks in patches), netherrack under. */
    private static JsonObject netherForest(JsonObject nylium, JsonObject wart, int sea) {
        return seq(netherLava(sea), ifTrue(ON_FLOOR(), ifTrue(not(noise("minecraft:netherrack", 0.54, Double.MAX_VALUE)), ifTrue(yBlock(sea - 1, 0),
                seq(ifTrue(noise("minecraft:nether_wart", 1.17, Double.MAX_VALUE), wart), nylium)))));
    }

    /** 1.16's soul sand valley and basalt deltas builders: two blocks mixed by noise on floors and ceilings, gravel patches near the sea level. */
    private static JsonObject valley(JsonObject first, JsonObject second, int sea) {
        JsonObject gravelPatch = ifTrue(noise("minecraft:patch", -0.012, Double.MAX_VALUE), ifTrue(yStart(sea - 2, 0), ifTrue(not(yStart(sea + 3, 0)),
                state("gravel"))));
        JsonObject mix = seq(ifTrue(noise("minecraft:nether_state_selector", 0.0, Double.MAX_VALUE), first), second);
        return seq(netherLava(sea), ifTrue(UNDER_CEILING(), mix), ifTrue(UNDER_FLOOR(), seq(gravelPatch, mix)));
    }

    private static JsonObject netherLava(int sea) {
        return ifTrue(ON_FLOOR(), ifTrue(not(yBlock(sea, 0)), ifTrue(HOLE(), state("lava"))));
    }

    /** Sand keeps sandstone under it where it would hang over air (1.16 placed sandstone below sand). */
    private static JsonObject sandAware(JsonObject block) {
        String sandstone = sandstoneOf(block);
        return sandstone == null ? block : seq(ifTrue(ON_CEILING(), state(sandstone)), block);
    }

    private static String sandstoneOf(JsonObject block) {
        String name = block != null && block.has("Name") ? block.get("Name").getAsString() : "";
        return switch (name) {
            case "minecraft:sand" -> "sandstone";
            case "minecraft:red_sand" -> "red_sandstone";
            default -> null;
        };
    }

    private static String sandstoneOrSelf(JsonObject block) {
        String s = sandstoneOf(block);
        return s != null ? s : block.get("Name").getAsString().replace("minecraft:", "");
    }

    // ---- 1.21 rule and condition JSON ----

    static JsonObject state(String block) {
        JsonObject s = new JsonObject();
        s.addProperty("Name", block.contains(":") ? block : "minecraft:" + block);
        JsonObject o = new JsonObject();
        o.addProperty("type", "minecraft:block");
        o.add("result_state", s);
        return o;
    }

    /** A block rule for a 1.16 configured block state (already a rule when it is one). */
    private static JsonElement asRule(JsonObject stateOrRule) {
        if (stateOrRule.has("type")) return stateOrRule;
        JsonObject o = new JsonObject();
        o.addProperty("type", "minecraft:block");
        o.add("result_state", stateOrRule);
        return o;
    }

    static JsonObject seq(JsonObject... rules) {
        JsonArray a = new JsonArray();
        for (JsonObject r : rules) a.add(asRule(r));
        return seq(a);
    }

    private static JsonObject seq(JsonArray rules) {
        JsonArray a = new JsonArray();
        for (JsonElement r : rules) a.add(asRule(r.getAsJsonObject()));
        JsonObject o = new JsonObject();
        o.addProperty("type", "minecraft:sequence");
        o.add("sequence", a);
        return o;
    }

    static JsonObject ifTrue(JsonObject condition, JsonObject then) {
        JsonObject o = new JsonObject();
        o.addProperty("type", "minecraft:condition");
        o.add("if_true", condition);
        o.add("then_run", asRule(then));
        return o;
    }

    static JsonObject not(JsonObject condition) {
        JsonObject o = new JsonObject();
        o.addProperty("type", "minecraft:not");
        o.add("invert", condition);
        return o;
    }

    static JsonObject noise(String noise, double min, double max) {
        JsonObject o = new JsonObject();
        o.addProperty("type", "minecraft:noise_threshold");
        o.addProperty("noise", noise);
        o.addProperty("min_threshold", min);
        o.addProperty("max_threshold", max);
        return o;
    }

    /** 1.16's surface noise above {@code value} (1.21's windswept rules: the surface noise over 8.25). */
    private static JsonObject surfaceAbove(double value) {
        return noise("minecraft:surface", value / 8.25, Double.MAX_VALUE);
    }

    private static JsonObject yBlock(int y, int multiplier) {
        return yAbove(y, multiplier, false);
    }

    private static JsonObject yStart(int y, int multiplier) {
        return yAbove(y, multiplier, true);
    }

    private static JsonObject yAbove(int y, int multiplier, boolean addStoneDepth) {
        JsonObject anchor = new JsonObject();
        anchor.addProperty("absolute", y);
        JsonObject o = new JsonObject();
        o.addProperty("type", "minecraft:y_above");
        o.add("anchor", anchor);
        o.addProperty("surface_depth_multiplier", multiplier);
        o.addProperty("add_stone_depth", addStoneDepth);
        return o;
    }

    private static JsonObject water(int offset, int multiplier, boolean addStoneDepth) {
        JsonObject o = new JsonObject();
        o.addProperty("type", "minecraft:water");
        o.addProperty("offset", offset);
        o.addProperty("surface_depth_multiplier", multiplier);
        o.addProperty("add_stone_depth", addStoneDepth);
        return o;
    }

    private static JsonObject depth(boolean addSurfaceDepth, int secondary, String surface) {
        JsonObject o = new JsonObject();
        o.addProperty("type", "minecraft:stone_depth");
        o.addProperty("offset", 0);
        o.addProperty("add_surface_depth", addSurfaceDepth);
        o.addProperty("secondary_depth_range", secondary);
        o.addProperty("surface_type", surface);
        return o;
    }

    private static JsonObject ON_FLOOR() {
        return depth(false, 0, "floor");
    }

    private static JsonObject UNDER_FLOOR() {
        return depth(true, 0, "floor");
    }

    private static JsonObject DEEP_UNDER_FLOOR() {
        return depth(true, 6, "floor");
    }

    private static JsonObject ON_CEILING() {
        return depth(false, 0, "ceiling");
    }

    private static JsonObject UNDER_CEILING() {
        return depth(true, 0, "ceiling");
    }

    private static JsonObject HOLE() {
        JsonObject o = new JsonObject();
        o.addProperty("type", "minecraft:hole");
        return o;
    }

    private static JsonObject TEMPERATURE() {
        JsonObject o = new JsonObject();
        o.addProperty("type", "minecraft:temperature");
        return o;
    }

    private static JsonObject BANDLANDS() {
        JsonObject o = new JsonObject();
        o.addProperty("type", "minecraft:bandlands");
        return o;
    }
}
