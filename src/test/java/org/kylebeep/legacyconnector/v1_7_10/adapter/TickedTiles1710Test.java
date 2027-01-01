package org.kylebeep.legacyconnector.v1_7_10.adapter;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** Which tile entities the world ticks: those that say so, and those a mod put into the world's list. */
class TickedTiles1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    /** Asks for no updates, and its update would fail: the base class of mods whose other tiles do tick. */
    private static final class Still extends TileEntity {
        @Override
        public boolean canUpdate() {
            return false;
        }

        @Override
        public void updateEntity() {
            throw new ClassCastException();
        }
    }

    @Test
    void aTileThatAsksForNoUpdatesIsLeftAlone() {
        assertFalse(LegacyBlockEntity.ticks(new Still()));
    }

    @Test
    void aTileTheModPutIntoTheListIsTicked() {
        var tile = new Still();
        tile.mcc$modTicked = true;
        assertTrue(LegacyBlockEntity.ticks(tile));
        tile.mcc$unlisted = true;
        assertFalse(LegacyBlockEntity.ticks(tile));
    }
}
