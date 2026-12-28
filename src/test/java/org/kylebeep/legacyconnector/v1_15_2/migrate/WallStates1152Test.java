package org.kylebeep.legacyconnector.v1_15_2.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.WallSide;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** The true and false sides of walls in files from before 1.16. */
class WallStates1152Test {
    @BeforeAll
    static void bootstrap() {
        net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void aMultipartConditionInTodaysWords() {
        assertEquals("low|tall", WallStates1152.condition(WallBlock.NORTH_WALL, "true"));
        assertEquals("none", WallStates1152.condition(WallBlock.NORTH_WALL, "false"));
        assertEquals("!low|tall", WallStates1152.condition(WallBlock.NORTH_WALL, "!true"));
        assertEquals("low|tall|none", WallStates1152.condition(WallBlock.NORTH_WALL, "true|false"));
        assertNull(WallStates1152.condition(WallBlock.NORTH_WALL, "low|tall"));
        assertNull(WallStates1152.condition(WallBlock.UP, "true"));
        assertNull(WallStates1152.condition(null, "true"));
        // the game reads them
        for (String old : new String[] {"true", "false", "!true", "!false"}) {
            var test = new net.minecraft.client.renderer.block.dispatch.multipart.KeyValueCondition("north", WallStates1152.condition(WallBlock.NORTH_WALL, old))
                    .getPredicate(Blocks.COBBLESTONE_WALL.getStateDefinition());
            boolean connected = old.equals("true") || old.equals("!false");
            for (WallSide side : WallSide.values()) {
                assertEquals(connected == (side != WallSide.NONE), test.test(Blocks.COBBLESTONE_WALL.defaultBlockState().setValue(WallBlock.NORTH_WALL, side)));
            }
        }
    }

    @Test
    void aMultipartConditionTakesLowAndTallForTrue() {
        BlockState wall = Blocks.COBBLESTONE_WALL.defaultBlockState();
        for (WallSide side : WallSide.values()) {
            BlockState state = wall.setValue(WallBlock.NORTH_WALL, side);
            assertEquals(side != WallSide.NONE, WallStates1152.side(WallBlock.NORTH_WALL, "true").test(state));
            assertEquals(side == WallSide.NONE, WallStates1152.side(WallBlock.NORTH_WALL, "false").test(state));
        }
        assertNull(WallStates1152.side(WallBlock.NORTH_WALL, "low"));
        assertNull(WallStates1152.side(WallBlock.UP, "true"));
        assertEquals(WallSide.LOW, WallStates1152.saved(WallBlock.NORTH_WALL, "true"));
        assertEquals(WallSide.NONE, WallStates1152.saved(WallBlock.NORTH_WALL, "false"));
        assertNull(WallStates1152.saved(WallBlock.NORTH_WALL, "tall"));
    }

    @Test
    void aVariantIsSplitIntoOldSidesAndTheRest() {
        var walls = Blocks.COBBLESTONE_WALL.getStateDefinition();
        WallStates1152.Variant old = WallStates1152.variant(walls, "east=true,north=false,up=true,west=low");
        assertEquals("up=true,west=low", old.rest());
        BlockState east = Blocks.COBBLESTONE_WALL.defaultBlockState().setValue(WallBlock.EAST_WALL, WallSide.TALL);
        assertTrue(old.sides().test(east));
        assertFalse(old.sides().test(east.setValue(WallBlock.NORTH_WALL, WallSide.LOW)));
        assertNull(WallStates1152.variant(walls, "east=low,up=true"));
        assertNull(WallStates1152.variant(Blocks.OAK_FENCE.getStateDefinition(), "east=true"));
    }
}
