package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

class OreHostTest {
    @Test
    void blockTagsAreWhatEverySubtypeHas() {
        assertEquals(Set.of(), OreHost.common(List.of(Set.of("c:ores/copper"), Set.of("c:ores/tin"))));
        assertEquals(Set.of("c:ores/aluminum"), OreHost.common(List.of(Set.of("c:ores/aluminum", "c:ores/bauxite"), Set.of("c:ores/aluminum"))));
        assertEquals(Set.of("c:ores/copper"), OreHost.common(List.of(Set.of("c:ores/copper"))));
        assertEquals(Set.of(), OreHost.common(List.of()));
    }

    @Test
    void stoneOres() {
        assertNull(OreHost.of(List.of("oreCopper", "Copper Ore"), "pickaxe"));
        assertNull(OreHost.of(List.of("oreClathrateRedstone", "Destabilized Redstone Ore"), "pickaxe"));
        assertNull(OreHost.of(List.of("oreEnderium", "Enderium Ore"), null));
    }

    @Test
    void otherGrounds() {
        assertEquals("sand", OreHost.of(List.of("oreClathrateOilSand", "Oil Sand"), "shovel"));
        assertEquals("gravel", OreHost.of(List.of("oreClathrateOilShale", "Oil Shale"), "shovel"));
        assertEquals("netherrack", OreHost.of(List.of("oreClathrateGlowstone", "Energized Netherrack"), "pickaxe"));
        assertEquals("end_stone", OreHost.of(List.of("oreClathrateEnder", "Resonant End Stone"), "pickaxe"));
        assertEquals("", OreHost.of(List.of("oreSomething", "Something"), "shovel"));
    }

    /** Metallurgy's nether ores (#746): no name says so, the blockstate file draws the vein on netherrack. */
    @Test
    void thePictureTellsTheGround() {
        String ore = "{\"forge_marker\":1,\"defaults\":{\"textures\":{\"filler\":\"minecraft:blocks/%s\",\"vein\":\"metals:blocks/x\"}},"
                + "\"variants\":{\"normal\":{\"model\":\"metals:ore\"}}}";
        assertEquals("netherrack", drawnOn(Map.of("blockstates/x", ore.formatted("netherrack"))));
        assertEquals("end_stone", drawnOn(Map.of("blockstates/x", ore.formatted("end_stone"))));
        assertNull(drawnOn(Map.of("blockstates/x", ore.formatted("stone"))));
        assertNull(drawnOn(Map.of()));
        // through the models; a model that is its own parent ends
        String state = "{\"variants\":{\"normal\":{\"model\":\"metals:deep_x\"}}}";
        String model = "{\"parent\":\"metals:block/deep_x\",\"textures\":{\"all\":\"blocks/netherrack\"}}";
        assertEquals("netherrack", drawnOn(Map.of("blockstates/x", state, "models/block/deep_x", model)));
        assertNull(drawnOn(Map.of("blockstates/x", state, "models/block/deep_x", model.replace("blocks/netherrack", "metals:blocks/x"))));
    }

    private static String drawnOn(Map<String, String> files) {
        return OreHost.drawnOn(Identifier.fromNamespaceAndPath("metals", "x"),
                path -> files.get(path.replaceFirst("^assets/metals/", "").replaceFirst("\\.json$", "")));
    }

    @Test
    void hostFromRegistryPathsAndDensityWords() {
        assertEquals("netherrack", OreHost.of(List.of("nether_copper_ore", "dense_nether_iron_ore"), null));
        assertEquals("end_stone", OreHost.of(List.of("end_gold_ore"), null));
        assertEquals("end_stone", OreHost.of(List.of("oreEndTin"), null));
        assertEquals("sand", OreHost.of(List.of("sand_iron_ore"), null));
        assertEquals("gravel", OreHost.of(List.of("oreGravelGold", "Gold Gravel Ore"), null));
        assertEquals("dirt", OreHost.of(List.of("dirt_copper_ore"), null));
        assertEquals("obsidian", OreHost.of(List.of("oreObsidianDiamond"), null));
        assertEquals("sandstone", OreHost.of(List.of("sandstone_lapis_ore"), null));
        // dense, poor and sample are not hosts: a dense stone ore stays a stone ore
        assertNull(OreHost.of(List.of("dense_copper_ore", "oreDenseCopper", "poor_iron_ore", "sample_tin_ore"), "pickaxe"));
        // "ender" is not "end", "stone" alone is the default host
        assertNull(OreHost.of(List.of("ender_ore", "stone_copper_ore", "oreEnderium"), null));
    }

    @Test
    void anOreInARockOfItsOwnHasNoDeepslateForm() {
        org.junit.jupiter.api.Assertions.assertTrue(OreHost.inOtherRock(List.of("oreUranium", "uranium_ore_5", "tile.artifice.oreuranium.limestone.reddish")));
        org.junit.jupiter.api.Assertions.assertTrue(OreHost.inOtherRock(List.of("tile.oreBasalt")));
        org.junit.jupiter.api.Assertions.assertFalse(OreHost.inOtherRock(List.of("oreUranium", "Uranium Ore", "tile.oreMarbleous", "tile.translated")));
    }

    /** Lignite, shale and chalk are rocks an ore can sit in and are mined themselves: only a name with another mineral says a rock. */
    @Test
    void aRockThatIsMinedItselfIsNotItsOwnGround() {
        for (String rock : List.of("igneous_ore_minecraft_coal_ore_dacite", "sedimentary_ore_minecraft_iron_ore_lignite", "sedimentary_ore_minecraft_gold_ore_shale",
                "sedimentary_ore_minecraft_lapis_ore_chalk", "tile.somemod.oreiron.chalk")) {
            org.junit.jupiter.api.Assertions.assertTrue(OreHost.inOtherRock(List.of(rock)), rock);
        }
        for (List<String> mined : List.of(List.of("lignite_ore"), List.of("oreLignite", "tile.somemod.ore.lignite.name"), List.of("oreLignite", "brown_coal_lignite_ore"),
                List.of("oreOilShale", "tile.somemod:oil_shale_ore"), List.of("tile.somemod.shale_oil"), List.of("tile.wizardChalk"), List.of("oreChalcopyrite"))) {
            org.junit.jupiter.api.Assertions.assertFalse(OreHost.inOtherRock(mined), mined.toString());
        }
    }
}
