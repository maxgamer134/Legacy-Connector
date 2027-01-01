package org.kylebeep.legacyconnector.v1_16_5;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.loader.resource.DataConverter1201;

/** A 1.16 noise_settings file, approximated by the loader's data converter, decodes as a 1.21.1 {@code NoiseGeneratorSettings}. */
class NoiseSettings1165DecodeTest {
    @BeforeAll static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        // the layer's surface rule type and its density functions for 1.16's terrain and climate
        register(net.minecraft.core.registries.BuiltInRegistries.MATERIAL_RULE, "surface_builder_1165",
                org.kylebeep.legacyconnector.v1_16_5.world.LegacySurfaceRule1165.CODEC);
        register(net.minecraft.core.registries.BuiltInRegistries.MATERIAL_CONDITION, "column_biome_1165",
                org.kylebeep.legacyconnector.v1_16_5.world.ColumnBiomeCondition1165.CODEC);
        register(net.minecraft.core.registries.BuiltInRegistries.DENSITY_FUNCTION_TYPE, "noise_terrain_1165",
                org.kylebeep.legacyconnector.v1_16_5.world.TerrainFunction1165.CODEC);
        register(net.minecraft.core.registries.BuiltInRegistries.DENSITY_FUNCTION_TYPE, "climate_noise_1165",
                org.kylebeep.legacyconnector.v1_16_5.world.ClimateNoise1165.CODEC);
    }

    /** As the layer's deferred register adds a type in the game (another test of the same run may have added it already). */
    private static <T> void register(net.minecraft.core.Registry<com.mojang.serialization.MapCodec<? extends T>> registry, String name,
            com.mojang.serialization.MapCodec<? extends T> codec) throws Exception {
        var id = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("legacyconnector", name);
        if (registry.containsKey(id)) return;
        var frozen = net.minecraft.core.MappedRegistry.class.getDeclaredField("frozen");
        frozen.setAccessible(true);
        frozen.set(registry, false);
        net.minecraft.core.Registry.register(registry, id, codec);
        registry.freeze();
    }

    private static final String VOID_ISLANDS = """
            {"bedrock_roof_position":-10,"bedrock_floor_position":-10,"sea_level":0,"disable_mob_generation":true,
             "structures":{"structures":{"minecraft:igloo":{"spacing":32,"separation":8,"salt":14357618}}},
             "noise":{"island_noise_override":true,"density_factor":0.0,"density_offset":0.0,"simplex_surface_noise":true,
              "bottom_slide":{"target":-30,"size":7,"offset":1},"size_horizontal":2,"size_vertical":1,"height":128,
              "sampling":{"xz_scale":2.0,"y_scale":1.0,"xz_factor":80.0,"y_factor":160.0},"top_slide":{"target":-3000,"size":64,"offset":-46}},
             "default_block":{"Name":"minecraft:air"},"default_fluid":{"Name":"minecraft:air"}}""";

    private static final String OVERWORLD_LIKE = """
            {"bedrock_roof_position":-10,"bedrock_floor_position":0,"sea_level":63,"disable_mob_generation":false,
             "noise":{"density_factor":1.0,"density_offset":-0.46875,"bottom_slide":{"target":-30,"size":0,"offset":0},
              "size_horizontal":1,"size_vertical":2,"height":256,"sampling":{"xz_scale":0.9999999814507745,"y_scale":0.9999999814507745,
              "xz_factor":80.0,"y_factor":160.0},"top_slide":{"target":-10,"size":3,"offset":0},"random_density_offset":true},
             "default_block":{"Name":"minecraft:stone"},"default_fluid":{"Name":"minecraft:water","Properties":{"level":"0"}}}""";

    private static NoiseGeneratorSettings decode(String json) {
        DataConverter1201.Stats stats = new DataConverter1201.Stats();
        List<DataConverter1201.Out> outs = DataConverter1201.convert("data/m/worldgen/noise_settings/n.json", json.getBytes(StandardCharsets.UTF_8), stats);
        assertEquals(1, outs.size());
        assertEquals(1, stats.counts.getOrDefault("noise_settings_approximated", 0), stats.toString());
        JsonElement converted = JsonParser.parseString(new String(outs.get(0).data(), StandardCharsets.UTF_8));
        return NoiseGeneratorSettings.DIRECT_CODEC.parse(JsonOps.INSTANCE, converted).getOrThrow(m -> new AssertionError(m + "\n" + converted));
    }

    @Test
    void floatingIslandsOfAirDecode() {
        NoiseGeneratorSettings s = decode(VOID_ISLANDS);
        assertEquals(0, s.seaLevel());
        assertTrue(s.disableMobGeneration());
        assertEquals(128, s.noiseSettings().height());
        assertTrue(s.defaultBlock().isAir());
    }

    @Test
    void overworldLikeSettingsDecodeWithTheirShape() {
        NoiseGeneratorSettings s = decode(OVERWORLD_LIKE);
        assertEquals(63, s.seaLevel());
        assertEquals(0, s.noiseSettings().minY());
        assertEquals(256, s.noiseSettings().height());
        assertEquals(Blocks.STONE, s.defaultBlock().getBlock());
        assertFalse(s.aquifersEnabled());
        assertTrue(s.useLegacyRandomSource());
        // 1.16's surface for a plain biome: about y 65 (gradient + depth term) * scale term crosses zero there
        var initial = s.noiseRouter().initialDensityWithoutJaggedness();
        assertTrue(initial.compute(new net.minecraft.world.level.levelgen.DensityFunction.SinglePointContext(0, 58, 0)) > 0);
        assertTrue(initial.compute(new net.minecraft.world.level.levelgen.DensityFunction.SinglePointContext(0, 72, 0)) < 0);
    }

    /** Every 1.16 builder type's surface rule (SurfaceRules1165) decodes as a 1.21.1 surface rule. */
    @Test
    void everySurfaceBuilderPatternDecodes() {
        String[] types = {"default", "mountain", "shattered_savanna", "gravelly_mountain", "giant_tree_taiga", "swamp", "badlands",
                "wooded_badlands", "eroded_badlands", "frozen_ocean", "nether", "nether_forest", "soul_sand_valley", "basalt_deltas", "nope", "m:own"};
        for (String type : types) {
            String biome = "{\"depth\":0.45,\"scale\":0.3,\"surface_builder\":{\"type\":\"" + (type.contains(":") ? type : "minecraft:" + type)
                    + "\",\"config\":{\"top_material\":{\"Name\":\"minecraft:red_sand\"},\"under_material\":{\"Name\":\"minecraft:white_terracotta\"},"
                    + "\"underwater_material\":{\"Name\":\"minecraft:gravel\"}}}}";
            Map<String, byte[]> jar = new java.util.LinkedHashMap<>();
            jar.put("data/m/worldgen/noise_settings/n.json", OVERWORLD_LIKE.getBytes(StandardCharsets.UTF_8));
            jar.put("data/m/worldgen/biome/b.json", biome.getBytes(StandardCharsets.UTF_8));
            jar.put("data/m/dimension/d.json", ("{\"type\":\"m:d\",\"generator\":{\"type\":\"minecraft:noise\",\"settings\":\"m:n\","
                    + "\"biome_source\":{\"type\":\"minecraft:fixed\",\"biome\":\"m:b\"}}}").getBytes(StandardCharsets.UTF_8));
            Map<String, byte[]> out = DataConverter1201.convertAll(jar, new DataConverter1201.Stats());
            JsonElement converted = JsonParser.parseString(new String(out.get("data/m/worldgen/noise_settings/n.json"), StandardCharsets.UTF_8));
            NoiseGeneratorSettings s = NoiseGeneratorSettings.DIRECT_CODEC.parse(JsonOps.INSTANCE, converted)
                    .getOrThrow(m -> new AssertionError(type + ": " + m + "\n" + converted));
            assertNotNull(s.surfaceRule(), type);
        }
    }

    /** The game's own eroded badlands in a 1.16 dimension: 1.16's builder raises the pillars, the game does not raise its own on top. */
    @Test
    void theGamesErodedBadlandsGetOneSetOfPillars() {
        for (String biome : new String[] {"eroded_badlands", "badlands", "plains"}) {
            Map<String, byte[]> jar = new java.util.LinkedHashMap<>();
            jar.put("data/m/worldgen/noise_settings/n.json", OVERWORLD_LIKE.getBytes(StandardCharsets.UTF_8));
            jar.put("data/m/dimension/d.json", ("{\"type\":\"m:d\",\"generator\":{\"type\":\"minecraft:noise\",\"settings\":\"m:n\","
                    + "\"biome_source\":{\"type\":\"minecraft:fixed\",\"biome\":\"minecraft:" + biome + "\"}}}").getBytes(StandardCharsets.UTF_8));
            // the mod ships its version of the game's biome: of one it only names, no rule is written
            jar.put("data/minecraft/worldgen/biome/" + biome + ".json", ("{\"depth\":0.1,\"scale\":0.2,\"surface_builder\":\"minecraft:"
                    + (biome.equals("plains") ? "grass" : biome) + "\"}").getBytes(StandardCharsets.UTF_8));
            Map<String, byte[]> out = DataConverter1201.convertAll(jar, new DataConverter1201.Stats());
            JsonElement converted = JsonParser.parseString(new String(out.get("data/m/worldgen/noise_settings/n.json"), StandardCharsets.UTF_8));
            NoiseGeneratorSettings s = NoiseGeneratorSettings.DIRECT_CODEC.parse(JsonOps.INSTANCE, converted).getOrThrow(m -> new AssertionError(biome + ": " + m));
            assertEquals(biome.equals("eroded_badlands"),
                    org.kylebeep.legacyconnector.v1_16_5.world.SurfaceExtensions1165.pillarsOfTheBuilder(s.surfaceRule()), biome);
        }
    }

    /** 1.16's default surface builder (which mods' own builders call) lays top and under blocks over the stone of a column, as 1.16 did. */
    @Test
    void defaultSurfaceBuilderLaysTheColumn() {
        var biomes = new net.minecraft.core.MappedRegistry<net.minecraft.world.level.biome.Biome>(net.minecraft.core.registries.Registries.BIOME,
                com.mojang.serialization.Lifecycle.stable());
        var biome = new net.minecraft.world.level.biome.Biome.BiomeBuilder().hasPrecipitation(true).temperature(0.8F).downfall(0.4F)
                .specialEffects(new net.minecraft.world.level.biome.BiomeSpecialEffects.Builder().fogColor(0).waterColor(0).waterFogColor(0).skyColor(0).build())
                .mobSpawnSettings(net.minecraft.world.level.biome.MobSpawnSettings.EMPTY)
                .generationSettings(net.minecraft.world.level.biome.BiomeGenerationSettings.EMPTY).build();
        net.minecraft.core.Registry.register(biomes, net.minecraft.world.level.biome.Biomes.PLAINS, biome);
        var chunk = new net.minecraft.world.level.chunk.ProtoChunk(net.minecraft.world.level.ChunkPos.ZERO,
                net.minecraft.world.level.chunk.UpgradeData.EMPTY, net.minecraft.world.level.LevelHeightAccessor.create(0, 256), biomes, null);
        var stone = net.minecraft.world.level.block.Blocks.STONE.defaultBlockState();
        var pos = new net.minecraft.core.BlockPos.MutableBlockPos();
        for (int y = 0; y <= 70; y++) chunk.setBlockState(pos.set(3, y, 5), stone, false);
        org.kylebeep.legacyconnector.v1_16_5.migrate.SurfaceBuilder1165.DEFAULT.apply(new java.util.Random(1), chunk, biome, 3, 5, 72, 0.0D, stone,
                net.minecraft.world.level.block.Blocks.WATER.defaultBlockState(), 63, 0L,
                org.kylebeep.legacyconnector.v1_16_5.migrate.SurfaceBuilder1165.CONFIG_GRASS);
        assertEquals(net.minecraft.world.level.block.Blocks.GRASS_BLOCK, chunk.getBlockState(pos.set(3, 70, 5)).getBlock());
        assertEquals(net.minecraft.world.level.block.Blocks.DIRT, chunk.getBlockState(pos.set(3, 68, 5)).getBlock());
        assertEquals(net.minecraft.world.level.block.Blocks.STONE, chunk.getBlockState(pos.set(3, 60, 5)).getBlock());
    }

    @Test
    void checkerboardTerrainBlendsTheBiomesAroundAColumn() {
        var flat = new org.kylebeep.legacyconnector.v1_16_5.world.Terrain1165.Entry(0.125F, 0.05F, 0, 0, 0, 0, 0);
        var hills = new org.kylebeep.legacyconnector.v1_16_5.world.Terrain1165.Entry(1.0F, 0.5F, 0, 0, 0, 0, 0);
        var zero = net.minecraft.world.level.levelgen.DensityFunctions.zero();
        var depth = new org.kylebeep.legacyconnector.v1_16_5.world.Terrain1165("depth", false, "checkerboard", 4, List.of(flat, hills), zero, zero,
                zero, zero);
        // checker cells are 16 quarts (64 blocks) wide: inside one, all 25 neighbours are the same biome
        assertEquals(org.kylebeep.legacyconnector.v1_16_5.world.Terrain1165.value("depth", 0.125F, 0.05F),
                depth.compute(new net.minecraft.world.level.levelgen.DensityFunction.SinglePointContext(32, 0, 32)), 1e-6);
        assertEquals(org.kylebeep.legacyconnector.v1_16_5.world.Terrain1165.value("depth", 1.0F, 0.5F),
                depth.compute(new net.minecraft.world.level.levelgen.DensityFunction.SinglePointContext(96, 0, 32)), 1e-6);
        // at the border the blend lies between the two
        double edge = depth.compute(new net.minecraft.world.level.levelgen.DensityFunction.SinglePointContext(64, 0, 32));
        assertTrue(edge > depth.minValue() && edge < depth.maxValue(), String.valueOf(edge));
    }
}
