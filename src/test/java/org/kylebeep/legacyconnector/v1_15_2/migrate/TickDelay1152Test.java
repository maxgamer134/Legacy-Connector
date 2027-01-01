package org.kylebeep.legacyconnector.v1_15_2.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;

import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_19_2.migrate.ButtonPress1192;

/** {@code Block.getTickDelay(level)}: a mod block's own number, and the numbers of the game's blocks as 1.13.2, 1.14.4 and 1.15.2 had them. */
class TickDelay1152Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    static class Hourglass extends Block {
        Hourglass() {
            super(null);
        }

        public int getTickDelay(LevelReader level) {
            return 4;
        }
    }

    @Test
    void aModsBlockAnswersItself() throws Exception {
        assertEquals(4, Misc1152.tickDelay(Allocated.of(Hourglass.class), null));
        assertEquals(4, Misc1152.tickDelay1165(Allocated.of(Hourglass.class), null));
        assertEquals(10, Misc1152.tickDelay1165(Blocks.OAK_BUTTON, null), "1.16.5 had one number for all blocks of the game");
    }

    @Test
    void theGamesBlocks() {
        Object[][] all = {{Blocks.STONE, 10}, {Blocks.STONE_PRESSURE_PLATE, 20}, {Blocks.HEAVY_WEIGHTED_PRESSURE_PLATE, 10}, {Blocks.BUBBLE_COLUMN, 5},
                {Blocks.OAK_BUTTON, 30}, {Blocks.STONE_BUTTON, 20}, {Blocks.COMMAND_BLOCK, 1}, {Blocks.DETECTOR_RAIL, 20}, {Blocks.DISPENSER, 4}, {Blocks.DROPPER, 4},
                {Blocks.DRAGON_EGG, 5}, {Blocks.SAND, 2}, {Blocks.FIRE, 30}, {Blocks.WATER, 5}, {Blocks.MAGMA_BLOCK, 20}, {Blocks.REDSTONE_TORCH, 2},
                {Blocks.REDSTONE_WALL_TORCH, 2}, {Blocks.SOUL_SAND, 20}, {Blocks.OAK_STAIRS, 10}};
        for (Object[] one : all) assertEquals(one[1], Misc1152.tickDelay((Block) one[0], null), one[0].toString());
    }
}
