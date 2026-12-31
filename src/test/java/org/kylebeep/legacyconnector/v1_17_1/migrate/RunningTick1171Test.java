package org.kylebeep.legacyconnector.v1_17_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.ticks.LevelChunkTicks;
import net.minecraft.world.ticks.LevelTicks;
import net.minecraft.world.ticks.ScheduledTick;
import net.minecraft.world.ticks.TickPriority;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** What 1.17.1 and older handed over as a {@code TickNextTickData}, and the tag collections of Forge's own registries. */
class RunningTick1171Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @Test
    void theTickThatRunsIsFoundWithItsTimeAndPriority() {
        LevelTicks<Block> ticks = new LevelTicks<>(chunk -> true, () -> net.minecraft.util.profiling.InactiveProfiler.INSTANCE);
        BlockPos a = new BlockPos(1, 2, 3), b = new BlockPos(1, 2, 4);
        ticks.addContainer(new ChunkPos(a), new LevelChunkTicks<>());
        ticks.schedule(new ScheduledTick<>(Blocks.STONE, a, 5, TickPriority.HIGH, 0));
        ticks.schedule(new ScheduledTick<>(Blocks.DIRT, b, 6, TickPriority.LOW, 1));
        int[] ran = new int[1];
        ticks.tick(10, 100, (pos, block) -> {
            ran[0]++;
            var tick = ServerTickList1171.lastRun(ticks, pos, block);
            assertEquals(pos, tick.pos);
            assertEquals(block, tick.getType());
            assertEquals(block == Blocks.STONE ? 5 : 6, tick.triggerTick);
            assertEquals(block == Blocks.STONE ? TickPriority.HIGH : TickPriority.LOW, tick.priority);
            assertNull(ServerTickList1171.lastRun(ticks, pos.above(), block), "another place");
        });
        assertEquals(2, ran[0]);
        assertEquals(a, ServerTickList1171.runningBlock(a, Blocks.STONE).pos, "without a server: the place and the block");
    }

    /** Forge 36's {@code ITagCollectionSupplier.getCustomTagTypes()}; found by name, as a translated mod's call links. */
    @Test
    void theSupplierTellsItsCustomTagTypes() throws Exception {
        var method = TagContainer1171.class.getMethod("getCustomTagTypes");
        assertEquals(Map.class, method.getReturnType());
        assertTrue(((Map<?, ?>) method.invoke(TagContainer1171.EMPTY)).isEmpty());
        assertEquals(org.kylebeep.legacyconnector.v1_16_5.migrate.ForgeTagHandler1165.getCustomTagTypes().keySet(), ((Map<?, ?>) method.invoke(TagContainer1171.host())).keySet());
    }
}
