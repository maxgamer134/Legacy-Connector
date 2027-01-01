package org.kylebeep.legacyconnector.v1_16_5.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.MapCodec;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.Holder;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.NoiseColumn;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.biome.FixedBiomeSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.RandomState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.loader.resource.DataConverter1201;

/**
 * Issue 790: a 1.16 dimension whose noise settings stand in its dimension file has 1.16's land after the conversion. Three dimension files (end-like
 * islands with wide cells, nether-like caverns, land with a sea; biomes built in code) go through the loader's converter and 1.21.1's noise generator;
 * the expected values come from 1.16.5's own {@code NoiseBasedChunkGenerator} and {@code MultiNoiseBiomeSource}, run on the same files: every block of
 * 4096 columns within 160 blocks of the middle on each axis, and the biome at 21609 places within 512. So of end-like islands it compares the one in the
 * middle; the empty ring around it and the islands beyond (from about 1000 blocks on) are not in it.
 */
class TerrainFunction1165Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        register(BuiltInRegistries.MATERIAL_RULE, "surface_builder_1165", LegacySurfaceRule1165.CODEC);
        register(BuiltInRegistries.DENSITY_FUNCTION_TYPE, "noise_terrain_1165", TerrainFunction1165.CODEC);
        register(BuiltInRegistries.DENSITY_FUNCTION_TYPE, "climate_noise_1165", ClimateNoise1165.CODEC);
    }

    /** As the layer's deferred register adds a type in the game. */
    private static <T> void register(Registry<MapCodec<? extends T>> registry, String name, MapCodec<? extends T> codec) throws Exception {
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath("legacyconnector", name);
        if (registry.containsKey(id)) return;
        var frozen = MappedRegistry.class.getDeclaredField("frozen");
        frozen.setAccessible(true);
        frozen.set(registry, false);
        Registry.register(registry, id, codec);
        registry.freeze();
    }

    private static JsonObject converted(String name) throws Exception {
        byte[] file;
        try (var in = TerrainFunction1165Test.class.getResourceAsStream("/noise_settings_1165/" + name + ".json")) {
            file = in.readAllBytes();
        }
        Map<String, byte[]> jar = new LinkedHashMap<>();
        jar.put("data/m/dimension/" + name + ".json", file);
        Map<String, byte[]> out = DataConverter1201.convertAll(jar, new DataConverter1201.Stats());
        return JsonParser.parseString(new String(out.get("data/m/dimension/" + name + ".json"), StandardCharsets.UTF_8)).getAsJsonObject()
                .getAsJsonObject("generator");
    }

    private static void check(String name, float[][] depthAndScale, long states, long solid, long biomes) throws Exception {
        for (int i = 0; i < depthAndScale.length; i++) BiomeTerrain1165.setTerrain("m:b" + i, depthAndScale[i][0], depthAndScale[i][1]);
        JsonObject generator = converted(name);
        NoiseGeneratorSettings settings = NoiseGeneratorSettings.DIRECT_CODEC.parse(JsonOps.INSTANCE, generator.get("settings"))
                .getOrThrow(AssertionError::new);
        var registries = VanillaRegistries.createLookup();
        // another world's seed: 1.16 made the land of such a dimension from the file's
        RandomState random = RandomState.create(settings, registries.lookupOrThrow(Registries.NOISE), 987654321L);
        NoiseBasedChunkGenerator made = new NoiseBasedChunkGenerator(
                new FixedBiomeSource(registries.lookupOrThrow(Registries.BIOME).getOrThrow(Biomes.PLAINS)), Holder.direct(settings));
        LevelHeightAccessor level = LevelHeightAccessor.create(0, 256);
        BlockState stone = Blocks.STONE.defaultBlockState();
        int height = settings.noiseSettings().height();
        long hash = 1125899906842597L;
        long stones = 0;
        for (int x = -160; x < 160; x += 5) {
            for (int z = -160; z < 160; z += 5) {
                NoiseColumn column = made.getBaseColumn(x, z, level, random);
                for (int y = 0; y < height; y++) {
                    BlockState state = column.getBlock(y);
                    int kind = state == stone ? 1 : state.isAir() ? 0 : 2;
                    if (kind == 1) stones++;
                    hash = 31 * hash + kind;
                }
            }
        }
        assertEquals(solid, stones, name + ": stone blocks");
        assertEquals(states, hash, name + ": the blocks of the columns");

        // the biomes: the terrain's own lookup is 1.16's exactly, the 1.21 source on the router's noises rounds the climate to a ten thousandth
        TerrainFunction1165 land = (TerrainFunction1165) TerrainFunction1165.CODEC.codec().parse(JsonOps.INSTANCE, generator.getAsJsonObject("settings")
                .getAsJsonObject("noise_router").getAsJsonObject("final_density").getAsJsonObject("argument").getAsJsonObject("argument1")
                .get("argument")).getOrThrow(AssertionError::new);
        List<com.mojang.datafixers.util.Pair<Climate.ParameterPoint, Integer>> points = new ArrayList<>();
        for (JsonElement e : generator.getAsJsonObject("biome_source").getAsJsonArray("biomes")) {
            points.add(com.mojang.datafixers.util.Pair.of(Climate.ParameterPoint.CODEC.parse(JsonOps.INSTANCE, e.getAsJsonObject().get("parameters"))
                    .getOrThrow(AssertionError::new), points.size()));
        }
        Climate.ParameterList<Integer> source = new Climate.ParameterList<>(points);
        long biomeHash = 1125899906842597L;
        int other = 0;
        for (int x = -512; x < 512; x += 7) {
            for (int z = -512; z < 512; z += 7) {
                int biome = land.biomeAt(x, z);
                biomeHash = 31 * biomeHash + biome;
                if (source.findValue(random.sampler().sample(x, 0, z)) != biome) other++;
            }
        }
        assertEquals(biomes, biomeHash, name + ": the biomes under the terrain");
        assertTrue(other <= 20, name + ": " + other + " of 21609 places have another biome than 1.16's");
    }

    private static float[][] alike(int count, float depth, float scale) {
        float[][] out = new float[count][];
        java.util.Arrays.fill(out, new float[] {depth, scale});
        return out;
    }

    @Test
    void endLikeIslandsAre1165s() throws Exception {
        float[][] biomes = alike(6, 0.0F, 0.0F);
        biomes[1] = new float[] {0.1F, 0.0F};
        check("islands", biomes, 330242299066718180L, 45715, -7298659710814191068L);
    }

    @Test
    void netherLikeCavernsAre1165s() throws Exception {
        check("caverns", alike(12, 0.1F, 0.2F), -3301432952122548814L, 360349, -3349402953173506689L);
    }

    @Test
    void landWithASeaIs1165s() throws Exception {
        float[][] biomes = alike(10, 0.1F, 0.0F);
        biomes[1] = new float[] {-1.9F, 0.0F};
        biomes[5] = new float[] {2.0F, 2.0F};
        check("hills", biomes, 6495965325597761997L, 298550, 8211908218955315766L);
    }

    /** 1.17.1's {@code NoiseSampler.fillNoiseColumn} for settings from y -64, 256 high, on a biome of depth 0.45 and scale 0.3: every fourth cell. */
    @Test
    void landBelowZeroIs1171s() {
        NoiseSettings1165.Legacy legacy = new NoiseSettings1165.Legacy(new NoiseSamplingSettings1165(1.0, 1.5, 80.0, 160.0),
                new NoiseSlideSettings1165(-10, 3, 0), new NoiseSlideSettings1165(15, 3, -1), 1.0, -0.46875, true, true, false, false);
        TerrainFunction1165 land = new TerrainFunction1165(Optional.of(12345L), true, new TerrainFunction1165.Shape(-64, 256, 1, 2, Optional.of(32)), legacy,
                new TerrainFunction1165.Biomes("fixed", 4, List.of(new Terrain1165.Entry(0.45F, 0.3F, 0, 0, 0, 0, 0)), List.of()));
        int[][] cells = {{0, 0}, {3, -5}, {-123, 88}};
        double[][] expected = {
                {387.04815030640657, 858.2071289300521, 600.9724012947843, 349.9381586076785, 84.22396273603724, -28.918596645617214, -96.90694714337221,
                        -194.2096319643427, -10.0},
                {389.8096518367587, 876.4562486130327, 581.386256913687, 330.77414212348776, 66.50744364681788, -60.185387152181185, -89.57940751840604,
                        -198.72727715058642, -10.0},
                {361.4120048709861, 766.593174307307, 559.6305062407705, 298.9409404884391, 38.277143171507824, -38.37229289173695, -92.857673550078,
                        -165.9984282652518, -10.0}};
        for (int c = 0; c < cells.length; c++) {
            double[] column = land.column(cells[c][0], cells[c][1]);
            assertEquals(33, column.length);
            for (int i = 0; i < 9; i++) assertEquals(expected[c][i], column[i * 4], 1e-9, "cell " + cells[c][0] + "," + cells[c][1] + " y " + i * 4);
        }
    }
}
