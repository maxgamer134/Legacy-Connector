package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;

import legacyconnector.v1_7_10.net.minecraft.network.play.server.S34PacketMaps;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import legacyconnector.v1_7_10.net.minecraft.world.storage.MapData;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** A map packet a mod sends as it is ends in the client's data of that map, which the mod's map item draws. */
class Maps1710Test {
    @BeforeAll
    static void bootstrap() {
        GameForTests.boot();
    }

    /** A mod that moves one of the game's maps moves the map itself, and sees where the game has it now. */
    @Test
    void aMapIsMoved() throws Exception {
        var map = new MapItemSavedData(64, 64, (byte) 1, true, false, false, Level.OVERWORLD);
        var view = legacyconnector.v1_7_10.net.minecraft.item.ItemMap.class.getDeclaredMethod("mcc$view", int.class, MapItemSavedData.class);
        view.setAccessible(true);
        MapData held = (MapData) view.invoke(null, 5, map);
        assertEquals("64 64 1 0", MapData.mcc$get$xCenter(held) + " " + MapData.mcc$get$zCenter(held) + " " + MapData.mcc$get$scale(held) + " " + MapData.mcc$get$dimension(held));
        MapData.mcc$set$xCenter(held, -1000);
        MapData.mcc$set$zCenter(held, 333);
        MapData.mcc$set$scale(held, (byte) 4);
        MapData.mcc$set$dimension(held, -1);
        assertEquals("-1000 333 4", map.centerX + " " + map.centerZ + " " + map.scale);
        assertSame(Level.NETHER, map.dimension);
        map.centerX = 12;
        assertEquals(12, MapData.mcc$get$xCenter(held));
        // a mod's own map keeps its values itself
        MapData own = new MapData("map_6");
        MapData.mcc$set$xCenter(own, 7);
        assertEquals(7, MapData.mcc$get$xCenter(own));
        assertEquals(12, map.centerX);
    }

    @Test
    void theClientKeepsWhatThePacketsSay() {
        var world = new World(null, "test", null, (legacyconnector.v1_7_10.net.minecraft.world.WorldProvider) null, null) {};
        World.mcc$get$mapStorage(world).mcc$forget();
        // scale, then a column at x 5 from z 9 down
        var map = Maps1710.apply(Maps1710.write(new S34PacketMaps(300, new byte[] {2, 3})), world);
        assertSame(map, Maps1710.apply(Maps1710.write(new S34PacketMaps(300, new byte[] {0, 5, 9, 42, 43})), world));
        assertEquals(3, MapData.mcc$get$scale(map));
        assertEquals(42, map.colors[5 + 9 * 128]);
        assertEquals(43, map.colors[5 + 10 * 128]);
        assertEquals("map_300", map.mapName);
        assertSame(map, world.loadItemData(map.getClass(), "map_300"));

        World.mcc$get$mapStorage(world).mcc$forget();
        assertNotSame(map, Maps1710.apply(Maps1710.write(new S34PacketMaps(300, new byte[] {2, 1})), world), "another world's map");
    }
}
