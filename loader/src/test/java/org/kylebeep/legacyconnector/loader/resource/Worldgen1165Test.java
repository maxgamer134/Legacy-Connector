package org.kylebeep.legacyconnector.loader.resource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** 1.16 worldgen data: decorated configured features become configured + placed features, biomes list placed features. */
class Worldgen1165Test {
    private static final String ORE = """
            {"type":"minecraft:decorated","config":{
              "feature":{"type":"minecraft:decorated","config":{
                "feature":{"type":"minecraft:ore","config":{"target":{"predicate_type":"minecraft:tag_match","tag":"minecraft:base_stone_overworld"},
                  "state":{"Name":"m:ore"},"size":9}},
                "decorator":{"type":"minecraft:square","config":{}}}},
              "decorator":{"type":"minecraft:decorated","config":{
                "outer":{"type":"minecraft:range","config":{"bottom_offset":5,"top_offset":0,"maximum":40}},
                "inner":{"type":"minecraft:count","config":{"count":{"base":3,"spread":2}}}}}}}""";

    private static final String BIOME = """
            {"depth":0.1,"scale":0.2,"precipitation":"rain","features":[[],[],[],[],[],[],["m:ore","minecraft:ore_coal"],[],
              ["minecraft:patch_grass_plain"],[]],"carvers":{"air":["minecraft:cave","minecraft:underwater_canyon"]},"starts":[]}""";

    private static Map<String, byte[]> jar() {
        Map<String, byte[]> m = new LinkedHashMap<>();
        m.put("data/m/worldgen/configured_feature/ore.json", ORE.getBytes(StandardCharsets.UTF_8));
        m.put("data/m/worldgen/biome/b.json", BIOME.getBytes(StandardCharsets.UTF_8));
        m.put("data/m/worldgen/configured_carver/cave.json", "{\"type\":\"minecraft:cave\",\"config\":{\"probability\":0.14}}".getBytes(StandardCharsets.UTF_8));
        return m;
    }

    private static JsonObject json(byte[] b) {
        return JsonParser.parseString(new String(b, StandardCharsets.UTF_8)).getAsJsonObject();
    }

    @Test
    void decoratedOreBecomesConfiguredAndPlacedFeatures() {
        DataConverter1201.Stats stats = new DataConverter1201.Stats();
        Map<String, byte[]> out = Worldgen1165.applyAll(jar(), stats);
        JsonObject configured = json(out.get("data/m/worldgen/configured_feature/ore.json"));
        assertEquals("minecraft:ore", configured.get("type").getAsString());
        JsonObject config = configured.getAsJsonObject("config");
        JsonArray targets = config.getAsJsonArray("targets");
        assertEquals(2, targets.size());
        assertEquals("minecraft:stone_ore_replaceables", targets.get(0).getAsJsonObject().getAsJsonObject("target").get("tag").getAsString());
        assertEquals("m:ore", targets.get(0).getAsJsonObject().getAsJsonObject("state").get("Name").getAsString());
        assertEquals("minecraft:deepslate_ore_replaceables", targets.get(1).getAsJsonObject().getAsJsonObject("target").get("tag").getAsString());
        assertEquals("m:ore_deepslate", targets.get(1).getAsJsonObject().getAsJsonObject("state").get("Name").getAsString());
        assertEquals(0.0, config.get("discard_chance_on_air_exposure").getAsDouble());
        JsonObject placed = json(out.get("data/m/worldgen/placed_feature/ore.json"));
        assertEquals("m:ore", placed.get("feature").getAsString());
        JsonArray mods = placed.getAsJsonArray("placement");
        // outermost first: range (extended down to above_bottom: 0 for deepslate), count, then the square of the inner decorated feature, then the biome filter
        assertEquals("minecraft:height_range", mods.get(0).getAsJsonObject().get("type").getAsString());
        assertEquals(0, mods.get(0).getAsJsonObject().getAsJsonObject("height").getAsJsonObject("min_inclusive").get("above_bottom").getAsInt());
        // 1.16.5 drew nextInt(40) + 5
        assertEquals(44, mods.get(0).getAsJsonObject().getAsJsonObject("height").getAsJsonObject("max_inclusive").get("absolute").getAsInt());
        JsonObject count = mods.get(1).getAsJsonObject();
        assertEquals("minecraft:count", count.get("type").getAsString());
        assertEquals(5, count.getAsJsonObject("count").get("max_inclusive").getAsInt());
        assertEquals("minecraft:in_square", mods.get(2).getAsJsonObject().get("type").getAsString());
        assertEquals("minecraft:biome", mods.get(3).getAsJsonObject().get("type").getAsString());
        assertEquals(1, stats.counts.get("worldgen_1165_feature_converted"));
    }

    @Test
    void biomeListsPlacedFeaturesInTheModernStepsAndKeptCarvers() {
        Map<String, byte[]> out = Worldgen1165.applyAll(jar(), new DataConverter1201.Stats());
        JsonObject biome = json(out.get("data/m/worldgen/biome/b.json"));
        JsonArray steps = biome.getAsJsonArray("features");
        assertEquals(11, steps.size());
        String ores = steps.get(6).toString();
        assertTrue(ores.contains("\"m:ore\""), ores);
        // 1.16's coal: 20 veins of 17 a chunk from y 0 to 127, as for a biome made in code, not 1.18's two halves
        assertFalse(ores.contains("ore_coal_upper") || ores.contains("ore_coal_lower"), ores);
        JsonObject coal = steps.get(6).getAsJsonArray().get(1).getAsJsonObject();
        assertEquals(17, coal.getAsJsonObject("feature").getAsJsonObject("config").get("size").getAsInt());
        assertEquals(2, coal.getAsJsonObject("feature").getAsJsonObject("config").getAsJsonArray("targets").size());
        assertEquals(20, coal.getAsJsonArray("placement").get(0).getAsJsonObject().get("count").getAsInt());
        assertTrue(coal.toString().contains("\"max_inclusive\":{\"absolute\":127}"), ores);
        // 1.16's vegetation (index 8) is 1.21's index 9, after the fluid springs
        assertTrue(steps.get(9).toString().contains("minecraft:patch_grass_plain"), steps.toString());
        String carvers = biome.getAsJsonObject("carvers").toString();
        assertTrue(carvers.contains("minecraft:cave"), carvers);
        assertFalse(carvers.contains("underwater"), carvers);
    }

    /** 1.16's oceans list a cave of their own: the ordinary one, about half as often (1.18's second cave is another, and the land of 1.16 leaves it out). */
    @Test
    void theOceansCaveIsKept() {
        Map<String, byte[]> m = jar();
        m.put("data/m/worldgen/biome/b.json", BIOME.replace("minecraft:cave", "minecraft:ocean_cave").getBytes(StandardCharsets.UTF_8));
        Map<String, byte[]> out = Worldgen1165.applyAll(m, new DataConverter1201.Stats());
        assertEquals("{\"air\":[\"legacyconnector:ocean_cave_1165\"]}", json(out.get("data/m/worldgen/biome/b.json")).getAsJsonObject("carvers").toString());
        JsonObject cave = json(out.get("data/legacyconnector/worldgen/configured_carver/ocean_cave_1165.json"));
        assertEquals("minecraft:cave", cave.get("type").getAsString());
        assertEquals(0.06666667, cave.getAsJsonObject("config").get("probability").getAsDouble(), 1e-6);
        assertTrue(cave.getAsJsonObject("config").has("y"));
    }

    /** The vanilla features of a mod's biome that 1.18 renamed or dropped: Twilight Forest's and Ars Nouveau's 1.16.5 biomes list the first six. */
    @Test
    void aBiomesRenamedAndDroppedVanillaFeaturesAreKept() {
        Map<String, byte[]> m = new LinkedHashMap<>();
        m.put("data/m/worldgen/biome/b.json", BIOME.replaceFirst("\"features\"\\s*:\\s*\\[", "\"features\": [[\"minecraft:lake_water\", \"minecraft:lake_lava\", "
                + "\"minecraft:brown_mushroom_giant\", \"minecraft:red_mushroom_giant\", \"minecraft:forest_flower_vegetation\", "
                + "\"minecraft:forest_flower_vegetation_common\", \"minecraft:swamp_tree\", \"minecraft:rare_small_dripstone\", "
                + "\"minecraft:prototype_ore_gold\", \"minecraft:prototype_ore_granite\", "
                + "\"minecraft:prototype_ore_diorite\", \"minecraft:prototype_ore_andesite\", \"minecraft:ore_deepslate\", \"minecraft:spring_lava_double\"], ").getBytes(StandardCharsets.UTF_8));
        DataConverter1201.Stats stats = new DataConverter1201.Stats();
        JsonArray first = json(Worldgen1165.applyAll(m, stats).get("data/m/worldgen/biome/b.json")).getAsJsonArray("features").get(0).getAsJsonArray();
        String ids = first.toString();
        assertEquals("minecraft:lake", first.get(0).getAsJsonObject().getAsJsonObject("feature").get("type").getAsString(), ids);
        for (String id : new String[] {"lake_lava_underground", "brown_mushroom_old_growth", "red_mushroom_old_growth", "flower_forest_flowers", "forest_flowers",
                "trees_swamp", "pointed_dripstone", "ore_gold", "ore_granite_lower", "ore_diorite_lower", "ore_andesite_lower"}) assertTrue(ids.contains("\"minecraft:" + id + "\""), id + " in " + ids);
        assertFalse(ids.contains("_upper"), ids);
        assertTrue(ids.contains("\"minecraft:deepslate\"") && ids.contains("\"count\":40"), ids);
        for (JsonElement f : first) if (f.isJsonPrimitive()) assertFalse(f.getAsString().contains("swamp_oak"), "a biome lists placed features");
    }

    @Test
    void carverGetsTheFieldsOf118() {
        Map<String, byte[]> out = Worldgen1165.applyAll(jar(), new DataConverter1201.Stats());
        JsonObject c = json(out.get("data/m/worldgen/configured_carver/cave.json")).getAsJsonObject("config");
        assertEquals(0.14, c.get("probability").getAsDouble(), 1e-6);
        assertTrue(c.has("y") && c.has("lava_level") && c.has("replaceable") && c.has("floor_level"), c.toString());
    }

    @Test
    void treeWaterDepthFossilAndDecoratorsKeepTheir116Behaviour() {
        Map<String, byte[]> m = new LinkedHashMap<>();
        m.put("data/m/worldgen/configured_feature/tree.json", """
                {"type":"minecraft:tree","config":{"max_water_depth":1,"ignore_vines":true,"heightmap":"OCEAN_FLOOR",
                  "minimum_size":{"type":"minecraft:two_layers_feature_size","limit":1,"lower_size":0,"upper_size":1},"decorators":[],
                  "trunk_provider":{"type":"minecraft:simple_state_provider","state":{"Name":"minecraft:oak_log"}},
                  "leaves_provider":{"type":"minecraft:simple_state_provider","state":{"Name":"minecraft:oak_leaves"}},
                  "foliage_placer":{"type":"minecraft:blob_foliage_placer","radius":2,"offset":0,"height":3},
                  "trunk_placer":{"type":"minecraft:straight_trunk_placer","base_height":4,"height_rand_a":2,"height_rand_b":0}}}""".getBytes(StandardCharsets.UTF_8));
        m.put("data/m/worldgen/configured_feature/placed_tree.json", """
                {"type":"minecraft:decorated","config":{"feature":"m:tree","decorator":{"type":"minecraft:spread_32_above","config":{}}}}"""
                .getBytes(StandardCharsets.UTF_8));
        m.put("data/m/worldgen/configured_feature/fossil.json", """
                {"type":"minecraft:decorated","config":{"feature":{"type":"minecraft:fossil","config":{}},
                  "decorator":{"type":"m:own_decorator","config":{"spread":{"base":2,"spread":1}}}}}""".getBytes(StandardCharsets.UTF_8));
        DataConverter1201.Stats stats = new DataConverter1201.Stats();
        Map<String, byte[]> out = Worldgen1165.applyAll(m, stats);
        JsonArray treeMods = json(out.get("data/m/worldgen/placed_feature/placed_tree.json")).getAsJsonArray("placement");
        assertTrue(treeMods.toString().contains("\"legacyconnector:spread_32_above_1171\""), treeMods.toString());
        // the tree asks where it may stand, not its placement (a sapling, a command and a mod's own feature grow it without one)
        assertFalse(treeMods.toString().contains("surface_water_depth_filter"), treeMods.toString());
        JsonArray ground = json(out.get("data/m/worldgen/configured_feature/tree.json")).getAsJsonObject("config").getAsJsonArray("decorators");
        assertEquals(JsonParser.parseString("[{\"type\":\"legacyconnector:tree_ground_1165\",\"heightmap\":\"OCEAN_FLOOR\",\"max_water_depth\":1}]"), ground);
        JsonObject fossil = json(out.get("data/m/worldgen/configured_feature/fossil.json"));
        assertEquals("minecraft:fossil", fossil.get("type").getAsString());
        assertEquals(8, fossil.getAsJsonObject("config").getAsJsonArray("fossil_structures").size());
        JsonArray fossilMods = json(out.get("data/m/worldgen/placed_feature/fossil.json")).getAsJsonArray("placement");
        JsonObject own = fossilMods.get(0).getAsJsonObject();
        assertEquals("legacyconnector:mod_decorator_1171", own.get("type").getAsString());
        assertEquals("m:own_decorator", own.get("decorator").getAsString());
        // the decorator's own codec reads its 1.16 configuration as it was written
        assertEquals(2, own.getAsJsonObject("config").getAsJsonObject("spread").get("base").getAsInt());
    }

    @Test
    void modFeatureTypesOnTheGameTreeAndDiskConfigurationsAreConverted() {
        Map<String, byte[]> m = new LinkedHashMap<>();
        m.put("data/m/worldgen/configured_feature/tree.json", """
                {"type":"m:any_tree","config":{"max_water_depth":0,"ignore_vines":true,"heightmap":"OCEAN_FLOOR",
                  "minimum_size":{"type":"minecraft:two_layers_feature_size","limit":1,"lower_size":0,"upper_size":1},"decorators":[],
                  "trunk_provider":{"type":"minecraft:simple_state_provider","state":{"Name":"minecraft:oak_log"}},
                  "leaves_provider":{"type":"minecraft:simple_state_provider","state":{"Name":"minecraft:oak_leaves"}},
                  "foliage_placer":{"type":"minecraft:blob_foliage_placer","radius":2,"offset":0,"height":3},
                  "trunk_placer":{"type":"minecraft:straight_trunk_placer","base_height":4,"height_rand_a":2,"height_rand_b":0}}}""".getBytes(StandardCharsets.UTF_8));
        m.put("data/m/worldgen/configured_feature/own.json", """
                {"type":"m:hollow","config":{"has_leaves":false,"trunk_provider":{"type":"minecraft:simple_state_provider","state":{"Name":"minecraft:oak_log"}},
                  "leaves_provider":{"type":"minecraft:simple_state_provider","state":{"Name":"minecraft:oak_leaves"}}}}""".getBytes(StandardCharsets.UTF_8));
        m.put("data/m/worldgen/configured_feature/blob.json", """
                {"type":"m:blob","config":{"state":{"Name":"minecraft:mycelium"},"radius":{"base":4,"spread":2},"half_height":3,
                  "targets":[{"Name":"minecraft:grass_block"},{"Name":"minecraft:dirt"}]}}""".getBytes(StandardCharsets.UTF_8));
        // what makes the set 1.16 data: a decorated feature
        m.put("data/m/worldgen/configured_feature/placed_tree.json", """
                {"type":"minecraft:decorated","config":{"feature":"m:tree","decorator":{"type":"minecraft:count","config":{"count":1}}}}"""
                .getBytes(StandardCharsets.UTF_8));
        Map<String, byte[]> out = Worldgen1165.applyAll(m, new DataConverter1201.Stats());
        JsonObject tree = json(out.get("data/m/worldgen/configured_feature/tree.json"));
        assertEquals("m:any_tree", tree.get("type").getAsString());
        JsonObject tc = tree.getAsJsonObject("config");
        assertTrue(tc.has("foliage_provider") && tc.has("dirt_provider") && !tc.has("leaves_provider") && !tc.has("max_water_depth"));
        // a mod's own configuration that only looks like a tree keeps its keys
        JsonObject own = json(out.get("data/m/worldgen/configured_feature/own.json")).getAsJsonObject("config");
        assertTrue(own.has("leaves_provider") && !own.has("foliage_provider"));
        JsonObject blob = json(out.get("data/m/worldgen/configured_feature/blob.json"));
        assertEquals("m:blob", blob.get("type").getAsString());
        JsonObject bc = blob.getAsJsonObject("config");
        assertTrue(bc.has("state_provider") && bc.has("target") && !bc.has("targets"));
        assertEquals(2, bc.getAsJsonObject("target").getAsJsonArray("blocks").size());
    }

    @Test
    void featurePoolElementsOf116NameAnInlinePlacedFeature() {
        Map<String, byte[]> m = new LinkedHashMap<>();
        m.put("pack.mcmeta", "{\"pack\":{\"pack_format\":6,\"description\":\"x\"}}".getBytes(StandardCharsets.UTF_8));
        m.put("data/m/worldgen/template_pool/p.json", """
                {"name":"m:p","fallback":"minecraft:empty","elements":[
                  {"weight":1,"element":{"element_type":"minecraft:feature_pool_element","feature":"m:in_code","projection":"rigid"}},
                  {"weight":1,"element":{"element_type":"minecraft:feature_pool_element","feature":"minecraft:swamp_tree","projection":"rigid"}},
                  {"weight":1,"element":{"element_type":"minecraft:feature_pool_element","feature":"m:converted","projection":"rigid"}}]}"""
                .getBytes(StandardCharsets.UTF_8));
        m.put("data/m/worldgen/placed_feature/converted.json", "{}".getBytes(StandardCharsets.UTF_8));
        Map<String, byte[]> out = Worldgen1165.applyAll(m, new DataConverter1201.Stats());
        var elements = json(out.get("data/m/worldgen/template_pool/p.json")).getAsJsonArray("elements");
        JsonObject first = elements.get(0).getAsJsonObject().getAsJsonObject("element").getAsJsonObject("feature");
        assertEquals("m:in_code", first.get("feature").getAsString());
        assertEquals(0, first.getAsJsonArray("placement").size());
        JsonObject second = elements.get(1).getAsJsonObject().getAsJsonObject("element").getAsJsonObject("feature");
        assertEquals("minecraft:swamp_oak", second.get("feature").getAsString());
        // a placed feature of that id exists: the reference stays
        assertEquals("m:converted", elements.get(2).getAsJsonObject().getAsJsonObject("element").get("feature").getAsString());
    }

    /** Pixelmon 9's shrine pools: an element of weight 0 (never picked in 1.16) made 1.21.1 reject the pool and with it every new world. */
    @Test
    void poolElementsOfWeightZeroAreLeftOutAndHugeWeightsSplit() {
        Map<String, byte[]> m = new LinkedHashMap<>();
        m.put("pack.mcmeta", "{\"pack\":{\"pack_format\":6,\"description\":\"x\"}}".getBytes(StandardCharsets.UTF_8));
        m.put("data/m/worldgen/template_pool/shrine.json", """
                {"name":"m:shrine","fallback":"minecraft:empty","elements":[
                  {"weight":2,"element":{"element_type":"minecraft:single_pool_element","location":"m:a","processors":"minecraft:empty","projection":"rigid"}},
                  {"weight":0,"element":{"element_type":"minecraft:single_pool_element","location":"m:never","processors":"minecraft:empty","projection":"rigid"}},
                  {"weight":400,"element":{"element_type":"minecraft:single_pool_element","location":"m:b","processors":"minecraft:empty","projection":"rigid"}}]}"""
                .getBytes(StandardCharsets.UTF_8));
        DataConverter1201.Stats stats = new DataConverter1201.Stats();
        Map<String, byte[]> out = Worldgen1165.applyAll(m, stats);
        var elements = json(out.get("data/m/worldgen/template_pool/shrine.json")).getAsJsonArray("elements");
        assertEquals(4, elements.size());
        assertEquals("m:a", elements.get(0).getAsJsonObject().getAsJsonObject("element").get("location").getAsString());
        assertEquals(2, elements.get(0).getAsJsonObject().get("weight").getAsInt());
        int b = 0;
        for (int i = 1; i < 4; i++) {
            assertEquals("m:b", elements.get(i).getAsJsonObject().getAsJsonObject("element").get("location").getAsString());
            int weight = elements.get(i).getAsJsonObject().get("weight").getAsInt();
            assertTrue(weight >= 1 && weight <= 150, "weight " + weight);
            b += weight;
        }
        assertEquals(400, b);
    }

    /** A selector without a decorator in an old pack, naming features the mod registers in code. */
    @Test
    void anOldPacksSelectorNamesPlacedFeatures() {
        Map<String, byte[]> m = new LinkedHashMap<>();
        m.put("pack.mcmeta", "{\"pack\":{\"pack_format\":6,\"description\":\"x\"}}".getBytes(StandardCharsets.UTF_8));
        m.put("data/m/worldgen/configured_feature/figure.json",
                "{\"type\":\"minecraft:simple_random_selector\",\"config\":{\"features\":[\"m:figure_oak\",\"m:figure_birch\"]}}".getBytes(StandardCharsets.UTF_8));
        Map<String, byte[]> out = Worldgen1165.applyAll(m, new DataConverter1201.Stats());
        var features = json(out.get("data/m/worldgen/configured_feature/figure.json")).getAsJsonObject("config").getAsJsonArray("features");
        assertEquals("[{\"feature\":\"m:figure_oak\",\"placement\":[]},{\"feature\":\"m:figure_birch\",\"placement\":[]}]", features.toString());
        assertEquals("m:figure", json(out.get("data/m/worldgen/placed_feature/figure.json")).get("feature").getAsString());
        m.put("pack.mcmeta", "{\"pack\":{\"pack_format\":15,\"description\":\"x\"}}".getBytes(StandardCharsets.UTF_8));
        assertTrue(Worldgen1165.applyAll(m, new DataConverter1201.Stats()) == m, "a pack of today's form is left alone");
    }

    @Test
    void modernJarsAreLeftAlone() {
        Map<String, byte[]> m = new LinkedHashMap<>();
        m.put("data/m/worldgen/configured_feature/ore.json", "{\"type\":\"minecraft:ore\",\"config\":{}}".getBytes(StandardCharsets.UTF_8));
        m.put("data/m/worldgen/placed_feature/ore.json", "{\"feature\":\"m:ore\",\"placement\":[]}".getBytes(StandardCharsets.UTF_8));
        assertTrue(Worldgen1165.applyAll(m, new DataConverter1201.Stats()) == m);
        assertNull(Worldgen1165.vanillaConfigured("minecraft:no_such_feature"));
    }

    @Test
    void aBiomesSoundsBecomeInlineSoundEventsOfTheirLocations() {
        com.google.gson.JsonObject effects = com.google.gson.JsonParser.parseString("{\"ambient_sound\": \"mod:ambient.x\", "
                + "\"mood_sound\": {\"sound\": \"minecraft:ambient.cave\", \"tick_delay\": 6000}, "
                + "\"music\": {\"sound\": \"mod:biome.x.music\", \"min_delay\": 12000}, \"additions_sound\": {\"sound\": {\"sound_id\": \"mod:a\"}}}")
                .getAsJsonObject();
        Worldgen1165.effectSounds(effects);
        org.junit.jupiter.api.Assertions.assertEquals("mod:ambient.x", effects.getAsJsonObject("ambient_sound").get("sound_id").getAsString());
        org.junit.jupiter.api.Assertions.assertEquals("minecraft:ambient.cave",
                effects.getAsJsonObject("mood_sound").getAsJsonObject("sound").get("sound_id").getAsString());
        org.junit.jupiter.api.Assertions.assertEquals(6000, effects.getAsJsonObject("mood_sound").get("tick_delay").getAsInt());
        org.junit.jupiter.api.Assertions.assertEquals("mod:biome.x.music",
                effects.getAsJsonObject("music").getAsJsonObject("sound").get("sound_id").getAsString());
        // an inline event already is one
        org.junit.jupiter.api.Assertions.assertEquals("mod:a",
                effects.getAsJsonObject("additions_sound").getAsJsonObject("sound").get("sound_id").getAsString());
    }

    @Test
    void theReplaceBlockFeatureBecomesReplaceSingleBlockMatchingTheExactState() {
        Map<String, byte[]> m = new LinkedHashMap<>();
        m.put("data/m/worldgen/configured_feature/ore.json", """
                {"type":"minecraft:decorated","config":{"feature":{"type":"minecraft:emerald_ore","config":{"target":{"Name":"m:rock"},
                  "state":{"Name":"m:ore"}}},"decorator":{"type":"minecraft:count","config":{"count":4}}}}""".getBytes(StandardCharsets.UTF_8));
        Map<String, byte[]> out = Worldgen1165.applyAll(m, new DataConverter1201.Stats());
        JsonObject ore = json(out.get("data/m/worldgen/configured_feature/ore.json"));
        assertEquals("minecraft:replace_single_block", ore.get("type").getAsString());
        JsonObject target = ore.getAsJsonObject("config").getAsJsonArray("targets").get(0).getAsJsonObject();
        assertEquals("minecraft:blockstate_match", target.getAsJsonObject("target").get("predicate_type").getAsString());
        assertEquals("m:rock", target.getAsJsonObject("target").getAsJsonObject("block_state").get("Name").getAsString());
        assertEquals("m:ore", target.getAsJsonObject("state").get("Name").getAsString());
    }

    /** A 1.16 decorated tree a mod decodes at run time (its own JSON): the 1.21.1 tree inside the layer's decorated feature with the placement. */
    @Test
    void runtimeDecoratedFeatureBecomesLayerDecoratedFeature() {
        String json = """
                {"type": "minecraft:decorated", "config": {
                  "decorator": {"type": "minecraft:count_extra", "config": {"count": 0, "extra_chance": 0.05, "extra_count": 1}},
                  "feature": {"type": "minecraft:decorated", "config": {
                    "decorator": {"type": "minecraft:heightmap", "config": {}},
                    "feature": {"type": "minecraft:tree", "config": {
                      "max_water_depth": 0, "ignore_vines": false, "heightmap": "MOTION_BLOCKING_NO_LEAVES", "decorators": [],
                      "minimum_size": {"type": "minecraft:two_layers_feature_size", "limit": 0, "lower_size": 0, "upper_size": 0},
                      "trunk_provider": {"type": "minecraft:simple_state_provider", "state": {"Name": "minecraft:jungle_log", "Properties": {"axis": "y"}}},
                      "leaves_provider": {"type": "minecraft:simple_state_provider", "state": {"Name": "minecraft:oak_leaves", "Properties": {"distance": "7", "persistent": "false"}}},
                      "foliage_placer": {"type": "minecraft:bush_foliage_placer", "radius": 2, "offset": 1, "height": 2},
                      "trunk_placer": {"type": "minecraft:straight_trunk_placer", "base_height": 1, "height_rand_a": 0, "height_rand_b": 0}}}}}}}
                """;
        String out = Worldgen1165.configuredFeature(json);
        JsonObject o = JsonParser.parseString(out).getAsJsonObject();
        assertEquals("legacyconnector:decorated_1171", o.get("type").getAsString());
        JsonObject config = o.getAsJsonObject("config");
        assertEquals("minecraft:tree", config.getAsJsonObject("feature").get("type").getAsString());
        JsonArray placement = config.getAsJsonArray("placement");
        assertEquals(2, placement.size(), placement.toString()); // count, heightmap
        assertTrue(placement.toString().contains("minecraft:heightmap"), placement.toString());
        assertFalse(placement.toString().contains("minecraft:biome"), "a feature a mod places itself gets no biome filter");
        // the tree's 1.21 fields are there, and what it asks of the ground is a decorator
        JsonObject tree = config.getAsJsonObject("feature").getAsJsonObject("config");
        assertTrue(tree.has("dirt_provider") && !tree.has("heightmap") && !tree.has("max_water_depth"), out);
        assertEquals(JsonParser.parseString("[{\"type\":\"legacyconnector:tree_ground_1165\",\"heightmap\":\"MOTION_BLOCKING_NO_LEAVES\",\"max_water_depth\":0}]"), tree.get("decorators"));
    }

    /** A 1.17 tree stands where its sapling can; a 1.18 one names neither a sapling nor a height map and asks nothing itself. */
    @Test
    void aTreeOf117AsksItsSapling() {
        String shape = "\"decorators\":[],\"minimum_size\":{\"type\":\"minecraft:two_layers_feature_size\"},\"trunk_provider\":%1$s,\"foliage_provider\":%1$s,\"dirt_provider\":%1$s,"
                + "\"foliage_placer\":{\"type\":\"minecraft:blob_foliage_placer\",\"radius\":2,\"offset\":0,\"height\":3},"
                + "\"trunk_placer\":{\"type\":\"minecraft:straight_trunk_placer\",\"base_height\":4,\"height_rand_a\":2,\"height_rand_b\":0}";
        shape = shape.formatted("{\"type\":\"minecraft:simple_state_provider\",\"state\":{\"Name\":\"minecraft:stone\"}}");
        String sapling = "{\"type\":\"minecraft:simple_state_provider\",\"state\":{\"Name\":\"minecraft:birch_sapling\",\"Properties\":{\"stage\":\"0\"}}}";
        for (boolean old : new boolean[] {true, false}) {
            String json = "{\"type\":\"minecraft:decorated\",\"config\":{\"decorator\":{\"type\":\"minecraft:square\",\"config\":{}},\"feature\":{\"type\":\"minecraft:tree\",\"config\":{"
                    + (old ? "\"sapling_provider\":" + sapling + "," : "") + shape + "}}}}";
            JsonObject tree = JsonParser.parseString(Worldgen1165.configuredFeature(json)).getAsJsonObject().getAsJsonObject("config").getAsJsonObject("feature").getAsJsonObject("config");
            assertFalse(tree.has("sapling_provider"), tree.toString());
            assertEquals(JsonParser.parseString(old ? "[{\"type\":\"legacyconnector:tree_ground_1165\",\"sapling_provider\":" + sapling + "}]" : "[]"), tree.get("decorators"));
        }
    }

    /** 1.21.1-form features and a mod's own feature types are left to the game's codec. */
    @Test
    void runtimeModernFeatureIsNotConverted() {
        assertNull(Worldgen1165.configuredFeature("{\"type\": \"mymod:thing\", \"config\": {}}"));
        assertNull(Worldgen1165.configuredFeature("[1, 2]"));
    }

    /** A selector a 1.16 mod wrote back from a 1.21.1 feature: entries already placed features keep their feature and placement. */
    @Test
    void runtimeSelectorKeepsModernPlacedEntries() {
        String out = Worldgen1165.configuredFeature("{\"type\": \"minecraft:random_selector\", \"config\": {\"features\": [{\"chance\": 0.3, \"feature\": "
                + "{\"feature\": \"minecraft:fancy_oak\", \"placement\": [{\"type\": \"minecraft:block_predicate_filter\"}]}}], "
                + "\"default\": {\"feature\": \"minecraft:oak\", \"placement\": []}}}");
        assertNotNull(out);
        com.google.gson.JsonObject f = com.google.gson.JsonParser.parseString(out).getAsJsonObject();
        com.google.gson.JsonObject config = f.getAsJsonObject("config");
        com.google.gson.JsonObject entry = config.getAsJsonArray("features").get(0).getAsJsonObject().getAsJsonObject("feature");
        assertEquals("minecraft:fancy_oak", entry.get("feature").getAsString());
        assertEquals("minecraft:block_predicate_filter", entry.getAsJsonArray("placement").get(0).getAsJsonObject().get("type").getAsString());
        assertEquals("minecraft:oak", config.getAsJsonObject("default").get("feature").getAsString());
    }

    private static com.google.gson.JsonArray placement(String type, String config) {
        return com.google.gson.JsonParser.parseString(Worldgen1165.configuredDecorator("{\"type\": \"minecraft:" + type + "\", \"config\": " + config + "}")).getAsJsonArray();
    }

    private static List<String> types(com.google.gson.JsonArray list) {
        List<String> out = new java.util.ArrayList<>();
        list.forEach(m -> out.add(m.getAsJsonObject().get("type").getAsString()));
        return out;
    }

    /** The numbers of 1.16.5's own decorator classes. */
    @Test
    void lakesGlowstoneAndIslandsPlaceAs1165() {
        var lava = placement("lava_lake", "{\"chance\": 80}");
        assertEquals(List.of("minecraft:rarity_filter", "minecraft:in_square", "minecraft:height_range", "legacyconnector:below_sea_level_or_1165"), types(lava));
        assertEquals(8, lava.get(0).getAsJsonObject().get("chance").getAsInt());
        assertEquals("minecraft:biased_to_bottom", lava.get(2).getAsJsonObject().getAsJsonObject("height").get("type").getAsString());
        assertEquals(10, lava.get(3).getAsJsonObject().get("chance").getAsInt());
        assertEquals(4, placement("water_lake", "{\"chance\": 4}").get(0).getAsJsonObject().get("chance").getAsInt());
        for (String type : new String[] {"glowstone", "fire"}) {
            var list = placement(type, "{\"count\": 10}");
            var count = list.get(0).getAsJsonObject();
            assertEquals("legacyconnector:nested_count_1165", count.get("type").getAsString(), type);
            assertEquals(10, count.get("count").getAsInt(), type);
            assertEquals(type.equals("fire"), count.has("fire"), type);
            var height = list.get(2).getAsJsonObject().getAsJsonObject("height");
            assertEquals(4, height.getAsJsonObject("min_inclusive").get("absolute").getAsInt(), type);
            assertEquals(123, height.getAsJsonObject("max_inclusive").get("absolute").getAsInt(), type);
        }
        assertEquals(List.of("legacyconnector:around_sea_level_1165"), types(placement("magma", "{}")));
        assertEquals(List.of("minecraft:rarity_filter", "minecraft:count", "minecraft:in_square", "minecraft:height_range"), types(placement("end_island", "{}")));
    }

    private static String height(String type, String config) {
        JsonObject h = placement(type, config).get(0).getAsJsonObject().getAsJsonObject("height");
        return h.get("type").getAsString() + " " + h.getAsJsonObject("min_inclusive").get("absolute") + " " + h.getAsJsonObject("max_inclusive").get("absolute")
                + (h.has("inner") ? " " + h.get("inner") : "");
    }

    /** RangeDecorator, BiasedRangeDecorator, VeryBiasedRangeDecorator and DepthAverageDecorator of 1.16.5. */
    @Test
    void heightsReachAsFarAsIn1165() {
        String range = "{\"bottom_offset\": 16, \"top_offset\": 48, \"maximum\": 256}";
        assertEquals("minecraft:uniform 16 223", height("range", range));
        assertEquals("minecraft:biased_to_bottom 0 223 16", height("range_biased", range));
        assertEquals("minecraft:very_biased_to_bottom 0 223 16", height("range_very_biased", range));
        assertEquals("minecraft:uniform 0 127", height("range", "{\"maximum\": 128}"));
        assertEquals("minecraft:trapezoid 0 30", height("depth_average", "{\"baseline\": 16, \"spread\": 16}"));
    }

    /** An extra below half a percent was none at all and 0.125 was 13 in 100; a mask's 0.4 was one in 3 and 0.7 every block. */
    @Test
    void chancesKeepTheirNumbers() {
        JsonObject extra = placement("count_extra", "{\"count\": 2, \"extra_chance\": 0.004, \"extra_count\": 3}").get(0).getAsJsonObject();
        assertEquals(JsonParser.parseString("{\"type\":\"legacyconnector:count_extra_1165\",\"count\":2,\"extra_chance\":0.004,\"extra_count\":3}"), JsonParser.parseString(extra.toString()));
        var mask = placement("carving_mask", "{\"step\": \"air\", \"probability\": 0.7}");
        assertEquals(0.7F, mask.get(1).getAsJsonObject().get("probability").getAsFloat());
        assertEquals(1, placement("carving_mask", "{\"step\": \"air\", \"probability\": 1}").size());
    }

    /** 1.17 gave some decorators a configuration and left more to others: a height provider, a named heightmap, the lava lake's rule alone. */
    @Test
    void decoratorsOf1171KeepTheirOwnForm() {
        var range = placement("range", "{\"height\": {\"type\": \"minecraft:uniform\", \"min_inclusive\": {\"absolute\": 30}, \"max_inclusive\": {\"below_top\": 9}}}");
        assertEquals(9, range.get(0).getAsJsonObject().getAsJsonObject("height").getAsJsonObject("max_inclusive").get("below_top").getAsInt());
        assertEquals("OCEAN_FLOOR_WG", placement("heightmap", "{\"heightmap\": \"OCEAN_FLOOR_WG\"}").get(0).getAsJsonObject().get("heightmap").getAsString());
        assertEquals("MOTION_BLOCKING", placement("heightmap", "{}").get(0).getAsJsonObject().get("heightmap").getAsString());
        assertEquals(List.of("minecraft:surface_water_depth_filter"), types(placement("water_depth_threshold", "{\"max_water_depth\": 1}")));
        assertEquals(List.of("minecraft:environment_scan", "minecraft:random_offset"), types(placement("cave_surface", "{\"surface\": \"ceiling\", \"floor_to_ceiling_search_range\": 12}")));
        for (int format : new int[] {6, 7}) {
            Map<String, byte[]> m = new LinkedHashMap<>();
            m.put("pack.mcmeta", ("{\"pack\":{\"description\":\"\",\"pack_format\":" + format + "}}").getBytes(StandardCharsets.UTF_8));
            m.put("data/m/worldgen/configured_feature/lake.json", ("{\"type\":\"minecraft:decorated\",\"config\":{\"feature\":{\"type\":\"m:lake\",\"config\":{}},"
                    + "\"decorator\":{\"type\":\"minecraft:lava_lake\",\"config\":{\"chance\":80}}}}").getBytes(StandardCharsets.UTF_8));
            var list = json(Worldgen1165.applyAll(m, new DataConverter1201.Stats()).get("data/m/worldgen/placed_feature/lake.json")).getAsJsonArray("placement");
            assertEquals(format == 7 ? 2 : 5, list.size(), list.toString());   // the rule, or the whole lake; and the biome filter
        }
    }

    /** A 1.16 configured decorator decoded by 1.16 code (a mod decorator's own configuration holds one): its placement list. */
    @Test
    void runtimeConfiguredDecoratorBecomesPlacementList() {
        String out = Worldgen1165.configuredDecorator("{\"type\": \"mymod:poisson\", \"config\": {\"radius\": 6}}");
        assertNotNull(out);
        com.google.gson.JsonArray list = com.google.gson.JsonParser.parseString(out).getAsJsonArray();
        assertEquals(1, list.size());
        com.google.gson.JsonObject m = list.get(0).getAsJsonObject();
        assertEquals("legacyconnector:mod_decorator_1171", m.get("type").getAsString());
        assertEquals("mymod:poisson", m.get("decorator").getAsString());
        assertEquals(6, m.getAsJsonObject("config").get("radius").getAsInt());
        assertNull(Worldgen1165.configuredDecorator("[]"));
    }

    /** A biome names a feature no file of the jar makes: the running game is asked, in the place the file gives it. */
    @Test
    void aFeatureRegisteredInCodeIsLeftToTheRunningGame() {
        Map<String, byte[]> m = new LinkedHashMap<>();
        m.put("data/m/worldgen/configured_feature/rock.json", "{\"type\":\"m:rock\",\"config\":{}}".getBytes(StandardCharsets.UTF_8));
        m.put("data/m/worldgen/biome/meadow.json", "{\"depth\":0.1,\"features\":[[],[],[],[],[],[],[\"m:vein\",\"m:rock\",\"other:seam\"],[],[],[]],\"carvers\":{}}"
                .getBytes(StandardCharsets.UTF_8));
        Map<String, byte[]> out = Worldgen1165.applyAll(m, new DataConverter1201.Stats());
        assertEquals("[\"m:rock\"]", json(out.get("data/m/worldgen/biome/meadow.json")).getAsJsonArray("features").get(6).toString());
        JsonObject modifier = null;
        for (var e : out.entrySet()) if (e.getKey().startsWith("data/legacyconnector/forge/biome_modifier/")) modifier = json(e.getValue());
        assertEquals(JsonParser.parseString("""
                {"type": "legacyconnector:named_features_1165", "biome": "m:meadow",
                 "named": [{"step": 6, "at": 0, "feature": "m:vein"}, {"step": 6, "at": 2, "feature": "other:seam"}]}"""), modifier);
    }

    /** 1.17's growing plant is the layer's feature; its vegetation patch names a tag by the plain id and its plants as a configured feature. */
    @Test
    void growingPlantsAndVegetationPatchesOf1171() {
        String provider = "{\"type\":\"minecraft:simple_state_provider\",\"state\":{\"Name\":\"minecraft:moss_block\"}}";
        String plant = "{\"type\":\"minecraft:growing_plant\",\"config\":{\"height_distribution\":[{\"data\":3,\"weight\":1}],\"direction\":\"down\",\"body_provider\":"
                + provider + ",\"head_provider\":" + provider + ",\"allow_water\":false}}";
        String patch = "{\"type\":\"minecraft:vegetation_patch\",\"config\":{\"replaceable\":\"minecraft:moss_replaceable\",\"ground_state\":" + provider
                + ",\"vegetation_feature\":\"m:plant\",\"surface\":\"floor\",\"depth\":1,\"extra_bottom_block_chance\":0,\"vertical_range\":5,"
                + "\"vegetation_chance\":0.8,\"xz_radius\":4,\"extra_edge_column_chance\":0.3}}";
        Map<String, byte[]> m = new LinkedHashMap<>();
        m.put("data/m/worldgen/configured_feature/plant.json", plant.getBytes(StandardCharsets.UTF_8));
        m.put("data/m/worldgen/configured_feature/patch.json", patch.getBytes(StandardCharsets.UTF_8));
        Map<String, byte[]> out = Worldgen1165.applyAll(m, new DataConverter1201.Stats());
        JsonObject p = json(out.get("data/m/worldgen/configured_feature/plant.json"));
        assertEquals("legacyconnector:growing_plant_1171", p.get("type").getAsString());
        assertEquals("down", p.getAsJsonObject("config").get("direction").getAsString());
        JsonObject v = json(out.get("data/m/worldgen/configured_feature/patch.json"));
        assertEquals("minecraft:vegetation_patch", v.get("type").getAsString());
        assertEquals("#minecraft:moss_replaceable", v.getAsJsonObject("config").get("replaceable").getAsString());
        assertEquals(5, v.getAsJsonObject("config").get("vertical_range").getAsInt());
        // already in today's form: left alone
        Map<String, byte[]> again = Worldgen1165.applyAll(out, new DataConverter1201.Stats());
        assertEquals(v, json(again.get("data/m/worldgen/configured_feature/patch.json")));
    }
}
