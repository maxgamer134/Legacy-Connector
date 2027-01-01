package org.kylebeep.legacyconnector.v1_16_5.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LayeredCauldronBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** The one cauldron of 1.16.5, level 0 to 3, over the two blocks of 1.17. */
class CauldronLevel1165Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static BlockState water(int level) {
        return Blocks.WATER_CAULDRON.defaultBlockState().setValue(LayeredCauldronBlock.LEVEL, level);
    }

    @Test
    void bothCauldronsHaveTheLevel() {
        var property = Misc1165.cauldronLevel();
        BlockState empty = Blocks.CAULDRON.defaultBlockState();
        assertEquals(0, CauldronLevel1165.of(empty, property));
        for (int n = 1; n <= 3; n++) {
            assertEquals(n, CauldronLevel1165.of(water(n), property));
            assertSame(water(n), CauldronLevel1165.with(empty, property, n));
            assertSame(empty, CauldronLevel1165.with(water(n), property, 0));
        }
        assertSame(water(1), CauldronLevel1165.with(water(3), property, 1));
        assertNull(CauldronLevel1165.with(empty, property, 4));
    }

    @Test
    void otherBlocksAndPropertiesAreLeftAlone() {
        for (var block : new net.minecraft.world.level.block.Block[] {Blocks.LAVA_CAULDRON, Blocks.POWDER_SNOW_CAULDRON, Blocks.STONE}) {
            assertNull(CauldronLevel1165.of(block.defaultBlockState(), CauldronLevel1165.LEVEL));
            assertNull(CauldronLevel1165.with(block.defaultBlockState(), CauldronLevel1165.LEVEL, 1));
            assertFalse(CauldronLevel1165.isCauldron(block));
            assertFalse(CauldronLevel1165.isCauldronBlock(block));
        }
        assertNull(CauldronLevel1165.of(Blocks.CAULDRON.defaultBlockState(), LayeredCauldronBlock.LEVEL));
    }

    @Test
    void aFilledCauldronIsTheCauldron() {
        assertTrue(CauldronLevel1165.isCauldron(Blocks.WATER_CAULDRON));
        assertTrue(CauldronLevel1165.isCauldronState(water(2)));
        assertTrue(CauldronLevel1165.isCauldronBlock(Blocks.WATER_CAULDRON));
        assertSame(Blocks.CAULDRON, CauldronLevel1165.asCauldron(Blocks.WATER_CAULDRON));
        assertSame(Blocks.CAULDRON, CauldronLevel1165.asCauldron(Blocks.CAULDRON));
        assertNull(CauldronLevel1165.asCauldron(null));
        assertThrows(ClassCastException.class, () -> CauldronLevel1165.asCauldron(Blocks.STONE));
    }

    @Test
    void theFilledOneIsTheSameBlock() {
        org.junit.jupiter.api.Assertions.assertEquals(true, CauldronLevel1165.sameBlock(net.minecraft.world.level.block.Blocks.CAULDRON, net.minecraft.world.level.block.Blocks.WATER_CAULDRON));
        org.junit.jupiter.api.Assertions.assertEquals(true, CauldronLevel1165.equalBlocks(net.minecraft.world.level.block.Blocks.WATER_CAULDRON, net.minecraft.world.level.block.Blocks.CAULDRON));
        org.junit.jupiter.api.Assertions.assertEquals(true, CauldronLevel1165.sameBlock(net.minecraft.world.level.block.Blocks.STONE, net.minecraft.world.level.block.Blocks.STONE));
        org.junit.jupiter.api.Assertions.assertEquals(false, CauldronLevel1165.sameBlock(net.minecraft.world.level.block.Blocks.CAULDRON, net.minecraft.world.level.block.Blocks.STONE));
        org.junit.jupiter.api.Assertions.assertEquals(false, CauldronLevel1165.equalBlocks(net.minecraft.world.level.block.Blocks.CAULDRON, null));
        org.junit.jupiter.api.Assertions.assertEquals(true, CauldronLevel1165.sameBlock(null, null));
    }
}
