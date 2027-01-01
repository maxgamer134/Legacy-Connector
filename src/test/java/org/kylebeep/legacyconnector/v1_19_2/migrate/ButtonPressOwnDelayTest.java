package org.kylebeep.legacyconnector.v1_19_2.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;

import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.GenRegionForTests;

/** Until 1.15.2 a button stayed pressed for its tick delay, asked with the world; from 1.16 on for its press duration, and the tick delay meant nothing to it. */
class ButtonPressOwnDelayTest {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    static class ByTheWorld extends Block {
        ByTheWorld() {
            super(null);
        }

        public int getTickDelay(LevelReader level) {
            return level.getMaxBuildHeight() == 256 ? 4 : 5;
        }
    }

    @Test
    void theDelayCountsUntil1152Only() throws Exception {
        var level = GenRegionForTests.empty();
        var button = Allocated.of(ByTheWorld.class);
        for (String source : new String[] {"1.13.2", "1.14.4", "1.15.2"}) assertEquals(4, ButtonPress1192.ticks(button, level, 30, source), source);
        for (String source : new String[] {"1.16.5", "1.18.2", "1.20.1", ""}) assertEquals(30, ButtonPress1192.ticks(button, level, 30, source), source);
    }
}
