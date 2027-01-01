package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

/** A legacy write puts updates off only within two blocks of a chunk that is not loaded. */
class NeighbourUpdatesTest {
    private static final NeighbourUpdates.Loaded WEST_MISSING = (cx, cz) -> cx >= 0;

    @Test
    void onlyBesideTheMissingChunk() {
        assertTrue(NeighbourUpdates.besideMissing(new BlockPos(0, 64, 8), WEST_MISSING));
        assertTrue(NeighbourUpdates.besideMissing(new BlockPos(1, 64, 8), WEST_MISSING));
        assertFalse(NeighbourUpdates.besideMissing(new BlockPos(2, 64, 8), WEST_MISSING));
        assertFalse(NeighbourUpdates.besideMissing(new BlockPos(15, 64, 8), WEST_MISSING));
    }

    @Test
    void theDiagonalChunkCounts() {
        assertTrue(NeighbourUpdates.besideMissing(new BlockPos(-1, 64, 15), (cx, cz) -> !(cx == 0 && cz == 1)));
        assertFalse(NeighbourUpdates.besideMissing(new BlockPos(-1, 64, 8), (cx, cz) -> !(cx == 0 && cz == 1)));
    }

    @Test
    void theMiddleOfAChunkAsksNothing() {
        assertFalse(NeighbourUpdates.besideMissing(new BlockPos(8, 64, -8), (cx, cz) -> {
            throw new AssertionError("asked for a chunk");
        }));
    }

    /** Up to 1.12 a write without flag 1 told nobody: what stands beside it stays, but still connects. */
    @Test
    void aQuietWriteTakesNothingAway() {
        org.kylebeep.legacyconnector.GameForTests.boot();
        var air = net.minecraft.world.level.block.Blocks.AIR.defaultBlockState();
        var fence = net.minecraft.world.level.block.Blocks.OAK_FENCE.defaultBlockState();
        int after = NeighbourUpdates.quiet(2) & ~33; // as the game hands the flags on
        assertTrue(NeighbourUpdates.stays(fence, air, after));
        assertFalse(NeighbourUpdates.stays(fence, fence.setValue(net.minecraft.world.level.block.FenceBlock.NORTH, true), after));
        assertFalse(NeighbourUpdates.stays(fence, air, NeighbourUpdates.quiet(3) & ~33));
        org.junit.jupiter.api.Assertions.assertEquals(2, NeighbourUpdates.quiet(2) & 0xFFFF);
        org.junit.jupiter.api.Assertions.assertEquals(18, NeighbourUpdates.quiet(18));
    }

    /** When the mod tells them, what has no support goes; an observer hears nothing of the question. */
    @Test
    void aToldBlockWithoutSupportGoes() throws Exception {
        org.kylebeep.legacyconnector.GameForTests.boot();
        var at = new BlockPos(5, 64, 5);
        var torch = net.minecraft.world.level.block.Blocks.TORCH.defaultBlockState();
        var stone = net.minecraft.world.level.block.Blocks.STONE.defaultBlockState();
        var upper = net.minecraft.world.level.block.Blocks.OAK_DOOR.defaultBlockState().setValue(net.minecraft.world.level.block.DoorBlock.HALF,
                net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER);
        var bare = org.kylebeep.legacyconnector.BlocksLevel.of(java.util.Map.of());
        var floor = org.kylebeep.legacyconnector.BlocksLevel.of(java.util.Map.of(at.below(), stone));
        assertTrue(NeighbourUpdates.told(torch, bare, at).isAir());
        assertFalse(NeighbourUpdates.told(torch, floor, at).isAir());
        assertTrue(NeighbourUpdates.told(upper, floor, at).isAir());
        assertFalse(NeighbourUpdates.told(stone, bare, at).isAir());
        assertFalse(NeighbourUpdates.told(net.minecraft.world.level.block.Blocks.OBSERVER.defaultBlockState(), bare, at).isAir());
    }

    /** {@code BlockVine.recheckGrownSides}: told, it keeps the sides that hang on something; a quiet write takes none. */
    @Test
    void aVineKeepsTheSidesThatHold() throws Exception {
        org.kylebeep.legacyconnector.GameForTests.boot();
        var at = new BlockPos(5, 64, 5);
        var stone = net.minecraft.world.level.block.Blocks.STONE.defaultBlockState();
        var one = net.minecraft.world.level.block.Blocks.VINE.defaultBlockState().setValue(net.minecraft.world.level.block.VineBlock.NORTH, true);
        var two = one.setValue(net.minecraft.world.level.block.VineBlock.EAST, true);
        var wall = org.kylebeep.legacyconnector.BlocksLevel.of(java.util.Map.of(at.north(), stone));
        assertEquals(one, NeighbourUpdates.told(two, wall, at));
        assertEquals(one, NeighbourUpdates.told(one, wall, at));
        assertTrue(NeighbourUpdates.told(two, org.kylebeep.legacyconnector.BlocksLevel.of(java.util.Map.of()), at).isAir());
        assertTrue(NeighbourUpdates.stays(two, one, NeighbourUpdates.quiet(2)));
        assertFalse(NeighbourUpdates.stays(two, one, 3));
    }

    /** 1.7.10 and 1.12.2 alike: the lower half of a door or a tall plant goes when it is told that nothing stands on it, though its ground is there. */
    @Test
    void halfADoorOrTallPlantGoes() throws Exception {
        org.kylebeep.legacyconnector.GameForTests.boot();
        var at = new BlockPos(5, 64, 5);
        var half = net.minecraft.world.level.block.state.properties.BlockStateProperties.DOUBLE_BLOCK_HALF;
        var above = net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER;
        for (var block : new net.minecraft.world.level.block.Block[] {net.minecraft.world.level.block.Blocks.OAK_DOOR,
                net.minecraft.world.level.block.Blocks.IRON_DOOR, net.minecraft.world.level.block.Blocks.SUNFLOWER, net.minecraft.world.level.block.Blocks.TALL_GRASS}) {
            var ground = (block instanceof net.minecraft.world.level.block.DoorBlock ? net.minecraft.world.level.block.Blocks.STONE
                    : net.minecraft.world.level.block.Blocks.FARMLAND).defaultBlockState();
            var lower = block.defaultBlockState();
            var upper = lower.setValue(half, above);
            var alone = org.kylebeep.legacyconnector.BlocksLevel.of(java.util.Map.of(at.below(), ground, at, lower));
            var whole = org.kylebeep.legacyconnector.BlocksLevel.of(java.util.Map.of(at.below(), ground, at, lower, at.above(), upper));
            assertTrue(NeighbourUpdates.told(lower, alone, at).isAir(), block + " without its upper half");
            assertEquals(lower, NeighbourUpdates.told(lower, whole, at), block + " whole");
            assertEquals(upper, NeighbourUpdates.told(upper, whole, at.above()), block + " whole");
            var top = org.kylebeep.legacyconnector.BlocksLevel.of(java.util.Map.of(at.below(), ground, at, upper));
            assertTrue(NeighbourUpdates.told(upper, top, at).isAir(), block + " without its lower half");
        }
    }

    /** {@code BlockBed.neighborChanged}: half a bed goes when it is told, though it needs no ground. */
    @Test
    void halfABedGoes() throws Exception {
        org.kylebeep.legacyconnector.GameForTests.boot();
        var at = new BlockPos(5, 64, 5);
        var part = net.minecraft.world.level.block.BedBlock.PART;
        var foot = net.minecraft.world.level.block.Blocks.RED_BED.defaultBlockState(); // facing north
        var head = foot.setValue(part, net.minecraft.world.level.block.state.properties.BedPart.HEAD);
        assertTrue(NeighbourUpdates.told(foot, org.kylebeep.legacyconnector.BlocksLevel.of(java.util.Map.of()), at).isAir());
        assertTrue(NeighbourUpdates.told(head, org.kylebeep.legacyconnector.BlocksLevel.of(java.util.Map.of(at.north(), foot)), at).isAir());
        assertEquals(foot, NeighbourUpdates.told(foot, org.kylebeep.legacyconnector.BlocksLevel.of(java.util.Map.of(at.north(), head)), at));
        assertEquals(head, NeighbourUpdates.told(head, org.kylebeep.legacyconnector.BlocksLevel.of(java.util.Map.of(at.south(), foot)), at));
    }

    /** {@code BlockBush.updateTick}: plants looked for their ground without being told; the look comes at a time the place gives, 1365 ticks away on average. */
    @Test
    void plantsLookThemselves() {
        org.kylebeep.legacyconnector.GameForTests.boot();
        for (var plant : new net.minecraft.world.level.block.Block[] {net.minecraft.world.level.block.Blocks.SHORT_GRASS, net.minecraft.world.level.block.Blocks.POPPY,
                net.minecraft.world.level.block.Blocks.TALL_GRASS, net.minecraft.world.level.block.Blocks.DEAD_BUSH, net.minecraft.world.level.block.Blocks.WHEAT,
                net.minecraft.world.level.block.Blocks.COCOA, net.minecraft.world.level.block.Blocks.SUGAR_CANE}) assertTrue(NeighbourUpdates.checksItself(plant.defaultBlockState()), plant.toString());
        for (var other : new net.minecraft.world.level.block.Block[] {net.minecraft.world.level.block.Blocks.VINE, net.minecraft.world.level.block.Blocks.TORCH,
                net.minecraft.world.level.block.Blocks.OAK_DOOR}) assertFalse(NeighbourUpdates.checksItself(other.defaultBlockState()), other.toString());
        long sum = 0;
        for (int i = 0; i < 4096; i++) {
            var at = new BlockPos(i & 63, 64, i >> 6);
            int delay = NeighbourUpdates.delay(at, 3);
            assertTrue(delay >= 1 && delay <= 2730, "" + delay);
            assertEquals(delay, NeighbourUpdates.delay(at, 3));
            sum += delay;
        }
        assertTrue(sum / 4096 > 1200 && sum / 4096 < 1530, "" + sum / 4096);
    }

    /** A building that reaches past the land being generated: its wall there waits, so nobody can say yet that the torch on it has none. */
    @Test
    void whatHangsOnABlockThatWaitsStays() throws Exception {
        org.kylebeep.legacyconnector.GameForTests.boot();
        var torch = net.minecraft.world.level.block.Blocks.WALL_TORCH.defaultBlockState().setValue(net.minecraft.world.level.block.WallTorchBlock.FACING, net.minecraft.core.Direction.WEST);
        var region = org.kylebeep.legacyconnector.GenRegionForTests.empty();
        for (int x : new int[] {20, 31}) region.setBlock(new BlockPos(x, 64, 5), torch, 2);
        NeighbourUpdates.toldInRegion(region, new BlockPos(20, 64, 5));
        NeighbourUpdates.toldInRegion(region, new BlockPos(31, 64, 5));
        assertTrue(region.getBlockState(new BlockPos(20, 64, 5)).isAir(), "nothing there and nothing waits");
        assertEquals(torch, region.getBlockState(new BlockPos(31, 64, 5)), "chunk 2, 0 is past the land");
    }

    private static java.util.List<BlockPos> looks(java.util.Map<BlockPos, net.minecraft.world.level.block.state.BlockState> blocks, BlockPos at) throws Exception {
        var level = org.kylebeep.legacyconnector.BlocksLevel.of(blocks).withWorldData();
        var asked = new java.util.ArrayList<BlockPos>();
        org.kylebeep.legacyconnector.Allocated.set(level, net.minecraft.server.level.ServerLevel.class, "blockTicks",
                new net.minecraft.world.ticks.LevelTicks<net.minecraft.world.level.block.Block>(p -> true, () -> net.minecraft.util.profiling.InactiveProfiler.INSTANCE) {
                    @Override
                    public void schedule(net.minecraft.world.ticks.ScheduledTick<net.minecraft.world.level.block.Block> tick) {
                        asked.add(tick.pos());
                    }
                });
        NeighbourUpdates.checkLater(level, at);
        return asked;
    }

    /** {@code BlockDoublePlant.canBlockStay}: the lower half looks for its upper one at a random tick, not only for its ground. */
    @Test
    void aLowerHalfLeftAloneLooksToo() throws Exception {
        org.kylebeep.legacyconnector.GameForTests.boot();
        var at = new BlockPos(5, 64, 5);
        var half = net.minecraft.world.level.block.state.properties.BlockStateProperties.DOUBLE_BLOCK_HALF;
        var ground = net.minecraft.world.level.block.Blocks.FARMLAND.defaultBlockState();
        for (var block : new net.minecraft.world.level.block.Block[] {net.minecraft.world.level.block.Blocks.SUNFLOWER, net.minecraft.world.level.block.Blocks.TALL_GRASS}) {
            var lower = block.defaultBlockState();
            var upper = lower.setValue(half, net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER);
            assertEquals(java.util.List.of(at), looks(java.util.Map.of(at.below(), ground, at, lower), at), block + " without its upper half");
            var whole = java.util.Map.of(at.below(), ground, at, lower, at.above(), upper);
            assertEquals(java.util.List.of(), looks(whole, at), block + " whole");
            assertEquals(java.util.List.of(), looks(whole, at.above()), block + " whole");
            assertEquals(java.util.List.of(at), looks(java.util.Map.of(at, lower, at.above(), upper), at), block + " without ground");
        }
    }

    /** {@code BlockStaticLiquid} of 1.7.10 and 1.12.2 moved when it was told that something beside it changed: a quiet write told it nothing. */
    @Test
    void stillLiquidBesideAQuietWriteStays() throws Exception {
        org.kylebeep.legacyconnector.GameForTests.boot();
        var at = new BlockPos(5, 64, 5);
        int quiet = NeighbourUpdates.quiet(2) & ~33, told = NeighbourUpdates.quiet(3) & ~33;
        for (var liquid : java.util.List.of(net.minecraft.world.level.block.Blocks.WATER, net.minecraft.world.level.block.Blocks.LAVA)) {
            var level = org.kylebeep.legacyconnector.BlocksLevel.of(java.util.Map.of(at, liquid.defaultBlockState()));
            assertTrue(NeighbourUpdates.staysStill(level, at, quiet), liquid.toString());
            assertFalse(NeighbourUpdates.staysStill(level, at, told), liquid.toString());
        }
        var fence = org.kylebeep.legacyconnector.BlocksLevel.of(java.util.Map.of(at, net.minecraft.world.level.block.Blocks.OAK_FENCE.defaultBlockState()));
        assertFalse(NeighbourUpdates.staysStill(fence, at, quiet), "a fence still connects");
    }
}
