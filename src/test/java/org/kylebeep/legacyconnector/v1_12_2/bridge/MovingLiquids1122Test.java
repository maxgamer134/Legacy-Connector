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
        assertFalse(MovingLiquids1122.placing(AT, Blocks.STONE.getDefaultState()));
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

    @Test
    void aStillBlockBeingPlacedStaysStill() throws Exception {
        var level = BlocksLevel.of(Map.of());
        var lava = net.minecraft.world.level.block.Blocks.LAVA.defaultBlockState();
        assertFalse(MovingLiquids1122.settled(AT), "the game's own liquid");
        assertTrue(MovingLiquids1122.placing(AT, Blocks.LAVA.getDefaultState()));
        try {
            assertTrue(MovingLiquids1122.settled(AT));
            assertFalse(MovingLiquids1122.settled(AT.above()), "another one");
            assertSame(Blocks.LAVA, read(level, lava).getBlock());
            assertTrue(MovingLiquids1122.placing(AT, Blocks.FLOWING_LAVA.getDefaultState()), "a mod's handler makes it flow");
            assertFalse(MovingLiquids1122.settled(AT));
            assertSame(Blocks.FLOWING_LAVA, read(level, lava).getBlock());
            MovingLiquids1122.placed();
        } finally {
            MovingLiquids1122.placed();
        }
        assertFalse(MovingLiquids1122.settled(AT));
    }

    /** The game schedules a new liquid's first update here; the place the layer hooks must be there. */
    @Test
    void theGameSchedulesTheFirstUpdateWhereItIsAsked() throws Exception {
        var node = new org.objectweb.asm.tree.ClassNode();
        try (var in = LiquidBlock.class.getResourceAsStream("LiquidBlock.class")) {
            new org.objectweb.asm.ClassReader(in).accept(node, 0);
        }
        int calls = 0;
        for (var method : node.methods) {
            if (!method.name.equals("onPlace")) continue;
            for (var insn : method.instructions) {
                if (insn instanceof org.objectweb.asm.tree.MethodInsnNode call && ("L" + call.owner + ";" + call.name + call.desc)
                        .equals("Lnet/minecraft/world/level/Level;scheduleTick(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/material/Fluid;I)V")) calls++;
            }
        }
        assertEquals(1, calls);
    }
}
