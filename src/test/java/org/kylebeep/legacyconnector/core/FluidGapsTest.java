package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;

/** 1.12.2's BlockDynamicLiquid.updateTick asked once, about the place that would become a source, and only between two of them. */
class FluidGapsTest {
    private static final BlockPos GAP = new BlockPos(0, 70, 0);
    private static final BlockState WATER = Blocks.WATER.defaultBlockState(), AIR = Blocks.AIR.defaultBlockState();

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private final List<String> asked = new ArrayList<>();

    private Boolean ask(BlocksLevel level, BlockPos source, Boolean answer) {
        return FluidGaps.answer(level, source, WATER, (pos, state) -> {
            asked.add(pos.toShortString() + " " + (state == WATER ? "water" : "air"));
            return answer;
        });
    }

    @Test
    void theGapIsAskedAboutOnce() throws ReflectiveOperationException {
        var level = BlocksLevel.of(Map.of(GAP.east(), WATER, GAP.west(), WATER));
        FluidGaps.working(level, GAP, AIR, () -> {
            assertEquals(false, ask(level, GAP.east(), false));
            assertEquals(false, ask(level, GAP.west(), true), "the first answer holds");
            return null;
        });
        assertEquals(List.of("0, 70, 0 air"), asked);
        FluidGaps.working(level, GAP, AIR, () -> {
            assertEquals(true, ask(level, GAP.west(), true));
            return null;
        });
        assertEquals(2, asked.size());
    }

    @Test
    void oneSourceAloneIsNoQuestion() throws ReflectiveOperationException {
        var level = BlocksLevel.of(Map.of(GAP.east(), WATER));
        FluidGaps.working(level, GAP, AIR, () -> {
            assertNull(ask(level, GAP.east(), false));
            return null;
        });
        assertEquals(List.of(), asked);
    }

    @Test
    void withoutAGapTheSourceItselfIsAskedAbout() throws ReflectiveOperationException {
        var level = BlocksLevel.of(Map.of(GAP.east(), WATER));
        assertEquals(true, ask(level, GAP.east(), true));
        assertEquals(List.of("1, 70, 0 water"), asked);
    }
}
