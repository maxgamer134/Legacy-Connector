package org.kylepitcock.legacyconnector.loader.resource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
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
        assertEquals(39, mods.get(0).getAsJsonObject().getAsJsonObject("height").getAsJsonObject("max_inclusive").get("absolute").getAsInt());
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
        assertTrue(ores.contains("minecraft:ore_coal_upper") && ores.contains("minecraft:ore_coal_lower"), ores);
        // 1.16's vegetation (index 8) is 1.21's index 9, after the fluid springs
        assertTrue(steps.get(9).toString().contains("minecraft:patch_grass_plain"), steps.toString());
        String carvers = biome.getAsJsonObject("carvers").toString();
        assertTrue(carvers.contains("minecraft:cave"), carvers);
        assertFalse(carvers.contains("underwater"), carvers);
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
        assertTrue(treeMods.toString().contains("\"type\":\"minecraft:surface_water_depth_filter\",\"max_water_depth\":1"), treeMods.toString());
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

    @Test
    void modernJarsAreLeftAlone() {
        Map<String, byte[]> m = new LinkedHashMap<>();
        m.put("data/m/worldgen/configured_feature/ore.json", "{\"type\":\"minecraft:ore\",\"config\":{}}".getBytes(StandardCharsets.UTF_8));
        m.put("data/m/worldgen/placed_feature/ore.json", "{\"feature\":\"m:ore\",\"placement\":[]}".getBytes(StandardCharsets.UTF_8));
        assertTrue(Worldgen1165.applyAll(m, new DataConverter1201.Stats()) == m);
        assertNull(Worldgen1165.vanillaConfigured("minecraft:no_such_feature"));
    }
}
