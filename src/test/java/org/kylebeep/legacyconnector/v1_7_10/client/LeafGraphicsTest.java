package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import testmod1710.GraphicsLeaves1710;
import testmod1710.OwnFlagLeaves1710;

/**
 * Natura 1.5.2 passes the game's graphics flag to its leaves from a render tick handler. A block model baked before that keeps the solid icon,
 * so such leaves have to be asked for their icon when the chunk is drawn.
 */
class LeafGraphicsTest {
    @BeforeAll
    static void boot() {
        org.kylebeep.legacyconnector.GameForTests.boot();
    }

    @Test
    void leavesThatFollowTheGraphicsFlagAreDrawnPerPlace() {
        assertNotNull(VanillaBlockRenderers.forBlock(new GraphicsLeaves1710(true), 0));
    }

    @Test
    void leavesWithOneIconKeepTheirModel() {
        assertNull(VanillaBlockRenderers.forBlock(new GraphicsLeaves1710(false), 0));
    }

    /** Biomes O' Plenty's leaves keep no flag: they take the icon that fits what the game's own leaves say. */
    @Test
    void leavesThatAskTheGamesLeavesAreDrawnPerPlace() {
        var game = (legacyconnector.v1_7_10.net.minecraft.block.BlockLeaves) legacyconnector.v1_7_10.net.minecraft.init.Blocks.leaves;
        Runnable before = LeafGraphics.flags(game);
        try {
            var leaves = new testmod1710.AskingLeaves1710();
            for (boolean fancy : new boolean[] {true, false}) {
                game.setGraphicsLevel(fancy);
                var icon = leaves.getIcon(0, 0);
                assertNotNull(VanillaBlockRenderers.forBlock(leaves, 0), "drawn from a model that keeps one level's icon");
                assertEquals(!fancy, game.isOpaqueCube(), "the game's leaves were left on the other level");
                assertEquals(icon, leaves.getIcon(0, 0));
            }
        } finally {
            before.run();
        }
    }

    /** Leaves nobody told a level have cut out icons and are not opaque; asking them for the icons of both levels must not leave them on one. */
    @Test
    void leavesNobodyToldAreAsBeforeOnceTheyWereAsked() {
        var leaves = new OwnFlagLeaves1710();
        assertFalse(leaves.isOpaqueCube());
        assertNotNull(VanillaBlockRenderers.forBlock(leaves, 0));
        assertFalse(leaves.isOpaqueCube(), "holes drawn solid, the neighbours' faces gone");
        assertEquals("not told", leaves.level());

        var second = new OwnFlagLeaves1710(); // shares a static flag with the first
        Runnable back = LeafGraphics.asDrawn(java.util.List.of(leaves, second));
        assertNotEquals("not told", leaves.level());
        back.run();
        assertEquals("not told", second.level());
        assertFalse(leaves.isOpaqueCube());
        assertEquals("not told", leaves.level());
    }
}
