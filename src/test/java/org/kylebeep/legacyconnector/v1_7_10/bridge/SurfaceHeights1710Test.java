package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.block.material.MapColor;
import legacyconnector.v1_7_10.net.minecraft.block.material.Material;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraft.util.AxisAlignedBB;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.GenRegionForTests;
import org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockAdapter;

/** getHeightValue went by light opacity, getTopSolidOrLiquidBlock and getPrecipitationHeight by the material: a mod's clouds were neither. */
class SurfaceHeights1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        if (net.minecraft.core.registries.BuiltInRegistries.BLOCK instanceof net.minecraft.core.MappedRegistry<?> r) r.unfreeze();
    }

    /** Neither solid nor in the way, as a cloud's material is. */
    static class Passable extends Material {
        Passable() {
            super(MapColor.airColor);
        }

        @Override public boolean isSolid() { return false; }
        @Override public boolean blocksMovement() { return false; }
        @Override public boolean getCanBlockGrass() { return false; }
    }

    /** A clear block things can stand on. */
    static class Cloud extends Block {
        Cloud() {
            super(new Passable());
        }

        @Override public boolean isOpaqueCube() { return false; }

        @Override
        public AxisAlignedBB getCollisionBoundingBoxFromPool(World world, int x, int y, int z) {
            return AxisAlignedBB.getBoundingBox(x, y, z, x + 1, y + 0.0625D, z + 1);
        }
    }

    static class Rock extends Block {
        Rock() {
            super(Material.rock);
        }
    }

    /** Foliage at one height only. */
    static class Crown extends Block {
        private final int foliageAt;

        Crown(Material material, int foliageAt) {
            super(material);
            this.foliageAt = foliageAt;
        }

        @Override
        public boolean isFoliage(legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess world, int x, int y, int z) {
            return x == 3 && y == foliageAt && z == 5;
        }
    }

    private static <T extends Block> T hosted(T block) {
        block.mcc$modern = LegacyBlockAdapter.create(block).block();
        return block;
    }

    private final GenRegionForTests region = region();
    private final World world = World.mcc$wrap(region);

    private static GenRegionForTests region() {
        try {
            return GenRegionForTests.readable();
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    private void assertHeights(int light, int solid, int rain) {
        assertEquals(light, world.getHeightValue(3, 5), "getHeightValue");
        assertEquals(solid, world.getTopSolidOrLiquidBlock(3, 5), "getTopSolidOrLiquidBlock");
        assertEquals(rain, world.getPrecipitationHeight(3, 5), "getPrecipitationHeight");
    }

    @Test
    void aCloudIsNoGround() {
        world.setBlock(3, 63, 5, Blocks.stone, 0, 2);
        Block cloud = hosted(new Cloud());
        for (int y = 140; y < 144; y++) world.setBlock(3, y, 5, cloud, 0, 2);
        assertHeights(64, 64, 64);
        assertTrue(world.canBlockSeeTheSky(3, 64, 5));
    }

    @Test
    void aModsRockIsGround() {
        world.setBlock(3, 63, 5, Blocks.stone, 0, 2);
        world.setBlock(3, 90, 5, hosted(new Rock()), 0, 2);
        assertHeights(91, 91, 91);
        assertFalse(world.canBlockSeeTheSky(3, 64, 5));
    }

    /** World.getTopSolidOrLiquidBlock: material.blocksMovement() && material != Material.leaves && !block.isFoliage(world, x, y, z). */
    @Test
    void theGroundIsBelowLeavesAndFoliage() {
        world.setBlock(3, 63, 5, Blocks.stone, 0, 2);
        world.setBlock(3, 90, 5, hosted(new Crown(Material.leaves, -1)), 0, 2);
        assertEquals(64, world.getTopSolidOrLiquidBlock(3, 5), "a material of leaves");
        assertEquals(91, world.getPrecipitationHeight(3, 5));
        world.setBlock(3, 90, 5, hosted(new Crown(Material.wood, 90)), 0, 2);
        assertEquals(64, world.getTopSolidOrLiquidBlock(3, 5), "foliage, asked at its place");
        assertEquals(91, world.getPrecipitationHeight(3, 5));
        world.setBlock(3, 90, 5, hosted(new Crown(Material.wood, 91)), 0, 2);
        assertEquals(91, world.getTopSolidOrLiquidBlock(3, 5), "no foliage at this height");
    }

    /** Values of 1.7.10: glass lets all light through but blocks movement; a cobweb is the other way round; water dims light and holds rain. */
    @Test
    void theGamesOwnBlocks() {
        world.setBlock(3, 63, 5, Blocks.stone, 0, 2);
        world.setBlock(3, 70, 5, Blocks.glass, 0, 2);
        assertHeights(64, 71, 71);
        world.setBlock(3, 70, 5, Blocks.web, 0, 2);
        assertHeights(71, 64, 64);
        region.blocks.put(new net.minecraft.core.BlockPos(3, 70, 5), net.minecraft.world.level.block.Blocks.WATER.defaultBlockState());
        assertHeights(71, 64, 71);
        world.setBlock(3, 70, 5, Blocks.tallgrass, 1, 2);
        assertHeights(64, 64, 64);
    }
}
