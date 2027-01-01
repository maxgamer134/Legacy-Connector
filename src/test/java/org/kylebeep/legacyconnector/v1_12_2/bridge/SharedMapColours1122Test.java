package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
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

    /** 1.12.2 told a player's game whether a map follows its players; the game of today keeps false there. */
    @Test
    void aPlayersCopyFollowsThePlayers() {
        var copy = MapItemSavedData.createForClient((byte) 1, false, Level.OVERWORLD);
        assertFalse(copy.trackingPosition);
        assertTrue(MapData.mcc$get$trackingPosition(MapData.mcc$of("map_4", copy, true)));
        MapData held = MapData.mcc$of("map_4", copy, true);
        MapData.mcc$set$trackingPosition(held, false);
        assertFalse(MapData.mcc$get$trackingPosition(held));
        assertFalse(MapData.mcc$get$trackingPosition(MapData.mcc$of("map_4", copy, false)), "the server's map says it itself");
    }

    /** A mod that moves the map, or changes what it shows, changes the map itself, and sees what the game has now. */
    @Test
    void thePlaceIsTheMaps() {
        var map = new MapItemSavedData(64, 64, (byte) 1, false, false, false, Level.OVERWORLD);
        MapData held = MapData.mcc$of("map_4", map);
        assertEquals("64 64 1 0", MapData.mcc$get$xCenter(held) + " " + MapData.mcc$get$zCenter(held) + " " + MapData.mcc$get$scale(held) + " " + MapData.mcc$get$dimension(held));
        assertFalse(MapData.mcc$get$trackingPosition(held));
        held.calculateMapCenter(1000, -300, 2);
        MapData.mcc$set$scale(held, (byte) 2);
        MapData.mcc$set$dimension(held, 1);
        MapData.mcc$set$trackingPosition(held, true);
        MapData.mcc$set$unlimitedTracking(held, true);
        // 512 blocks wide: the squares begin at -64
        assertEquals("1216 -320 2 true true", map.centerX + " " + map.centerZ + " " + map.scale + " " + map.trackingPosition + " " + map.unlimitedTracking);
        assertSame(Level.END, map.dimension);
        map.centerZ = 12;
        assertEquals(12, MapData.mcc$get$zCenter(held));
        // a mod's own map keeps its values itself
        MapData own = new MapData("map_5");
        MapData.mcc$set$xCenter(own, 7);
        assertEquals(7, MapData.mcc$get$xCenter(own));
        assertEquals(1216, map.centerX);
    }
}
