package org.kylebeep.legacyconnector.v1_12_2;

import static org.junit.jupiter.api.Assertions.assertEquals;

import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.material.Material;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.init.Blocks;
import legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity;
import legacyconnector.v1_12_2.net.minecraft.util.math.AxisAlignedBB;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.IBlockAccess;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import net.minecraft.world.level.LevelAccessor;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** The box a tile entity is culled with when its mod says nothing: Forge 1.12.2's TileEntity.getRenderBoundingBox. */
class TileRenderBox1122Test {
    private static final BlockPos AT = new BlockPos(3, 64, 5);

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    public static class Shaped extends Block {
        AxisAlignedBB box;

        public Shaped() {
            super(Material.ROCK);
        }

        @Override
        public AxisAlignedBB getCollisionBoundingBox(IBlockState state, IBlockAccess world, BlockPos pos) {
            return box;
        }
    }

    public static class Tile extends TileEntity {
    }

    private static final class Field extends World {
        final Block block;

        Field(Block block) {
            super((LevelAccessor) null);
            this.block = block;
        }

        @Override
        public IBlockState getBlockState(BlockPos pos) {
            return block.getDefaultState();
        }
    }

    private static AxisAlignedBB boxFor(Block block) {
        TileEntity te = new Tile();
        te.setPos(AT);
        if (block != null) te.setWorld(new Field(block));
        te.blockType = block;
        return te.getRenderBoundingBox();
    }

    private static void assertBox(int x1, int y1, int z1, int x2, int y2, int z2, AxisAlignedBB box) {
        assertEquals(new AxisAlignedBB(3 + x1, 64 + y1, 5 + z1, 3 + x2, 64 + y2, 5 + z2), box);
    }

    @Test
    void aTallBlockIsCulledWithItsCollisionBox() {
        Shaped block = new Shaped();
        block.box = new AxisAlignedBB(0, 0, 0, 1, 3, 1);
        assertBox(0, 0, 0, 1, 3, 1, boxFor(block));
    }

    /** The original moved the missing box, caught what that threw and took this one: no box without end, as 1.7.10 had. */
    @Test
    void aBlockWithoutCollision() {
        assertBox(-1, 0, -1, 1, 1, 1, boxFor(new Shaped()));
    }

    @Test
    void theGamesOwnBlocks() {
        assertBox(0, 0, 0, 1, 1, 1, boxFor(Blocks.ENCHANTING_TABLE));
        assertBox(-1, 0, -1, 2, 2, 2, boxFor(Blocks.CHEST));
        assertBox(-1, 0, -1, 2, 2, 2, boxFor(Blocks.TRAPPED_CHEST));
    }

    @Test
    void neverCulled() {
        assertEquals(Double.POSITIVE_INFINITY, boxFor(Blocks.BEACON).maxY, "beacon");
        assertEquals(Double.POSITIVE_INFINITY, boxFor(Blocks.STRUCTURE_BLOCK).maxY, "structure block");
        assertEquals(Double.POSITIVE_INFINITY, boxFor(null).maxY, "no block");
    }
}
