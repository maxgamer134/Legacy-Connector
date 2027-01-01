package org.kylebeep.legacyconnector.v1_17_1.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.placement.BiomeFilter;
import net.minecraft.world.level.levelgen.placement.CountPlacement;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** The game features 1.16 mods read from {@code Features}: every one places something, with the placement 1.16's carried. */
class VanillaFeatures1171Test {
    @BeforeAll
    static void bootstrap() {
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test
    void everyRowOfTheTableIsAFeatureThatPlaces() throws Exception {
        List<String> nothing = new ArrayList<>();
        int rows = 0;
        for (String l : Files.readAllLines(Path.of("loader/src/main/resources/legacyconnector/forward/1.17.1/mc-fields.tsv"))) {
            String[] f = l.split("\t");
            if (!f[0].equals("net/minecraft/data/worldgen/Features") || !f[2].endsWith("/ConfiguredFeature;")) continue;
            rows++;
            ConfiguredFeature<?, ?> feature = VanillaFeatures1171.field(f[1]);
            if (feature.feature() == Feature.NO_OP) nothing.add(f[1]);
        }
        assertTrue(rows > 230, "rows " + rows);
        assertEquals(List.of(), nothing);
    }

    /** 1.17.1's lists of ore targets, read from its Features: stone by the ore, deepslate by the deepslate ore. Every row has its list. */
    @Test
    void theOreTargetListsAre1171s() throws Exception {
        int lists = 0;
        for (String l : Files.readAllLines(Path.of("loader/src/main/resources/legacyconnector/forward/1.17.1/mc-fields.tsv"))) {
            String[] f = l.split("\t");
            if (!f[0].equals("net/minecraft/data/worldgen/Features") || !f[1].endsWith("_TARGET_LIST")) continue;
            lists++;
            assertEquals(2, OreTargets1171.list(f[1]).size(), f[1]);
        }
        assertEquals(9, lists);
        var copper = OreTargets1171.list("ORE_COPPER_TARGET_LIST");
        assertSame(OrePredicates1171.STONE_ORE_REPLACEABLES, copper.get(0).target);
        assertSame(net.minecraft.world.level.block.Blocks.COPPER_ORE.defaultBlockState(), copper.get(0).state);
        assertSame(OrePredicates1171.DEEPSLATE_ORE_REPLACEABLES, copper.get(1).target);
        assertSame(net.minecraft.world.level.block.Blocks.DEEPSLATE_COPPER_ORE.defaultBlockState(), copper.get(1).state);
        assertSame(net.minecraft.world.level.block.Blocks.INFESTED_DEEPSLATE.defaultBlockState(), OreTargets1171.list("ORE_INFESTED_TARGET_LIST").get(1).state);
        assertEquals(9, OreTargets1171.config("ORE_IRON_CONFIG").size);
        assertEquals(8, OreTargets1171.config("ORE_REDSTONE_CONFIG").size);
        assertEquals(OreTargets1171.list("ORE_IRON_TARGET_LIST"), OreTargets1171.config("ORE_IRON_CONFIG").targetStates);
    }

    @Test
    void aDecoratedOneCarriesItsPlacementAndABareOneDoesNot() {
        ConfiguredFeature<?, ?> grass = VanillaFeatures1171.field("PATCH_GRASS_NORMAL");
        assertSame(DecoratedFeature1171.INSTANCE, grass.feature());
        var config = (DecoratedFeature1171.Config) grass.config();
        assertSame(Feature.RANDOM_PATCH, config.feature().value().feature());
        assertTrue(!config.placement().isEmpty() && config.placement().stream().noneMatch(m -> m instanceof BiomeFilter));
        // the biome's list checks its biome, once
        assertEquals(1, Features1171.placed(grass).value().placement().stream().filter(m -> m instanceof BiomeFilter).count());
        assertNotSame(DecoratedFeature1171.INSTANCE, VanillaFeatures1171.field("OAK").feature());
        var twice = (DecoratedFeature1171.Config) VanillaFeatures1171.field("SPRING_LAVA_DOUBLE").config();
        assertEquals(2, twice.placement().stream().filter(m -> m instanceof CountPlacement).count());
    }

    /** 1.16.5's SWAMP_TREE has maxWaterDepth(1), 1.17.1's TREES_SWAMP a water depth threshold of 1; 1.21.1 places them in water two deep. */
    @Test
    void theSwampsTreesStandInWaterOneDeep() {
        Map.of("SWAMP_TREE", 1, "TREES_SWAMP", 1, "TREES_WATER", 0).forEach((name, depth) -> {
            var config = (DecoratedFeature1171.Config) VanillaFeatures1171.field(name).config();
            var placement = net.minecraft.world.level.levelgen.placement.PlacementModifier.CODEC.listOf()
                    .encodeStart(com.mojang.serialization.JsonOps.INSTANCE, config.placement()).getOrThrow().getAsJsonArray();
            List<Integer> depths = new ArrayList<>();
            placement.forEach(m -> {
                if (m.getAsJsonObject().has("max_water_depth")) depths.add(m.getAsJsonObject().get("max_water_depth").getAsInt());
            });
            assertEquals(List.of(depth), depths, name + " " + placement);
        });
    }

    /** 1.18 split the ores by height and count; a biome that lists 1.16's field gets the veins 1.16 placed (its Features class). */
    @Test
    void anOverworldOrePlacesAsManyVeinsAs1165() {
        Map<String, int[]> old = Map.ofEntries( // size, veins a chunk, lowest and highest y (-64: today's bottom)
                Map.entry("ORE_GRANITE", new int[] {33, 10, 0, 79}), Map.entry("ORE_DIORITE", new int[] {33, 10, 0, 79}),
                Map.entry("ORE_ANDESITE", new int[] {33, 10, 0, 79}), Map.entry("ORE_COAL", new int[] {17, 20, 0, 127}),
                Map.entry("ORE_IRON", new int[] {9, 20, -64, 63}), Map.entry("ORE_GOLD", new int[] {9, 2, -64, 31}),
                Map.entry("ORE_GOLD_EXTRA", new int[] {9, 20, 32, 79}), Map.entry("ORE_REDSTONE", new int[] {8, 8, -64, 15}),
                Map.entry("ORE_DIAMOND", new int[] {8, 1, -64, 15}), Map.entry("ORE_LAPIS", new int[] {7, 1, -64, 30}),
                Map.entry("ORE_INFESTED", new int[] {9, 7, -64, 63}));
        old.forEach((name, v) -> {
            var config = (DecoratedFeature1171.Config) VanillaFeatures1171.field(name).config();
            var ore = (net.minecraft.world.level.levelgen.feature.configurations.OreConfiguration) config.feature().value().config();
            assertEquals(v[0], ore.size, name);
            assertEquals(0f, ore.discardChanceOnAirExposure, name);
            var placement = net.minecraft.world.level.levelgen.placement.PlacementModifier.CODEC.listOf()
                    .encodeStart(com.mojang.serialization.JsonOps.INSTANCE, config.placement()).getOrThrow().getAsJsonArray();
            assertEquals(3, placement.size(), name + " " + placement);
            assertEquals(v[1], placement.get(0).getAsJsonObject().get("count").getAsInt(), name);
            assertEquals("minecraft:in_square", placement.get(1).getAsJsonObject().get("type").getAsString(), name);
            var height = placement.get(2).getAsJsonObject().getAsJsonObject("height");
            var min = height.getAsJsonObject("min_inclusive");
            assertEquals(v[2], min.has("above_bottom") ? min.get("above_bottom").getAsInt() - 64 : min.get("absolute").getAsInt(), name);
            assertEquals(v[3], height.getAsJsonObject("max_inclusive").get("absolute").getAsInt(), name);
        });
    }
}
