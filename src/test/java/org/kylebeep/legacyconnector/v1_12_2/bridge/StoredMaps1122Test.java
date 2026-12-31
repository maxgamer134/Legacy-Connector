package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.HashMap;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.item.ItemMap;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import legacyconnector.v1_12_2.net.minecraft.world.storage.MapData;
import legacyconnector.v1_12_2.net.minecraft.world.storage.WorldSavedData;
import net.minecraft.world.level.LevelAccessor;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import testmod1122.PlainMaps1122;

/** A mod's map finds the data the mod stored with the world under {@code map_<number>}, and keeps its number. */
class StoredMaps1122Test {
    @BeforeAll
    static void bootstrap() {
        GameForTests.boot();
    }

    private final Map<String, WorldSavedData> stored = new HashMap<>();
    private final World world = new World((LevelAccessor) null) {
        @Override
        public WorldSavedData loadData(Class<? extends WorldSavedData> clazz, String dataID) {
            return stored.get(dataID);
        }
    };

    @Test
    void theStoredDataIsTheMapsData() {
        var item = new PlainMaps1122();
        var stack = new ItemStack(item, 1, 7);
        var data = new MapData("map_7");
        stored.put("map_7", data);

        assertSame(data, item.getMapData(stack, world));
        assertSame(data, ItemMap.loadMapData(7, world));
        assertEquals(7, stack.getMetadata());
    }

    @Test
    void anotherNumberHasNoData() {
        var item = new PlainMaps1122();
        stored.put("map_7", new MapData("map_7"));

        assertNull(item.getMapData(new ItemStack(item, 1, 8), world));
        assertNull(ItemMap.loadMapData(8, world));
    }
}
