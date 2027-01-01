package org.kylebeep.legacyconnector.v1_16_5.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import java.util.List;
import net.minecraft.world.level.levelgen.VerticalAnchor;
import net.minecraft.world.level.levelgen.placement.CountPlacement;
import net.minecraft.world.level.levelgen.placement.HeightRangePlacement;
import net.minecraft.world.level.levelgen.placement.InSquarePlacement;
import net.minecraft.world.level.levelgen.placement.PlacementModifier;
import org.junit.jupiter.api.Test;

class TwinOres1165Test {
    @org.junit.jupiter.api.BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test
    void classifiesStoneOresAndExcludesNonStoneVariants() {
        assertTrue(TwinOres1165.isStoneOrePath("copper_ore"));
        assertTrue(TwinOres1165.isStoneOrePath("ore_tin"));
        assertTrue(TwinOres1165.isStoneOrePath("mythril_ore"));
        assertTrue(TwinOres1165.isStoneOrePath("silver_ores"));

        assertFalse(TwinOres1165.isStoneOrePath("deepslate_copper_ore"));
        assertFalse(TwinOres1165.isStoneOrePath("copper_ore_deepslate"));
        assertFalse(TwinOres1165.isStoneOrePath("nether_quartz_ore"));
        assertFalse(TwinOres1165.isStoneOrePath("end_ruby_ore"));
        assertFalse(TwinOres1165.isStoneOrePath("blackstone_gold_ore"));
        assertFalse(TwinOres1165.isStoneOrePath("ore_berry_bush"));
        assertFalse(TwinOres1165.isStoneOrePath("ore_washer"));
        assertFalse(TwinOres1165.isStoneOrePath("raw_copper_block"));
        assertFalse(TwinOres1165.isStoneOrePath("copper_ingot"));
        assertFalse(TwinOres1165.isStoneOrePath("stone_bricks"));

        assertTrue(TwinOres1165.isStoneOrePath("heart_crystal_ore"));
        assertFalse(TwinOres1165.isStoneOrePath("ore_crystal_cluster"));
        assertFalse(TwinOres1165.isStoneOrePath("nether_crystal_ore"));
        assertFalse(TwinOres1165.isStoneOrePath("ore_cleanser"));
        assertFalse(TwinOres1165.isStoneOrePath("autunite_ore_sample"));
    }

    @Test
    void theStoneOreIsTaggedToo() {
        var blocks = new java.util.HashMap<String, java.util.Set<String>>();
        var items = new java.util.HashMap<String, java.util.Set<String>>();
        TwinOres1165.tagBase("somemod:tin_ore", true, blocks, items);
        TwinOres1165.tagBase("somemod:odd_ore", false, blocks, items);
        assertEquals(java.util.Set.of("somemod:tin_ore", "somemod:odd_ore"), blocks.get("data/c/tags/block/ores.json"));
        assertEquals(java.util.Set.of("somemod:tin_ore"), items.get("data/c/tags/item/ores.json"));
        assertEquals(java.util.Set.of("somemod:tin_ore"), items.get("data/c/tags/item/ores_in_ground/stone.json"));
    }

    /** An earlier build gave any block that is called an ore a variant: saved ones are the block. */
    @Test
    void aVariantThatIsNotMadeAnyMoreIsItsBlock() throws Exception {
        var blocks = org.kylebeep.legacyconnector.util.RegistryAsItWas.open(net.minecraft.core.registries.BuiltInRegistries.BLOCK);
        var items = org.kylebeep.legacyconnector.util.RegistryAsItWas.open(net.minecraft.core.registries.BuiltInRegistries.ITEM);
        try {
            var sample = net.minecraft.resources.ResourceLocation.parse("formertwins1165:tin_ore_sample");
            var bricks = net.minecraft.resources.ResourceLocation.parse("formertwins1165:bricks");
            for (var id : java.util.List.of(sample, bricks)) {
                var block = net.minecraft.core.Registry.register(net.minecraft.core.registries.BuiltInRegistries.BLOCK, id,
                        new net.minecraft.world.level.block.Block(net.minecraft.world.level.block.state.BlockBehaviour.Properties.of()));
                net.minecraft.core.Registry.register(net.minecraft.core.registries.BuiltInRegistries.ITEM, id,
                        new net.minecraft.world.item.BlockItem(block, new net.minecraft.world.item.Item.Properties()));
                TwinOres1165.former(id);
            }
            for (net.minecraft.core.Registry<?> r : java.util.List.of(net.minecraft.core.registries.BuiltInRegistries.BLOCK, net.minecraft.core.registries.BuiltInRegistries.ITEM)) {
                org.junit.jupiter.api.Assertions.assertEquals(sample, r.resolve(sample.withSuffix("_deepslate")));
                org.junit.jupiter.api.Assertions.assertEquals(bricks.withSuffix("_deepslate"), r.resolve(bricks.withSuffix("_deepslate")), "no ore");
            }
        } finally {
            items.restore();
            blocks.restore();
        }
    }

    @Test
    void onlyACubeCanBeAnOreInTheGround() {
        assertTrue(TwinOres1165.isCube(net.minecraft.world.level.block.Blocks.IRON_ORE));
        assertFalse(TwinOres1165.isCube(net.minecraft.world.level.block.Blocks.SUGAR_CANE));
        assertFalse(TwinOres1165.isCube(net.minecraft.world.level.block.Blocks.FURNACE));
    }

    @Test
    void extendsOverworldOreHeightBelowZeroAndScalesCount() {
        List<PlacementModifier> original = List.of(
                CountPlacement.of(8),
                InSquarePlacement.spread(),
                HeightRangePlacement.uniform(VerticalAnchor.absolute(0), VerticalAnchor.absolute(64)));

        List<PlacementModifier> adapted = TwinOres1165.extendOreHeightBelowZero(original);
        assertEquals(3, adapted.size());

        CountPlacement count = assertInstanceOf(CountPlacement.class, adapted.get(0));
        JsonObject countJson = CountPlacement.CODEC.codec().encodeStart(JsonOps.INSTANCE, count).getOrThrow().getAsJsonObject();
        int newCount = countJson.get("count").getAsInt();
        assertTrue(newCount > 8, "Expected count to scale above 8, got " + newCount);

        HeightRangePlacement height = assertInstanceOf(HeightRangePlacement.class, adapted.get(2));
        JsonObject heightJson = HeightRangePlacement.CODEC.codec().encodeStart(JsonOps.INSTANCE, height)
                .getOrThrow().getAsJsonObject().getAsJsonObject("height");
        assertEquals(0, heightJson.getAsJsonObject("min_inclusive").get("above_bottom").getAsInt());
        assertEquals(64, heightJson.getAsJsonObject("max_inclusive").get("absolute").getAsInt());
    }

    @Test
    void leavesHighAltitudeAndAlreadyDeepRangesAlone() {
        List<PlacementModifier> highOre = List.of(
                CountPlacement.of(4),
                HeightRangePlacement.uniform(VerticalAnchor.absolute(48), VerticalAnchor.absolute(128)));
        List<PlacementModifier> adaptedHigh = TwinOres1165.extendOreHeightBelowZero(highOre);
        HeightRangePlacement h = assertInstanceOf(HeightRangePlacement.class, adaptedHigh.get(1));
        JsonObject hj = HeightRangePlacement.CODEC.codec().encodeStart(JsonOps.INSTANCE, h)
                .getOrThrow().getAsJsonObject().getAsJsonObject("height");
        assertEquals(48, hj.getAsJsonObject("min_inclusive").get("absolute").getAsInt());
    }
}
