package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.block.BlockContainer;
import legacyconnector.v1_7_10.net.minecraft.block.material.Material;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity;
import legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess;
import legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** A block a mod carries and draws elsewhere (RedPower's moving frame): asked through the mod's own view of the world, and for a tile entity of its own. */
class CarriedView1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    /** What the mod's view answers: one block and its metadata, wherever it is asked. */
    static final class View implements IBlockAccess {
        final Block block;
        final int meta;

        View(Block block, int meta) {
            this.block = block;
            this.meta = meta;
        }

        @Override public Block getBlock(int x, int y, int z) { return block; }
        @Override public int getBlockMetadata(int x, int y, int z) { return meta; }
        @Override public TileEntity getTileEntity(int x, int y, int z) { return null; }
        @Override public int getLightBrightnessForSkyBlocks(int x, int y, int z, int min) { return 0; }
        @Override public int isBlockProvidingPowerTo(int x, int y, int z, int side) { return 0; }
        @Override public boolean isAirBlock(int x, int y, int z) { return false; }
        @Override public int getHeight() { return 256; }
        @Override public BiomeGenBase getBiomeGenForCoords(int x, int z) { return null; }
        @Override public boolean extendedLevelsInChunkCache() { return false; }
    }

    static final class Kept extends TileEntity {}

    static final class ByMeta extends BlockContainer {
        ByMeta() {
            super(Material.rock);
        }

        @Override
        public TileEntity getBlockEntity(int metadata) {
            return metadata == 3 ? new Kept() : null;
        }
    }

    @Test
    void aButtonKeepsItsSmallBoxInAModsView() {
        Blocks.stone_button.setBlockBoundsBasedOnState(new View(Blocks.stone_button, 1), 4, 70, 4);
        assertEquals(0.0D, Blocks.stone_button.getBlockBoundsMinX(), 1.0E-6);
        assertEquals(0.125D, Blocks.stone_button.getBlockBoundsMaxX(), 1.0E-6);
        Blocks.stone_button.setBlockBoundsBasedOnState(new View(Blocks.stone_button, 4), 4, 70, 4);
        assertEquals(0.875D, Blocks.stone_button.getBlockBoundsMinZ(), 1.0E-6);
    }

    /** 1.8's floor (5) and ceiling (0) buttons, which 1.7.10 did not have: the box is the modern block's, not what the block had before. */
    @Test
    void aFloorOrCeilingButtonKeepsItsSmallBox() {
        Blocks.stone_button.setBlockBounds(0, 0, 0, 1, 1, 1);
        Blocks.stone_button.setBlockBoundsBasedOnState(new View(Blocks.stone_button, 5), 4, 70, 4);
        assertEquals(0.0D, Blocks.stone_button.getBlockBoundsMinY(), 1.0E-6);
        assertEquals(0.125D, Blocks.stone_button.getBlockBoundsMaxY(), 1.0E-6);
        Blocks.stone_button.setBlockBounds(0, 0, 0, 1, 1, 1);
        Blocks.stone_button.setBlockBoundsBasedOnState(new View(Blocks.stone_button, 0), 4, 70, 4);
        assertEquals(0.875D, Blocks.stone_button.getBlockBoundsMinY(), 1.0E-6);
        Blocks.wooden_button.setBlockBoundsBasedOnState(new View(Blocks.wooden_button, 13), 4, 70, 4);
        assertEquals(0.0625D, Blocks.wooden_button.getBlockBoundsMaxY(), 1.0E-6);
    }

    @Test
    void theBlockIsAskedForATileEntityByItsMetadata() {
        var block = new ByMeta();
        assertSame(Kept.class, block.getTileEntity(3).getClass());
        assertNull(block.getTileEntity(0));
        assertNull(Blocks.stone.getTileEntity(0));
    }
}
