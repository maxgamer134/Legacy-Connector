package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.material.Material;
import legacyconnector.v1_12_2.net.minecraft.block.state.BlockFaceShape;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraft.util.math.AxisAlignedBB;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.IBlockAccess;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GenRegionForTests;

/** 1.12.2's Block.getBlockFaceShape says SOLID for every face of a block that does not override it, small or not: vines hung on a mod's bush and on its boards. */
class HangsOnOldBlocks1122Test {
    static class Small extends Block {
        Small() {
            super(Material.WOOD);
        }

        @Override
        public AxisAlignedBB getBoundingBox(IBlockState state, IBlockAccess world, BlockPos pos) {
            return new AxisAlignedBB(0.25, 0, 0.25, 0.75, 0.75, 0.75);
        }
    }

    /** Nothing collides with it. */
    static class Bush extends Small {
        @Override
        public AxisAlignedBB getCollisionBoundingBox(IBlockState state, IBlockAccess world, BlockPos pos) {
            return NULL_AABB;
        }
    }

    static class EastOnly extends Small {
        @Override
        public BlockFaceShape getBlockFaceShape(IBlockAccess world, IBlockState state, BlockPos pos, EnumFacing face) {
            return face == EnumFacing.EAST ? BlockFaceShape.SOLID : BlockFaceShape.UNDEFINED;
        }
    }

    /** Leaves in a small box: SOLID by their faces, but on the list of blocks nothing is attached to. */
    static class SmallLeaves extends legacyconnector.v1_12_2.net.minecraft.block.BlockLeaves {
        @Override
        public legacyconnector.v1_12_2.net.minecraft.block.BlockPlanks.EnumType getWoodType(int meta) {
            return null;
        }

        @Override
        public AxisAlignedBB getBoundingBox(IBlockState state, IBlockAccess world, BlockPos pos) {
            return new AxisAlignedBB(0.25, 0, 0.25, 0.75, 0.75, 0.75);
        }

        @Override
        public IBlockState getStateFromMeta(int meta) {
            return getDefaultState();
        }

        @Override
        public int getMetaFromState(IBlockState state) {
            return 0;
        }
    }

    /** The box is small and the block says so. */
    static class SmallNoCube extends Small {
        @Override
        public boolean isFullCube(IBlockState state) {
            return false;
        }
    }

    private static final net.minecraft.core.BlockPos AT = new net.minecraft.core.BlockPos(5, 70, 5);
    private static BlockState small, bush, eastOnly, smallLeaves;

    @BeforeAll
    static void boot() throws Exception {
        RegistryOverride1122Test.bootstrap();
        small = hosted(new Small(), "small");
        bush = hosted(new Bush(), "bush");
        eastOnly = hosted(new EastOnly(), "east_only");
        smallLeaves = hosted(new SmallLeaves(), "small_leaves");
    }

    @AfterAll
    static void freezeAgain() {
        RegistryOverride1122Test.freezeAgain();
    }

    private static BlockState hosted(Block block, String name) {
        block.setRegistryName(new ResourceLocation("lchangs", name));
        Registries1122.BLOCKS.register(block);
        var state = BlockBridge1122.modern(block).defaultBlockState();
        state.initCache(); // the game does this for every state once all blocks are registered
        return state;
    }

    /** The faces of the block at {@link #AT} the game's blocks can hang on. */
    private static String faces(BlockState state) throws ReflectiveOperationException {
        var region = GenRegionForTests.readable();
        region.setBlock(AT, state, 2);
        var out = new StringBuilder();
        for (Direction face : Direction.values()) if (state.isFaceSturdy(region, AT, face)) out.append(face.getName().charAt(0));
        return out.toString();
    }

    @Test
    void everyFaceButTheTopHoldsWhatHangsOnIt() throws ReflectiveOperationException {
        assertEquals("dnswe", faces(small));
        assertEquals("dnswe", faces(bush));
    }

    /** Forge's {@code World.isSideSolid} asks {@code Block.isSideSolid} alone, a normal cube by default: what may hang on the face has no part in it. */
    @Test
    void aFaceThatHoldsIsNoSolidSide() throws ReflectiveOperationException {
        var noCube = hosted(new SmallNoCube(), "side_no_cube");
        for (Direction face : Direction.values()) {
            var side = EnumFacing.byName(face.getName());
            var at = new BlockPos(AT.getX(), AT.getY(), AT.getZ());
            assertFalse(WorldBridge1122.access(only(noCube)).isSideSolid(at, side, false), "no full cube " + face);
            assertTrue(WorldBridge1122.access(only(small)).isSideSolid(at, side, false), "full cube by its word " + face);
        }
        assertEquals("dnswe", faces(noCube));
    }

    /** This block everywhere, as a view that is no world. */
    private static net.minecraft.world.level.BlockGetter only(BlockState state) {
        return new net.minecraft.world.level.BlockGetter() {
            @Override
            public net.minecraft.world.level.block.entity.BlockEntity getBlockEntity(net.minecraft.core.BlockPos pos) {
                return null;
            }

            @Override
            public BlockState getBlockState(net.minecraft.core.BlockPos pos) {
                return state;
            }

            @Override
            public net.minecraft.world.level.material.FluidState getFluidState(net.minecraft.core.BlockPos pos) {
                return state.getFluidState();
            }

            @Override
            public int getHeight() {
                return 256;
            }

            @Override
            public int getMinBuildHeight() {
                return 0;
            }
        };
    }

    @Test
    void aBlockThatSaysOtherwiseIsHeard() throws ReflectiveOperationException {
        assertEquals("e", faces(eastOnly));
    }

    /** Bush to the west, board to the east and air behind: the vine of an old building keeps two of its three sides. */
    @Test
    void aVineKeepsTheSidesOnTheModsBlocks() throws ReflectiveOperationException {
        var region = GenRegionForTests.readable();
        region.setBlock(AT.west(), bush, 2);
        region.setBlock(AT.east(), small, 2);
        BlockState vine = Blocks.VINE.defaultBlockState().setValue(VineBlock.WEST, true).setValue(VineBlock.EAST, true).setValue(VineBlock.NORTH, true);
        for (Direction side : Direction.values()) vine = vine.updateShape(side, region.getBlockState(AT.relative(side)), region, AT, AT.relative(side));
        assertTrue(vine.getValue(VineBlock.WEST));
        assertTrue(vine.getValue(VineBlock.EAST));
        assertFalse(vine.getValue(VineBlock.NORTH));
    }

    /** Whether the block at {@link #AT} joins the old block to its east, asked as the game does when a neighbour changes. */
    private static boolean joins(net.minecraft.world.level.block.Block modern, BlockState east) throws ReflectiveOperationException {
        var region = GenRegionForTests.readable();
        region.setBlock(AT.east(), east, 2);
        return modern.defaultBlockState().updateShape(Direction.EAST, east, region, AT, AT.east()).getValue(net.minecraft.world.level.block.PipeBlock.EAST);
    }

    /** 1.12.2's BlockFence and BlockPane join a face that says SOLID, whatever the block's box, unless the block is on their lists. */
    @Test
    void fencesAndPanesAskTheFace() throws ReflectiveOperationException {
        for (var modern : new net.minecraft.world.level.block.Block[] {Blocks.OAK_FENCE, Blocks.NETHER_BRICK_FENCE, Blocks.GLASS_PANE, Blocks.IRON_BARS}) {
            assertTrue(joins(modern, small), modern + " beside a small block");
            assertTrue(joins(modern, bush), modern + " beside a bush");
            assertFalse(joins(modern, eastOnly), modern + " beside a block whose west face says no");
            assertFalse(joins(modern, smallLeaves), modern + " beside leaves");
        }
    }

    /** The question came with 1.12: a mod of an older version hosted here is not judged by it. */
    @Test
    void onlyModsOfThatVersionAreAsked() {
        var block = new Small();
        assertTrue(BlockFaces1122.holdsByFaceShape(block, ""));
        assertTrue(BlockFaces1122.holdsByFaceShape(block, "1.12.2"));
        for (String older : new String[] {"1.8.9", "1.9.4", "1.10.2", "1.11.2"}) assertFalse(BlockFaces1122.holdsByFaceShape(block, older), older);
        assertFalse(BlockFaces1122.holdsByFaceShape(new SmallLeaves(), ""));
    }

    /** Hosted as if its mod had been written for that version. */
    private static BlockState from(String version, Block block, String name) throws ReflectiveOperationException {
        var state = hosted(block, name);
        var core = org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122PlainBlock.class.getDeclaredField("core");
        core.setAccessible(true);
        var written = org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122BlockCore.class.getDeclaredField("writtenFor");
        written.setAccessible(true);
        written.set(core.get(state.getBlock()), version);
        state.initCache();
        return state;
    }

    /** Up to 1.11.2 torches, ladders, vines and fences go by the block calling itself a full cube, whatever its box; in 1.12.2 that no longer matters. */
    @Test
    void olderModsHoldByBeingAFullCube() throws ReflectiveOperationException {
        for (String older : new String[] {"1.8.9", "1.9.4", "1.10.2", "1.11.2"}) {
            String n = older.replace('.', '_');
            assertEquals("dnswe", faces(from(older, new Small(), "cube_" + n)), older);
            assertEquals("", faces(from(older, new SmallNoCube(), "no_cube_" + n)), older);
            assertEquals("", faces(from(older, new SmallLeaves(), "leaves_" + n)), older);
        }
        assertEquals("dnswe", faces(hosted(new SmallNoCube(), "no_cube_1_12_2")));
    }
}
