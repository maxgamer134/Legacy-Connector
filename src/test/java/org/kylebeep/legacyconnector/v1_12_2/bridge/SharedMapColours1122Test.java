package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_12_2.net.minecraft.world.storage.MapData;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** The map data a mod holds is the map: it sees what is drawn after it asked, and what it paints is on the map. */
class SharedMapColours1122Test {
    @BeforeAll
    static void bootstrap() {
        GameForTests.boot();
    }

    @Test
    void theColoursAreTheMaps() {
        var map = MapItemSavedData.createFresh(0, 0, (byte) 0, true, false, Level.OVERWORLD);
        MapData held = MapData.mcc$of("map_3", map);
        map.setColor(5, 9, (byte) 44);
        assertEquals(44, held.colors[5 + 9 * 128]);

        map.setDirty(false);
        held.colors[7 + 2 * 128] = 13;
        assertFalse(map.isDirty());
        held.updateMapData(7, 2);
        assertEquals(13, map.colors[7 + 2 * 128]);
        assertTrue(map.isDirty(), "it is saved");
    }
}
