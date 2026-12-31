package org.kylebeep.legacyconnector.v1_19_2.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** Which blocks keep the old answer to "is there room for water": waterlogged ones of mods made for 1.19.2 or older, nobody else's. */
class WetBlocks1192Test {
    @BeforeAll
    static void game() {
        GameForTests.boot();
    }

    @Test
    void theVersionsThatSaidNo() {
        for (String v : new String[] {"1.13.2", "1.14.4", "1.15.2", "1.16.5", "1.17.1", "1.18.2", "1.19.2"}) assertEquals(true, Blocks1192.noMoreWater(v), v);
        assertEquals(false, Blocks1192.noMoreWater("1.20.1"));
    }

    @Test
    void theGamesOwnBlocksKeepTheirs() {
        assertFalse(Blocks1192.oldWetBlock(Blocks.STONE_SLAB.defaultBlockState().setValue(BlockStateProperties.WATERLOGGED, true)));
        assertFalse(Blocks1192.oldWetBlock(Blocks.STONE.defaultBlockState()));
    }
}
