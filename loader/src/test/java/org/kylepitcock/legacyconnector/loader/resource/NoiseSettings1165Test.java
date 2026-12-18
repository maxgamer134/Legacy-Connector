package org.kylepitcock.legacyconnector.loader.resource;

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

    @Test
    void multiNoiseDimensionGetsClimateNoisesAndPerColumnTerrain() {
        DataConverter1201.Stats stats = new DataConverter1201.Stats();
        Map<String, byte[]> out = NoiseSettings1165.applyAll(jar("{\"type\":\"minecraft:multi_noise\",\"seed\":0,"
                + "\"altitude_noise\":{\"firstOctave\":-7,\"amplitudes\":[1.0,1.0]},\"biomes\":["
                + "{\"biome\":\"m:sandy\",\"parameters\":{\"altitude\":0.0,\"weirdness\":0.1,\"offset\":0.0,\"temperature\":0.1,\"humidity\":-0.1}},"
                + "{\"biome\":\"m:hell\",\"parameters\":{\"altitude\":-0.5,\"weirdness\":0.0,\"offset\":0.0,\"temperature\":-0.1,\"humidity\":-0.7}}]}"),
                stats);
        assertEquals(1, stats.counts.get("noise_settings_approximated"));
        assertEquals(1, stats.counts.get("noise_settings_biome_terrain"));
        String settings = new String(out.get("data/m/worldgen/noise_settings/other.json"), StandardCharsets.UTF_8);
        assertFalse(NoiseSettings1165.isOld(JsonParser.parseString(settings).getAsJsonObject()));
        assertTrue(settings.contains("legacyconnector:terrain_1165"), settings);
        assertTrue(settings.contains("\"noise\":\"m:legacy_1165/other/temperature\""), settings);
        // sand over sandstone for the sandy biome; the hell biome keeps 1.16's nether pattern (soul sand and gravel layers)
        assertTrue(settings.contains("\"biome_is\":[\"m:sandy\"]"), settings);
        assertTrue(settings.contains("minecraft:sandstone"), settings);
        assertTrue(settings.contains("\"biome_is\":[\"m:hell\"]"), settings);
        assertTrue(settings.contains("minecraft:soul_sand_layer"), settings);
        for (String k : new String[] {"temperature", "humidity", "altitude", "weirdness"}) {
            assertTrue(out.containsKey("data/m/worldgen/noise/legacy_1165/other/" + k + ".json"), k);
        }
        JsonObject source = json(out.get("data/m/dimension/other.json")).getAsJsonObject("generator").getAsJsonObject("biome_source");
        JsonObject first = source.getAsJsonArray("biomes").get(0).getAsJsonObject().getAsJsonObject("parameters");
        assertEquals(0.1, first.get("temperature").getAsDouble(), 1e-6);
        assertEquals(-0.1, first.get("humidity").getAsDouble(), 1e-6);
        assertEquals(0.0, first.get("continentalness").getAsDouble(), 1e-6);
    }

    @Test
    void fixedDimensionUsesItsBiomesHeightAsConstants() {
        DataConverter1201.Stats stats = new DataConverter1201.Stats();
        Map<String, byte[]> out = NoiseSettings1165.applyAll(jar("{\"type\":\"minecraft:fixed\",\"biome\":\"m:sandy\"}"), stats);
        String settings = new String(out.get("data/m/worldgen/noise_settings/other.json"), StandardCharsets.UTF_8);
        assertFalse(settings.contains("terrain_1165"), settings);
        // 96 / (0.3 * 0.9 + 0.1) and (0.45 * 0.5 - 0.125) * 0.265625, as 1.16 computed them for one biome
        assertTrue(settings.contains(String.valueOf(96.0 / (0.3F * 0.9F + 0.1F))), settings);
        assertTrue(settings.contains(String.valueOf((0.45F * 0.5F - 0.125F) * 0.265625)), settings);
        assertTrue(settings.contains("minecraft:quarter_negative"), settings);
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
        assertTrue(settings.contains("legacyconnector:terrain_1165"), settings);
        assertTrue(settings.contains("\"biomes\":[{\"biome\":\"m:from_code\"}]"), settings);   // no depth or scale: read at run time
        assertEquals(1, stats.counts.get("noise_settings_biome_terrain_from_code"));
        // and its surface from the builder its code gave it
        assertTrue(settings.contains("legacyconnector:surface_builder_1165"), settings);
        assertFalse(settings.contains("\"builder\""), settings);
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
}
