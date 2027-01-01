package org.kylebeep.legacyconnector.v1_7_10.adapter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.EmptyBlockGetter;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.HostedBeds;
import org.kylebeep.legacyconnector.core.SolidFaces;
import testmod1710.HostBlocks1710;

/** Forge's bed methods and positional isNormalCube of a 1.7.10 block, asked through its modern block. */
class BlockHooks1710Test {
    private static final BlockPos AT = new BlockPos(1, 64, 2);

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        if (net.minecraft.core.registries.BuiltInRegistries.BLOCK instanceof net.minecraft.core.MappedRegistry<?> r) r.unfreeze();
    }

    @Test
    void aModsBedIsABed() {
        var bag = new HostBlocks1710.SleepingBag();
        var state = LegacyBlockAdapter.create(bag).block().defaultBlockState();
        assertTrue(state.getBlock() instanceof HostedBeds.Host);
        assertTrue(state.isBed(EmptyBlockGetter.INSTANCE, AT, null));
        assertEquals(Direction.EAST, state.getBedDirection(null, AT));
        state.setBedOccupied(null, AT, null, true);
        assertEquals(true, bag.occupied);
        var spot = state.getRespawnPosition(null, null, AT, 0).orElseThrow().position();
        assertEquals(3.5, spot.x);
        assertEquals(64.1, spot.y, 1e-6);
        assertEquals(2.5, spot.z);
    }

    @Test
    void anotherBlockIsNone() {
        var state = LegacyBlockAdapter.create(new HostBlocks1710.Plain()).block().defaultBlockState();
        assertFalse(state.isBed(EmptyBlockGetter.INSTANCE, AT, null));
        assertTrue(state.getRespawnPosition(null, null, AT, 0).isEmpty());
        assertTrue(state.isRedstoneConductor(EmptyBlockGetter.INSTANCE, AT));
    }

    @Test
    void theModSaysWhereItIsANormalCube() {
        var state = LegacyBlockAdapter.create(new HostBlocks1710.SleepingBag()).block().defaultBlockState();
        assertTrue(LegacyBlockCore.normalCube(EmptyBlockGetter.INSTANCE, AT, state));
        assertFalse(LegacyBlockCore.normalCube(EmptyBlockGetter.INSTANCE, AT.atY(0), state));
        // and so where its sides are solid
        assertTrue(SolidFaces.isSideSolid(state, EmptyBlockGetter.INSTANCE, AT, Direction.UP));
        assertFalse(SolidFaces.isSideSolid(state, EmptyBlockGetter.INSTANCE, AT.atY(0), Direction.UP));
        // redstone went by the answer without a position
        assertTrue(state.isRedstoneConductor(EmptyBlockGetter.INSTANCE, AT.atY(0)));
    }

    /** Forge 1.7.10 asked isNormalCube, not the box: torches, ladders and panes hold on a small block that calls itself a full cube. */
    @Test
    void aSmallBlockHoldsByBeingAFullCube() {
        var cube = LegacyBlockAdapter.create(new HostBlocks1710.SmallBox()).block().defaultBlockState();
        var none = LegacyBlockAdapter.create(new HostBlocks1710.SmallNoCube()).block().defaultBlockState();
        for (Direction face : Direction.values()) {
            assertTrue(((SolidFaces) cube.getBlock()).mcc$supports(cube, EmptyBlockGetter.INSTANCE, AT, face, net.minecraft.world.level.block.SupportType.FULL), "" + face);
            assertFalse(((SolidFaces) none.getBlock()).mcc$supports(none, EmptyBlockGetter.INSTANCE, AT, face, net.minecraft.world.level.block.SupportType.FULL), "" + face);
        }
    }

    /** {@code BlockVine} asked the block beside it for renderAsNormalBlock and a material that blocks movement, not for its box or its redstone. */
    @Test
    void aVineHangsOnASmallBlock() {
        assertTrue(holdsVine(new HostBlocks1710.SmallBox()));
        assertTrue(holdsVine(new HostBlocks1710.PowerStorage()));
        assertFalse(holdsVine(new HostBlocks1710.SmallNoCube()));
        assertFalse(holdsVine(new HostBlocks1710.Weed()));
    }

    private static boolean holdsVine(legacyconnector.v1_7_10.net.minecraft.block.Block block) {
        return ((SolidFaces) LegacyBlockAdapter.create(block).block()).mcc$holdsVine();
    }

    /** Fire asked {@code isFlammable} where it may stay ({@code BlockFire.canCatchFire}); only the chance to burn the block up is the number. */
    @Test
    void theModSaysWhereFireHolds() {
        for (var block : new legacyconnector.v1_7_10.net.minecraft.block.Block[] {new HostBlocks1710.Thatch(), new HostBlocks1710.OldThatch()}) {
            var state = LegacyBlockAdapter.create(block).block().defaultBlockState();
            assertTrue(state.isFlammable(EmptyBlockGetter.INSTANCE, AT, Direction.UP), block.getClass().getName());
            assertFalse(state.isFlammable(EmptyBlockGetter.INSTANCE, AT, Direction.NORTH), block.getClass().getName());
            assertEquals(0, state.getFlammability(EmptyBlockGetter.INSTANCE, AT, Direction.UP));
        }
        assertFalse(LegacyBlockAdapter.create(new HostBlocks1710.Plain()).block().defaultBlockState().isFlammable(EmptyBlockGetter.INSTANCE, AT, Direction.UP));
    }

    /** A redstone block of a mod (Forge's positional answer always true): a source, so nothing conducts through it. */
    @Test
    void aBlockThatGivesPowerDoesNotConduct() {
        var state = LegacyBlockAdapter.create(new HostBlocks1710.PowerStorage()).block().defaultBlockState();
        assertFalse(state.isRedstoneConductor(EmptyBlockGetter.INSTANCE, AT));
        assertTrue(LegacyBlockCore.normalCube(EmptyBlockGetter.INSTANCE, AT, state));
    }
}
