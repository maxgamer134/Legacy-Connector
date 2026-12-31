package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.material.Material;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraft.util.math.AxisAlignedBB;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.IBlockAccess;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GenRegionForTests;

/**
 * 1.12.2's three heights of a column (World and Chunk, their bytecode): getTopSolidOrLiquidBlock stops at a material that blocks movement and is neither leaves
 * nor foliage, getPrecipitationHeight at one that blocks movement or is a liquid, canSeeSky at a block that takes light away. The size of a collision box is in none.
 */
class SurfaceHeights1122Test {
    /** Rock nothing collides with. */
    static class Ghost extends Block {
        Ghost() {
            super(Material.ROCK);
        }

        @Override
        public AxisAlignedBB getCollisionBoundingBox(IBlockState state, IBlockAccess world, BlockPos pos) {
            return NULL_AABB;
        }
    }

    /** Rock a sixteenth high. */
    static class Plate extends Block {
        Plate() {
            super(Material.ROCK);
        }

        @Override
        public AxisAlignedBB getBoundingBox(IBlockState state, IBlockAccess world, BlockPos pos) {
            return new AxisAlignedBB(0, 0, 0, 1, 0.0625, 1);
        }
    }

    /** A mod's leaves that extend none of the game's. */
    static class Needles extends Block {
        Needles() {
            super(Material.LEAVES);
        }
    }

    static class Moss extends Block {
        Moss() {
            super(Material.ROCK);
        }

        @Override
        public boolean isFoliage(IBlockAccess world, BlockPos pos) {
            return true;
        }
    }

    private static BlockState ghost, plate, needles, moss;

    @BeforeAll
    static void boot() throws Exception {
        RegistryOverride1122Test.bootstrap();
        ghost = hosted(new Ghost(), "ghost");
        plate = hosted(new Plate(), "plate");
        needles = hosted(new Needles(), "needles");
        moss = hosted(new Moss(), "moss");
    }

    @AfterAll
    static void freezeAgain() {
        RegistryOverride1122Test.freezeAgain();
    }

    private static BlockState hosted(Block block, String name) {
        block.setRegistryName(new ResourceLocation("lcheights", name));
        Registries1122.BLOCKS.register(block);
        var state = BlockBridge1122.modern(block).defaultBlockState();
        state.initCache(); // the game does this for every state once all blocks are registered
        return state;
    }

    private final GenRegionForTests region = region();
    private final World world = WorldBridge1122.wrap(region);

    private static GenRegionForTests region() {
        try {
            return GenRegionForTests.readable();
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    /** "ground rain" of a column of stone up to 63 with this block at 70. */
    private String heights(BlockState above) {
        put(63, Blocks.STONE.defaultBlockState());
        put(70, above);
        var at = new BlockPos(3, 0, 5);
        return world.getTopSolidOrLiquidBlock(at).getY() + " " + world.getPrecipitationHeight(at).getY();
    }

    private void put(int y, BlockState state) {
        region.setBlock(new net.minecraft.core.BlockPos(3, y, 5), state, 2);
    }

    @Test
    void theMaterialMakesTheGround() {
        assertEquals("71 71", heights(ghost), "rock without a collision box");
        assertEquals("71 71", heights(plate), "thin rock");
        assertEquals("71 71", heights(Blocks.STONE.defaultBlockState()));
        assertEquals("64 64", heights(Blocks.SHORT_GRASS.defaultBlockState()));
    }

    @Test
    void leavesAndFoliageAreNoGround() {
        assertEquals("64 71", heights(needles));
        assertEquals("64 71", heights(moss));
        assertEquals("64 71", heights(Blocks.OAK_LEAVES.defaultBlockState()));
    }

    @Test
    void waterIsNoGroundButStopsTheRain() {
        assertEquals("64 71", heights(Blocks.WATER.defaultBlockState()));
    }

    /** Under these a torch of a generator stood in the open in 1.12.2. */
    @Test
    void theSkyIsSeenThroughGlassWhileAChunkGenerates() {
        var under = new BlockPos(3, 64, 5);
        put(63, Blocks.STONE.defaultBlockState());
        assertTrue(world.canSeeSky(under));
        put(70, Blocks.GLASS.defaultBlockState());
        assertTrue(world.canSeeSky(under), "glass");
        put(70, Blocks.OAK_FENCE.defaultBlockState());
        assertTrue(world.canSeeSky(under), "a fence");
        put(70, Blocks.COBWEB.defaultBlockState());
        assertFalse(world.canSeeSky(under), "a cobweb");
        put(70, Blocks.STONE.defaultBlockState());
        assertFalse(world.canSeeSky(under), "stone");
    }
}
