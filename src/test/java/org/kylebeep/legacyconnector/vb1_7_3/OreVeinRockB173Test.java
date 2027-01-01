package org.kylebeep.legacyconnector.vb1_7_3;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Beta's WorldGenMinable took block 1 alone; a village's walls and today's ores also read as 1 and lost blocks to a mod's veins. */
class OreVeinRockB173Test {
    @BeforeAll static void bootstrap() throws Exception { FurnaceAndHoeB173Test.bootstrap(); }

    @Test void aVeinTakesTheRockOfTheLand() {
        for (Block rock : new Block[] {Blocks.STONE, Blocks.GRANITE, Blocks.DIORITE, Blocks.ANDESITE, Blocks.TUFF, Blocks.DEEPSLATE})
            assertTrue(BlocksB173.takesOre(rock.defaultBlockState()), rock.toString());
    }

    @Test void aVeinLeavesWhatBetaDidNotHave() {
        for (Block other : new Block[] {Blocks.SPRUCE_PLANKS, Blocks.STONE_BRICKS, Blocks.COPPER_ORE, Blocks.EMERALD_ORE, Blocks.CALCITE}) {
            assertEquals(1, BlocksB173.legacyId(other.defaultBlockState()), other + " still reads as stone to mods");
            assertFalse(BlocksB173.takesOre(other.defaultBlockState()), other.toString());
        }
        for (Block known : new Block[] {Blocks.DIRT, Blocks.OAK_PLANKS, Blocks.COBBLESTONE, Blocks.IRON_ORE, Blocks.AIR}) assertFalse(BlocksB173.takesOre(known.defaultBlockState()), known.toString());
    }
}
