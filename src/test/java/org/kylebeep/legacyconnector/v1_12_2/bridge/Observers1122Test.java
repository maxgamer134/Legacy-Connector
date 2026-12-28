package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ObserverBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.redstone.NeighborUpdater;
import net.minecraft.world.ticks.LevelChunkTicks;
import net.minecraft.world.ticks.LevelTicks;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;

/** The game's observers told by a 1.12.2 mod of a change beside them: one pulse for a change, and telling them ends. */
class Observers1122Test {
    private static final BlockPos CHANGED = new BlockPos(5, 70, 5);

    private final LevelTicks<Block> ticks = new LevelTicks<>(chunk -> true, () -> net.minecraft.util.profiling.InactiveProfiler.INSTANCE);
    private BlocksLevel level;
    private World world;
    private int told;
    private int pulses;
    /** A block here answers every update beside it by telling its own neighbours and observers, as mods' machines do. */
    private BlockPos noisy;

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @BeforeEach
    void place() throws ReflectiveOperationException {
        level = BlocksLevel.of(Map.of(CHANGED, Blocks.STONE.defaultBlockState())).withWorldData().withServer().writable();
        ticks.addContainer(ChunkPos.containing(CHANGED), new LevelChunkTicks<>());
        Allocated.set(level, ServerLevel.class, "blockTicks", ticks);
        Allocated.set(level, Level.class, "neighborUpdater", new NeighborUpdater() {
            @Override
            public void shapeUpdate(Direction direction, BlockState state, BlockPos pos, BlockPos from, int flags, int depth) {}

            @Override
            public void neighborChanged(BlockPos pos, Block block, BlockPos from) {
                assertTrue(++told < 1000, "the updates do not end");
                if (pos.equals(noisy)) world.notifyNeighborsOfStateChange(old(pos), legacyconnector.v1_12_2.net.minecraft.init.Blocks.STONE, true);
            }

            @Override
            public void neighborChanged(BlockState state, BlockPos pos, Block block, BlockPos from, boolean moving) {
                neighborChanged(pos, block, from);
            }
        });
        world = WorldBridge1122.wrap((Level) level);
    }

    private static legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos old(BlockPos pos) {
        return new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(pos.getX(), pos.getY(), pos.getZ());
    }

    private static BlockState watching(Direction facing) {
        return Blocks.OBSERVER.defaultBlockState().setValue(ObserverBlock.FACING, facing).setValue(ObserverBlock.POWERED, false);
    }

    private void change(BlockPos pos) {
        world.updateObservingBlocksAt(old(pos), legacyconnector.v1_12_2.net.minecraft.init.Blocks.STONE);
    }

    /** Runs what is due at the time. */
    private void run(long time) {
        ticks.tick(time, 100, (pos, block) -> {
            level.getBlockState(pos).tick(level, pos, level.random);
            if (level.getBlockState(pos).getValue(ObserverBlock.POWERED)) pulses++;
        });
    }

    @Test
    void oneChangeIsOnePulseHoweverOftenItIsTold() {
        var at = CHANGED.north();
        level.put(at, watching(Direction.SOUTH));
        for (int i = 0; i < 3; i++) change(CHANGED);
        assertEquals(1, ticks.count());
        run(1);
        assertFalse(level.getBlockState(at).getValue(ObserverBlock.POWERED), "two ticks later, not at once");
        run(2);
        assertTrue(level.getBlockState(at).getValue(ObserverBlock.POWERED));
        change(CHANGED);
        assertEquals(1, ticks.count(), "while it gives its signal it only waits for the end of it");
        run(4);
        assertFalse(level.getBlockState(at).getValue(ObserverBlock.POWERED));
        assertEquals(0, ticks.count());
        assertEquals(1, pulses);
    }

    @Test
    void oneThatLooksElsewhereIsNotStarted() {
        level.put(CHANGED.north(), watching(Direction.NORTH));
        level.put(CHANGED.above(), watching(Direction.EAST));
        change(CHANGED);
        assertEquals(0, ticks.count());
    }

    @Test
    void twoThatWatchEachOtherAreStartedOnceEach() {
        var other = CHANGED.north();
        level.put(CHANGED, watching(Direction.NORTH));
        level.put(other, watching(Direction.SOUTH));
        for (int i = 0; i < 2; i++) {
            change(CHANGED);
            change(other);
        }
        assertEquals(2, ticks.count());
    }

    @Test
    void aBlockThatTellsItsNeighboursInTurnEnds() {
        noisy = CHANGED;
        level.put(CHANGED.north(), watching(Direction.SOUTH));
        var beside = CHANGED.east();
        world.notifyNeighborsOfStateChange(old(beside), legacyconnector.v1_12_2.net.minecraft.init.Blocks.STONE, true);
        world.notifyNeighborsOfStateChange(old(beside), legacyconnector.v1_12_2.net.minecraft.init.Blocks.STONE, true);
        assertEquals(12 + 2 * 6, told);
        assertEquals(1, ticks.count());
        run(2);
        run(4);
        assertEquals(0, ticks.count());
        assertEquals(1, pulses);
    }
}
