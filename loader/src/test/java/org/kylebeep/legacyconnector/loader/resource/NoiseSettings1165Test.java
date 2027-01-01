package org.kylebeep.legacyconnector.loader.resource;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** The jar-wide pass: 1.16 noise settings take the depth, scale, climate and surfaces of the biomes their dimensions use. */
class NoiseSettings1165Test {
    private static final String SETTINGS = "{\"sea_level\":32,\"bedrock_floor_position\":0,\"bedrock_roof_position\":-10,"
            + "\"noise\":{\"density_factor\":1.0,\"density_offset\":-0.46875,\"size_horizontal\":1,\"size_vertical\":2,\"height\":128,"
            + "\"sampling\":{\"xz_scale\":1.0,\"y_scale\":1.0,\"xz_factor\":80.0,\"y_factor\":160.0},"
            + "\"top_slide\":{\"target\":-10,\"size\":3,\"offset\":0},\"bottom_slide\":{\"target\":15,\"size\":3,\"offset\":0}},"
            + "\"default_block\":{\"Name\":\"minecraft:netherrack\"},\"default_fluid\":{\"Name\":\"minecraft:lava\"},\"structures\":{\"structures\":{}}}";
    private static final String SANDY = "{\"depth\":0.45,\"scale\":0.3,\"surface_builder\":{\"type\":\"minecraft:default\",\"config\":{"
            + "\"top_material\":{\"Name\":\"minecraft:sand\"},\"under_material\":{\"Name\":\"minecraft:sandstone\"},"
            + "\"underwater_material\":{\"Name\":\"minecraft:gravel\"}}}}";
    private static final String HELL = "{\"depth\":0.1,\"scale\":0.2,\"surface_builder\":\"minecraft:nether\"}";

    private static Map<String, byte[]> jar(String source) {
        Map<String, byte[]> m = new LinkedHashMap<>();
        m.put("data/m/worldgen/noise_settings/other.json", SETTINGS.getBytes(StandardCharsets.UTF_8));
        m.put("data/m/worldgen/biome/sandy.json", SANDY.getBytes(StandardCharsets.UTF_8));
        m.put("data/m/worldgen/biome/hell.json", HELL.getBytes(StandardCharsets.UTF_8));
        m.put("data/m/dimension/other.json", ("{\"type\":\"m:other\",\"generator\":{\"type\":\"minecraft:noise\",\"seed\":0,"
                + "\"settings\":\"m:other\",\"biome_source\":" + source + "}}").getBytes(StandardCharsets.UTF_8));
        return m;
    }

    private static JsonObject json(byte[] b) {
        return JsonParser.parseString(new String(b, StandardCharsets.UTF_8)).getAsJsonObject();
    }

    /** The terrain function of a converted router: under 1.21's interpolation, a two hundredth of it, squeezed as 1.16 did. */
    private static JsonObject land(JsonObject router) {
        JsonObject squeeze = router.getAsJsonObject("final_density");
        assertEquals("minecraft:squeeze", squeeze.get("type").getAsString());
        JsonObject mul = squeeze.getAsJsonObject("argument");
        assertEquals(0.005, mul.getAsJsonObject("argument2").get("argument").getAsDouble());
        JsonObject interpolated = mul.getAsJsonObject("argument1");
        assertEquals("minecraft:interpolated", interpolated.get("type").getAsString());
        JsonObject land = interpolated.getAsJsonObject("argument");
        assertEquals("legacyconnector:noise_terrain_1165", land.get("type").getAsString());
        return land;
    }

    private static JsonObject land(Map<String, byte[]> out, String path) {
        return land(json(out.get(path)).getAsJsonObject("noise_router"));
    }

    private static final String OTHER = "data/m/worldgen/noise_settings/other.json";

    /** Issue 790: the noise's scales, slides and the generator's seed reach the terrain as the file has them. */
    @Test
    void theFilesNoiseAndSeedReachTheTerrain() {
        Map<String, byte[]> m = jar("{\"type\":\"minecraft:fixed\",\"biome\":\"m:sandy\"}");
        String dimension = new String(m.get("data/m/dimension/other.json"), StandardCharsets.UTF_8);
        m.put("data/m/dimension/other.json", dimension.replace("\"seed\":0", "\"seed\":2499632119333105140").getBytes(StandardCharsets.UTF_8));
        JsonObject land = land(NoiseSettings1165.applyAll(m, new DataConverter1201.Stats()), OTHER);
        assertEquals(2499632119333105140L, land.get("seed").getAsLong());
        JsonObject noise = json(SETTINGS.getBytes(StandardCharsets.UTF_8)).getAsJsonObject("noise");
        for (String k : new String[] {"sampling", "top_slide", "bottom_slide", "density_factor", "density_offset", "height", "size_horizontal",
                "size_vertical"}) {
            assertEquals(noise.get(k), land.get(k), k);
        }
        assertEquals(0, land.get("min_y").getAsInt());
        assertFalse(land.has("gradient_cells"));
    }

    /** 1.17's settings: their lowest cell and a gradient of always 32 cells; 1.16 did not read a min_y a file carried. */
    @Test
    void the117GradientIsKept() {
        Map<String, byte[]> m = jar("{\"type\":\"minecraft:fixed\",\"biome\":\"m:sandy\"}");
        String low = SETTINGS.replace("\"height\":128", "\"height\":128,\"min_y\":-64");
        m.put(OTHER, low.getBytes(StandardCharsets.UTF_8));
        assertEquals(0, land(NoiseSettings1165.applyAll(m, new DataConverter1201.Stats()), OTHER).get("min_y").getAsInt());
        m.put(OTHER, low.replace("{\"sea_level\"", "{\"aquifers_enabled\":false,\"sea_level\"").getBytes(StandardCharsets.UTF_8));
        JsonObject land = land(NoiseSettings1165.applyAll(m, new DataConverter1201.Stats()), OTHER);
        assertEquals(-64, land.get("min_y").getAsInt());
        assertEquals(32, land.get("gradient_cells").getAsInt());
    }

    /** Two dimensions on one settings file with their own seeds each keep their own land; with the same seed and biomes they share the file. */
    @Test
    void aSecondDimensionOnTheSameSettingsKeepsItsOwnSeed() {
        Map<String, byte[]> m = jar("{\"type\":\"minecraft:fixed\",\"biome\":\"m:sandy\"}");
        String dimension = new String(m.get("data/m/dimension/other.json"), StandardCharsets.UTF_8);
        m.put("data/m/dimension/same.json", dimension.getBytes(StandardCharsets.UTF_8));
        m.put("data/m/dimension/second.json", dimension.replace("\"seed\":0", "\"seed\":5").getBytes(StandardCharsets.UTF_8));
        Map<String, byte[]> out = NoiseSettings1165.applyAll(m, new DataConverter1201.Stats());
        assertEquals("m:other", json(out.get("data/m/dimension/same.json")).getAsJsonObject("generator").get("settings").getAsString());
        assertEquals("m:legacy_1165/second", json(out.get("data/m/dimension/second.json")).getAsJsonObject("generator").get("settings").getAsString());
        assertEquals(0, land(out, OTHER).get("seed").getAsLong());
        assertEquals(5, land(out, "data/m/worldgen/noise_settings/legacy_1165/second.json").get("seed").getAsLong());
    }

    @Test
    void multiNoiseDimensionGetsClimateNoisesAndPerColumnTerrain() {
        DataConverter1201.Stats stats = new DataConverter1201.Stats();
        Map<String, byte[]> out = NoiseSettings1165.applyAll(jar("{\"type\":\"minecraft:multi_noise\",\"seed\":77,"
                + "\"altitude_noise\":{\"firstOctave\":-7,\"amplitudes\":[1.0,1.0]},\"biomes\":["
                + "{\"biome\":\"m:sandy\",\"parameters\":{\"altitude\":0.0,\"weirdness\":0.1,\"offset\":0.0,\"temperature\":0.1,\"humidity\":-0.1}},"
                + "{\"biome\":\"m:hell\",\"parameters\":{\"altitude\":-0.5,\"weirdness\":0.0,\"offset\":0.0,\"temperature\":-0.1,\"humidity\":-0.7}}]}"),
                stats);
        assertEquals(1, stats.counts.get("noise_settings_approximated"));
        assertEquals(1, stats.counts.get("noise_settings_biome_terrain"));
        String settings = new String(out.get("data/m/worldgen/noise_settings/other.json"), StandardCharsets.UTF_8);
        assertFalse(NoiseSettings1165.isOld(JsonParser.parseString(settings).getAsJsonObject()));
        // 1.16's own column code on the file's values, finding the biomes by the source's climate noises: the seed of the source plus 0 to 3
        JsonObject router = JsonParser.parseString(settings).getAsJsonObject().getAsJsonObject("noise_router");
        JsonObject terrain = land(router).getAsJsonObject("terrain");
        assertEquals("multi_noise", terrain.get("source").getAsString());
        assertEquals(4, terrain.getAsJsonArray("climate").size());
        String[] fields = {"temperature", "vegetation", "continents", "ridges"};
        for (int i = 0; i < 4; i++) {
            JsonObject climate = router.getAsJsonObject(fields[i]).getAsJsonObject("argument");
            assertEquals("legacyconnector:climate_noise_1165", climate.get("type").getAsString());
            assertEquals(77, climate.get("seed").getAsLong());
            assertEquals(i, climate.get("add").getAsInt());
            assertEquals(-7, climate.getAsJsonObject("noise").get("firstOctave").getAsInt());
        }
        // sand over sandstone for the sandy biome; the hell biome keeps 1.16's nether pattern (soul sand and gravel layers)
        assertTrue(settings.contains("\"biome_is\":[\"m:sandy\"]"), settings);
        assertTrue(settings.contains("minecraft:sandstone"), settings);
        assertTrue(settings.contains("\"biome_is\":[\"m:hell\"]"), settings);
        assertTrue(settings.contains("minecraft:soul_sand_layer"), settings);
        JsonObject source = json(out.get("data/m/dimension/other.json")).getAsJsonObject("generator").getAsJsonObject("biome_source");
        JsonObject first = source.getAsJsonArray("biomes").get(0).getAsJsonObject().getAsJsonObject("parameters");
        assertEquals(0.1, first.get("temperature").getAsDouble(), 1e-6);
        assertEquals(-0.1, first.get("humidity").getAsDouble(), 1e-6);
        assertEquals(0.0, first.get("continentalness").getAsDouble(), 1e-6);
    }

    @Test
    void fixedDimensionUsesItsBiomesHeight() {
        DataConverter1201.Stats stats = new DataConverter1201.Stats();
        Map<String, byte[]> out = NoiseSettings1165.applyAll(jar("{\"type\":\"minecraft:fixed\",\"biome\":\"m:sandy\"}"), stats);
        JsonObject biome = land(out, OTHER).getAsJsonObject("terrain").getAsJsonArray("biomes").get(0).getAsJsonObject();
        assertEquals(0.45F, biome.get("depth").getAsFloat());
        assertEquals(0.3F, biome.get("scale").getAsFloat());
        assertNull(stats.counts.get("noise_settings_biome_terrain"));
    }

    @Test
    void settingsWrittenIntoTheDimensionAreConvertedInPlace() {
        Map<String, byte[]> m = new LinkedHashMap<>();
        m.put("data/m/worldgen/biome/sandy.json", SANDY.getBytes(StandardCharsets.UTF_8));
        m.put("data/m/dimension/other.json", ("{\"type\":\"m:other\",\"generator\":{\"type\":\"minecraft:noise\",\"seed\":0,"
                + "\"settings\":" + SETTINGS + ",\"biome_source\":{\"type\":\"minecraft:fixed\",\"biome\":\"m:sandy\"}}}").getBytes(StandardCharsets.UTF_8));
        DataConverter1201.Stats stats = new DataConverter1201.Stats();
        Map<String, byte[]> out = NoiseSettings1165.applyAll(m, stats);
        JsonObject settings = json(out.get("data/m/dimension/other.json")).getAsJsonObject("generator").getAsJsonObject("settings");
        assertTrue(settings.has("noise_router"), settings.toString());
        assertFalse(NoiseSettings1165.isOld(settings));
        assertEquals(1, stats.counts.get("noise_settings_approximated"));
    }

    @Test
    void biomeStartsBecomeStructureTagsTheDimensionAllows() {
        Map<String, byte[]> m = jar("{\"type\":\"minecraft:fixed\",\"biome\":\"m:sandy\"}");
        // the dimension lists desert pyramids only; the biome starts a pyramid and a village
        m.put("data/m/worldgen/noise_settings/other.json", SETTINGS.replace("\"structures\":{\"structures\":{}}",
                "\"structures\":{\"structures\":{\"minecraft:desert_pyramid\":{\"spacing\":32,\"separation\":8,\"salt\":14357617}}}")
                .getBytes(StandardCharsets.UTF_8));
        m.put("data/m/worldgen/biome/sandy.json", SANDY.replace("{\"depth\"", "{\"starts\":[\"minecraft:desert_pyramid\",\"minecraft:village_desert\"],\"depth\"")
                .getBytes(StandardCharsets.UTF_8));
        Map<String, byte[]> out = NoiseSettings1165.applyAll(m, new DataConverter1201.Stats());
        JsonObject pyramid = json(out.get("data/minecraft/tags/worldgen/biome/has_structure/desert_pyramid.json"));
        assertEquals("m:sandy", pyramid.getAsJsonArray("values").get(0).getAsString());
        assertFalse(pyramid.get("replace").getAsBoolean());
        assertNull(out.get("data/minecraft/tags/worldgen/biome/has_structure/village_desert.json"));
        // a biome in no converted dimension (the overworld places it) keeps all its vanilla starts
        Map<String, byte[]> lone = new LinkedHashMap<>();
        lone.put("data/m/worldgen/biome/sandy.json", SANDY.replace("{\"depth\"", "{\"starts\":[\"minecraft:village_desert\"],\"depth\"")
                .getBytes(StandardCharsets.UTF_8));
        assertNotNull(NoiseSettings1165.applyAll(lone, new DataConverter1201.Stats()).get("data/minecraft/tags/worldgen/biome/has_structure/village_desert.json"));
    }

    @Test
    void aModStructureStartedByBiomesGetsTheirTagWhateverTheDimensionLists() {
        Map<String, byte[]> m = jar("{\"type\":\"minecraft:fixed\",\"biome\":\"m:sandy\"}");
        // the dimension's settings list no structure (the mod adds its own in code at world load); the biome starts the mod's structure
        m.put("data/m/worldgen/biome/sandy.json", SANDY.replace("{\"depth\"", "{\"starts\":[\"m:configured_tower\"],\"depth\"")
                .getBytes(StandardCharsets.UTF_8));
        DataConverter1201.Stats stats = new DataConverter1201.Stats();
        Map<String, byte[]> out = NoiseSettings1165.applyAll(m, stats);
        JsonObject tag = json(out.get("data/m/tags/worldgen/biome/has_structure/configured_tower.json"));
        JsonObject entry = tag.getAsJsonArray("values").get(0).getAsJsonObject();
        assertEquals("m:sandy", entry.get("id").getAsString());
        assertFalse(entry.get("required").getAsBoolean());
        assertFalse(tag.get("replace").getAsBoolean());
        assertEquals(1, stats.counts.get("structure_starts_tagged_mod"));
    }

    @Test
    void aModGeneratorsOwnStructureSettingsGiveTheirGridsToo() {
        Map<String, byte[]> m = new java.util.LinkedHashMap<>();
        m.put("data/m/dimension/hive.json", ("{\"type\":\"m:hive\",\"generator\":{\"type\":\"m:own_generator\",\"biome_source\":{\"type\":\"m:source\"},"
                + "\"settings\":{\"structures\":{\"m:cave_room\":{\"spacing\":3,\"separation\":1,\"salt\":722299384}}}}}").getBytes(StandardCharsets.UTF_8));
        m.put("data/m/worldgen/biome/sandy.json", SANDY.replace("{\"depth\"", "{\"starts\":[\"m:cave_room\"],\"depth\"")
                .getBytes(StandardCharsets.UTF_8));
        Map<String, byte[]> out = NoiseSettings1165.applyAll(m, new DataConverter1201.Stats());
        JsonObject placement = json(out.get("data/m/worldgen/structure_set/cave_room.json")).getAsJsonObject("placement");
        assertEquals(3, placement.get("spacing").getAsInt());
        assertEquals(1, placement.get("separation").getAsInt());
        // the mod's generator settings stay as they were
        assertTrue(new String(out.get("data/m/dimension/hive.json"), StandardCharsets.UTF_8).contains("m:own_generator"));
    }

    @Test
    void aModGeneratorsOwnStructuresFieldGivesItsGrids() {
        Map<String, byte[]> m = new java.util.LinkedHashMap<>();
        m.put("data/m/dimension/hive.json", ("{\"type\":\"m:hive\",\"generator\":{\"type\":\"m:own_generator\",\"biome_source\":{\"type\":\"m:source\"},"
                + "\"structures\":{\"structures\":{\"m:stream\":{\"spacing\":8,\"separation\":6,\"salt\":938497222}}}}}").getBytes(StandardCharsets.UTF_8));
        m.put("data/m/worldgen/biome/sandy.json", SANDY.replace("{\"depth\"", "{\"starts\":[\"m:stream\"],\"depth\"")
                .getBytes(StandardCharsets.UTF_8));
        Map<String, byte[]> out = NoiseSettings1165.applyAll(m, new DataConverter1201.Stats());
        assertEquals(8, json(out.get("data/m/worldgen/structure_set/stream.json")).getAsJsonObject("placement").get("spacing").getAsInt());
    }

    @Test
    void aModStructureGridInTheDimensionSettingsBecomesItsStructureSet() {
        Map<String, byte[]> m = jar("{\"type\":\"minecraft:fixed\",\"biome\":\"m:sandy\"}");
        m.put("data/m/worldgen/noise_settings/other.json", SETTINGS.replace("\"structures\":{\"structures\":{}}",
                "\"structures\":{\"structures\":{\"m:tower\":{\"spacing\":20,\"separation\":6,\"salt\":1637078000},"
                        + "\"m:unstarted\":{\"spacing\":9,\"separation\":2,\"salt\":5}}}").getBytes(StandardCharsets.UTF_8));
        m.put("data/m/worldgen/biome/sandy.json", SANDY.replace("{\"depth\"", "{\"starts\":[\"m:tower\"],\"depth\"")
                .getBytes(StandardCharsets.UTF_8));
        Map<String, byte[]> out = NoiseSettings1165.applyAll(m, new DataConverter1201.Stats());
        JsonObject set = json(out.get("data/m/worldgen/structure_set/tower.json"));
        assertEquals("m:tower", set.getAsJsonArray("structures").get(0).getAsJsonObject().get("structure").getAsString());
        JsonObject placement = set.getAsJsonObject("placement");
        assertEquals("minecraft:random_spread", placement.get("type").getAsString());
        assertEquals(20, placement.get("spacing").getAsInt());
        assertEquals(6, placement.get("separation").getAsInt());
        assertEquals(1637078000, placement.get("salt").getAsInt());
        // a grid for a structure no biome starts under that id: no set
        assertNull(out.get("data/m/worldgen/structure_set/unstarted.json"));
    }

    @Test
    void aDimensionsOwnGridsForVanillaStructuresAreWrittenBesideIt() {
        Map<String, byte[]> m = jar("{\"type\":\"minecraft:fixed\",\"biome\":\"m:sandy\"}");
        m.put("data/m/worldgen/noise_settings/other.json", SETTINGS.replace("\"structures\":{\"structures\":{}}",
                "\"structures\":{\"stronghold\":{\"distance\":0,\"spread\":0,\"count\":0},\"structures\":{"
                        + "\"minecraft:monument\":{\"spacing\":10,\"separation\":5,\"salt\":10387313},"
                        + "\"minecraft:village\":{\"spacing\":32,\"separation\":8,\"salt\":10387312},"
                        + "\"m:tower\":{\"spacing\":20,\"separation\":6,\"salt\":1}}}").getBytes(StandardCharsets.UTF_8));
        DataConverter1201.Stats stats = new DataConverter1201.Stats();
        Map<String, byte[]> out = NoiseSettings1165.applyAll(m, stats);
        JsonObject grids = json(out.get("data/m/" + NoiseSettings1165.VANILLA_GRIDS_FOLDER + "/other.json"));
        assertEquals(10, grids.getAsJsonObject("minecraft:monument").get("spacing").getAsInt());
        assertEquals(5, grids.getAsJsonObject("minecraft:monument").get("separation").getAsInt());
        assertEquals(0, grids.getAsJsonObject("minecraft:stronghold").get("count").getAsInt());
        // 1.16's own village grid keeps 1.21's; a mod structure's grid is written as given (its set may have another dimension's grid)
        assertNull(grids.get("minecraft:village"));
        assertEquals(20, grids.getAsJsonObject("m:tower").get("spacing").getAsInt());
        // settings that keep every 1.16 grid write nothing
        assertNull(NoiseSettings1165.applyAll(jar("{\"type\":\"minecraft:fixed\",\"biome\":\"m:sandy\"}"), new DataConverter1201.Stats())
                .get("data/m/" + NoiseSettings1165.VANILLA_GRIDS_FOLDER + "/other.json"));
    }

    @Test
    void erodedBadlandsAndFrozenOceanBiomesJoinTheSurfaceExtensionTags() {
        Map<String, byte[]> m = new LinkedHashMap<>();
        m.put("data/m/worldgen/biome/hoodoos.json", "{\"depth\":0.1,\"scale\":0.2,\"surface_builder\":\"minecraft:eroded_badlands\"}".getBytes(StandardCharsets.UTF_8));
        m.put("data/m/worldgen/biome/icy.json", ("{\"depth\":-1.0,\"scale\":0.1,\"surface_builder\":{\"type\":\"minecraft:frozen_ocean\",\"config\":{"
                + "\"top_material\":{\"Name\":\"minecraft:grass_block\"},\"under_material\":{\"Name\":\"minecraft:dirt\"},"
                + "\"underwater_material\":{\"Name\":\"minecraft:gravel\"}}}}").getBytes(StandardCharsets.UTF_8));
        m.put("data/m/worldgen/biome/sandy.json", SANDY.getBytes(StandardCharsets.UTF_8));
        Map<String, byte[]> out = NoiseSettings1165.applyAll(m, new DataConverter1201.Stats());
        JsonObject eroded = json(out.get("data/legacyconnector/tags/worldgen/biome/surface_1165/eroded_badlands.json"));
        assertEquals(1, eroded.getAsJsonArray("values").size());
        assertEquals("m:hoodoos", eroded.getAsJsonArray("values").get(0).getAsJsonObject().get("id").getAsString());
        assertFalse(eroded.getAsJsonArray("values").get(0).getAsJsonObject().get("required").getAsBoolean());
        JsonObject frozen = json(out.get("data/legacyconnector/tags/worldgen/biome/surface_1165/frozen_ocean.json"));
        assertEquals("m:icy", frozen.getAsJsonArray("values").get(0).getAsJsonObject().get("id").getAsString());
    }

    /** 1.16's badlands builder ends after 15 blocks of a column, which no surface rule can say: its own code lays the ground, the rule stands behind it. */
    @Test
    void theBadlandsBuildersRunTheirOwnCode() {
        for (String builder : new String[] {"badlands", "wooded_badlands", "eroded_badlands"}) {
            Map<String, byte[]> m = jar("{\"type\":\"minecraft:fixed\",\"biome\":\"m:sandy\"}");
            m.put("data/m/worldgen/biome/sandy.json", ("{\"depth\":0.1,\"scale\":0.2,\"surface_builder\":\"minecraft:" + builder + "\"}")
                    .getBytes(StandardCharsets.UTF_8));
            JsonObject first = json(NoiseSettings1165.applyAll(m, new DataConverter1201.Stats()).get(OTHER)).getAsJsonObject("surface_rule")
                    .getAsJsonArray("sequence").get(0).getAsJsonObject();
            assertEquals("[\"m:sandy\"]", first.getAsJsonObject("if_true").get("biome_is").toString());
            assertEquals("legacyconnector:column_biome_1165", first.getAsJsonObject("if_true").get("type").getAsString());
            JsonObject rule = first.getAsJsonObject("then_run");
            assertEquals("legacyconnector:surface_builder_1165", rule.get("type").getAsString(), builder);
            assertEquals("minecraft:" + builder, rule.get("builder").getAsString());
            assertEquals("minecraft:white_terracotta", rule.getAsJsonObject("under").get("Name").getAsString());
            assertEquals("minecraft:netherrack", rule.getAsJsonObject("default_block").get("Name").getAsString());
            assertEquals(32, rule.get("sea_level").getAsInt());
            assertEquals(0, rule.getAsJsonObject("bedrock").get("floor").getAsInt());
        }
    }

    /** The builder raises the pillars itself there, so the game must not raise its own as well: no tag, and its own biome gets 1.16's builder too. */
    @Test
    void pillarsAreRaisedOnce() {
        Map<String, byte[]> m = jar("{\"type\":\"minecraft:fixed\",\"biome\":\"m:sandy\"}");
        m.put("data/m/worldgen/biome/sandy.json", "{\"depth\":0.1,\"scale\":0.2,\"surface_builder\":\"minecraft:eroded_badlands\"}".getBytes(StandardCharsets.UTF_8));
        assertNull(NoiseSettings1165.applyAll(m, new DataConverter1201.Stats()).get("data/legacyconnector/tags/worldgen/biome/surface_1165/eroded_badlands.json"));
        Map<String, byte[]> shipped = jar("{\"type\":\"minecraft:fixed\",\"biome\":\"minecraft:eroded_badlands\"}");
        shipped.put("data/minecraft/worldgen/biome/eroded_badlands.json",
                "{\"depth\":0.1,\"scale\":0.2,\"surface_builder\":\"minecraft:eroded_badlands\"}".getBytes(StandardCharsets.UTF_8));
        String games = new String(NoiseSettings1165.applyAll(shipped, new DataConverter1201.Stats()).get(OTHER), StandardCharsets.UTF_8);
        assertTrue(games.contains("\"builder\":\"minecraft:eroded_badlands\""), games);
        assertFalse(games.contains("\"minecraft:biome\""), "1.16 asked for the biome once per column: " + games);
    }

    /** The game's own ground and a plain one keep their rules. */
    @Test
    void theOtherGameBuildersKeepTheirRules() {
        for (String builder : new String[] {"grass", "nether"}) {
            Map<String, byte[]> m = jar("{\"type\":\"minecraft:fixed\",\"biome\":\"m:sandy\"}");
            m.put("data/m/worldgen/biome/sandy.json", ("{\"depth\":0.1,\"scale\":0.2,\"surface_builder\":\"minecraft:" + builder + "\"}")
                    .getBytes(StandardCharsets.UTF_8));
            String settings = new String(NoiseSettings1165.applyAll(m, new DataConverter1201.Stats()).get(OTHER), StandardCharsets.UTF_8);
            assertFalse(settings.contains("legacyconnector:surface_builder_1165"), builder);
        }
    }

    @Test
    void badlandsBuilderKeepsItsBands() {
        Map<String, byte[]> m = jar("{\"type\":\"minecraft:fixed\",\"biome\":\"m:sandy\"}");
        m.put("data/m/worldgen/biome/sandy.json", "{\"depth\":0.1,\"scale\":0.2,\"surface_builder\":\"minecraft:badlands\"}".getBytes(StandardCharsets.UTF_8));
        String settings = new String(NoiseSettings1165.applyAll(m, new DataConverter1201.Stats()).get("data/m/worldgen/noise_settings/other.json"),
                StandardCharsets.UTF_8);
        assertTrue(settings.contains("minecraft:bandlands"), settings);
        assertTrue(settings.contains("minecraft:red_sand"), settings);
    }

    @Test
    void aModsOwnSurfaceBuilderRunsAtRunTimeWithTheDefaultPatternBehind() {
        Map<String, byte[]> m = jar("{\"type\":\"minecraft:fixed\",\"biome\":\"m:sandy\"}");
        m.put("data/m/worldgen/biome/sandy.json", ("{\"depth\":0.1,\"scale\":0.2,\"surface_builder\":{\"type\":\"m:plateau\",\"config\":{"
                + "\"top_material\":{\"Name\":\"minecraft:podzol\"},\"under_material\":{\"Name\":\"minecraft:dirt\"},"
                + "\"underwater_material\":{\"Name\":\"minecraft:gravel\"}}}}").getBytes(StandardCharsets.UTF_8));
        String settings = new String(NoiseSettings1165.applyAll(m, new DataConverter1201.Stats()).get("data/m/worldgen/noise_settings/other.json"),
                StandardCharsets.UTF_8);
        assertTrue(settings.contains("\"type\":\"legacyconnector:surface_builder_1165\",\"default_block\""), settings);
        assertTrue(settings.contains("\"builder\":\"m:plateau\""), settings);
        assertTrue(settings.indexOf("m:plateau") < settings.indexOf("minecraft:stone_depth"), settings);   // fallback pattern after it
    }

    @Test
    void aBiomeBuiltInCodeGetsItsHeightAtRunTime() {
        Map<String, byte[]> m = jar("{\"type\":\"minecraft:fixed\",\"biome\":\"m:from_code\"}");
        DataConverter1201.Stats stats = new DataConverter1201.Stats();
        String settings = new String(NoiseSettings1165.applyAll(m, stats).get("data/m/worldgen/noise_settings/other.json"), StandardCharsets.UTF_8);
        assertTrue(settings.contains("\"biome\":\"m:from_code\""), settings);
        assertTrue(settings.contains("\"biomes\":[{\"biome\":\"m:from_code\"}]"), settings);   // no depth or scale: read at run time
        assertEquals(1, stats.counts.get("noise_settings_biome_terrain_from_code"));
        // and its surface from the builder its code gave it
        assertTrue(settings.contains("legacyconnector:surface_builder_1165"), settings);
        assertFalse(settings.contains("\"builder\""), settings);
        // the builder's columns come with their bedrock, which 1.16 put down after the surface: before the bedrock rule
        assertTrue(settings.contains("\"bedrock\":{\"floor\":0}"), settings);
        assertTrue(settings.indexOf("legacyconnector:surface_builder_1165") < settings.indexOf("minecraft:bedrock_floor"), settings);
    }

    /** A mod's own biome source: 1.16 asked the biome of each column for its builder, whichever biomes the source gives. */
    @Test
    void aModsBiomeSourceLeavesTheBuilderToTheBiomeOfTheColumn() {
        JsonObject rule = json(NoiseSettings1165.applyAll(jar("{\"type\":\"m:own\"}"), new DataConverter1201.Stats()).get(OTHER)).getAsJsonObject("surface_rule");
        JsonObject first = rule.getAsJsonArray("sequence").get(0).getAsJsonObject();
        assertEquals("legacyconnector:surface_builder_1165", first.get("type").getAsString(), "no biome condition before it");
        assertFalse(first.has("builder"));
        assertEquals(0, first.getAsJsonObject("bedrock").get("floor").getAsInt());
        assertEquals("minecraft:netherrack", first.getAsJsonObject("default_block").get("Name").getAsString());
    }

    /** A biome file may name a configured surface builder that only the mod's code registered. */
    @Test
    void aBuilderTheFilesDoNotHaveIsAskedAtRunTime() {
        Map<String, byte[]> m = jar("{\"type\":\"minecraft:fixed\",\"biome\":\"m:sandy\"}");
        m.put("data/m/worldgen/biome/sandy.json", "{\"depth\":0.1,\"scale\":0.2,\"surface_builder\":\"m:from_code\"}".getBytes(StandardCharsets.UTF_8));
        JsonObject first = json(NoiseSettings1165.applyAll(m, new DataConverter1201.Stats()).get(OTHER)).getAsJsonObject("surface_rule")
                .getAsJsonArray("sequence").get(0).getAsJsonObject();
        assertEquals("[\"m:sandy\"]", first.getAsJsonObject("if_true").get("biome_is").toString());
        assertEquals("legacyconnector:surface_builder_1165", first.getAsJsonObject("then_run").get("type").getAsString());
    }

    @Test
    void settingsNoDimensionNamesAreLeftToTheFileConversion() {
        Map<String, byte[]> m = new LinkedHashMap<>();
        m.put("data/m/worldgen/noise_settings/other.json", SETTINGS.getBytes(StandardCharsets.UTF_8));
        DataConverter1201.Stats stats = new DataConverter1201.Stats();
        Map<String, byte[]> out = NoiseSettings1165.applyAll(m, stats);
        assertArrayEquals(SETTINGS.getBytes(StandardCharsets.UTF_8), out.get("data/m/worldgen/noise_settings/other.json"));
        assertTrue(stats.counts.isEmpty());
    }

    /** Loss row 51: 1.16's random density offset enters the gradient, through the terrain function. */
    @Test
    void randomDensityOffsetIsCarried() {
        Map<String, byte[]> m = jar("{\"type\":\"minecraft:fixed\",\"biome\":\"m:sandy\"}");
        assertFalse(land(NoiseSettings1165.applyAll(m, new DataConverter1201.Stats()), OTHER).has("random_density_offset"));
        String with = SETTINGS.replace("\"density_factor\":1.0", "\"density_factor\":0.5,\"random_density_offset\":true,\"simplex_surface_noise\":true");
        m.put(OTHER, with.getBytes(StandardCharsets.UTF_8));
        JsonObject land = land(NoiseSettings1165.applyAll(m, new DataConverter1201.Stats()), OTHER);
        assertTrue(land.get("random_density_offset").getAsBoolean());
        assertTrue(land.get("simplex_surface_noise").getAsBoolean());
        assertEquals(0.5, land.get("density_factor").getAsDouble());
    }
}
