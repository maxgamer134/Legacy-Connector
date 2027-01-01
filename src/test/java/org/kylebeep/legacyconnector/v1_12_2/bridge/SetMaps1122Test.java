package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import legacyconnector.v1_12_2.net.minecraft.item.ItemMap;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import legacyconnector.v1_12_2.net.minecraft.world.storage.MapData;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** A mod that puts its own map data into the world under a map's number finds it again through its map item, as in 1.12.2. */
class SetMaps1122Test {
    static class Scaling extends ItemMap {
        static void scale(ItemStack stack, World world) {
            scaleMap(stack, world, 1);
        }
    }

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @Test
    void theDataTheModSetIsTheMaps() {
        World world = new World((net.minecraft.world.level.LevelAccessor) null) {};
        var item = new Scaling();
        var stack = new ItemStack(item, 1, 4711);
        assertNull(item.getMapData(stack, world));
        var data = new MapData("map_4711");
        MapData.mcc$set$xCenter(data, 64);
        MapData.mcc$set$scale(data, (byte) 1);
        world.setData("map_4711", data);
        assertSame(data, item.getMapData(stack, world));
        assertSame(data, ItemMap.loadMapData(4711, world));

        Scaling.scale(stack, world);
        var larger = item.getMapData(stack, world);
        assertNotSame(data, larger);
        assertEquals(2, MapData.mcc$get$scale(larger));
        assertEquals(1, MapData.mcc$get$scale(data), "the old map stays as it is");
    }
}
