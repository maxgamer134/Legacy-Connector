package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.block.BlockLiquid;
import legacyconnector.v1_12_2.net.minecraft.init.Blocks;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.ticks.LevelChunkTicks;
import net.minecraft.world.ticks.LevelTicks;
import net.minecraft.world.ticks.ScheduledTick;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;

/** A liquid that waits for its next update is the flowing block, as 1.12.2 had it until it settled. */
class MovingLiquids1122Test {
    private static final BlockPos AT = new BlockPos(3, 60, 3);

    @BeforeAll
    static void bootstrap() throws Exception {
        PopulationEvents1122Test.bootstrap();
        Blocks.STONE.getDefaultState();
        StatesBridge1122.forgetLegacy();
    }

    private static legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState read(BlocksLevel level, BlockState state) {
        return MovingLiquids1122.at(level, AT, state, StatesBridge1122.toLegacy(state));
    }

    @Test
    void aLiquidWithAnUpdateToComeMoves() throws Exception {
        var level = BlocksLevel.of(Map.of()).withServer();
        var updates = new LevelTicks<Fluid>(chunk -> true, () -> net.minecraft.util.profiling.InactiveProfiler.INSTANCE);
        updates.addContainer(new ChunkPos(AT), new LevelChunkTicks<>());
        Allocated.set(level, ServerLevel.class, "fluidTicks", updates);
        var lava = net.minecraft.world.level.block.Blocks.LAVA.defaultBlockState().setValue(LiquidBlock.LEVEL, 2);
        assertSame(Blocks.LAVA, read(level, lava).getBlock());
        updates.schedule(new ScheduledTick<>(lava.getFluidState().getType(), AT, 30L, 0L));
        assertSame(Blocks.FLOWING_LAVA, read(level, lava).getBlock());
        assertEquals(2, read(level, lava).getValue(BlockLiquid.LEVEL));
        updates.schedule(new ScheduledTick<>(Fluids.WATER, AT, 5L, 1L));
        var water = net.minecraft.world.level.block.Blocks.WATER.defaultBlockState();
        assertSame(Blocks.FLOWING_WATER, read(level, water).getBlock());
        assertSame(Blocks.STONE, MovingLiquids1122.at(level, AT, water, Blocks.STONE.getDefaultState()).getBlock());
    }

    @Test
    void aFlowingBlockBeingPlacedMovesAlready() throws Exception {
        var level = BlocksLevel.of(Map.of());
        var water = net.minecraft.world.level.block.Blocks.WATER.defaultBlockState();
        assertFalse(MovingLiquids1122.placing(AT, Blocks.WATER.getDefaultState()));
        assertTrue(MovingLiquids1122.placing(AT, Blocks.FLOWING_WATER.getDefaultState()));
        try {
            assertSame(Blocks.FLOWING_WATER, read(level, water).getBlock());
            assertTrue(MovingLiquids1122.placing(AT.above(), Blocks.FLOWING_LAVA.getDefaultState()));
            assertSame(Blocks.FLOWING_WATER, read(level, water).getBlock(), "one inside the other");
            MovingLiquids1122.placed();
        } finally {
            MovingLiquids1122.placed();
        }
        assertSame(Blocks.WATER, read(level, water).getBlock());
    }
}
