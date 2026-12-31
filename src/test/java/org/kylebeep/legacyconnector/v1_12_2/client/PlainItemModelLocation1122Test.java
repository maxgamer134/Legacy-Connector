package org.kylebeep.legacyconnector.v1_12_2.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.util.List;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ModelResourceLocation;
import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraftforge.client.model.ModelLoader;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_12_2.bridge.ItemBridge1122;

/**
 * A plain item (no subtypes) whose model the mod registers at another variant than "inventory": 1.12.2 asked for that variant only, so the
 * modern item has one legacy location. A second one, "name#inventory" for the metadata values the item does not have, put another model in
 * the item's place, whichever came last in the map.
 */
class PlainItemModelLocation1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @Test
    void aPlainItemHasOnlyTheLocationItsModNamed() throws Exception {
        var item = new Item();
        item.setRegistryName("testmod", "plain_scanner");
        var modern = net.minecraft.world.item.Items.STICK; // stands for the item's modern item: nothing is registered
        var variants = field("VARIANTS");
        var modItems = field("MOD_ITEMS");
        @SuppressWarnings("unchecked")
        var byItem = (Map<Item, Map<Integer, net.minecraft.world.item.Item>>) variants;
        @SuppressWarnings("unchecked")
        var all = (List<Item>) modItems;
        byItem.put(item, Map.of(0, modern));
        all.add(item);
        try {
            ModelLoader.setCustomModelResourceLocation(item, 0, new ModelResourceLocation("testmod:plain_scanner", "normal"));
            Models1122.invalidate();
            var target = net.minecraft.client.resources.model.ModelResourceLocation.inventory(
                    net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(modern));
            assertEquals(List.of(target), Models1122.allLocations().get("testmod:plain_scanner#normal"));
            assertFalse(Models1122.allLocations().containsKey("testmod:plain_scanner#inventory"),
                    "a location the mod never named stands for the same modern item");
        } finally {
            all.remove(item);
            byItem.remove(item);
            Models1122.invalidate();
        }
    }

    private static Object field(String name) throws Exception {
        var field = ItemBridge1122.class.getDeclaredField(name);
        field.setAccessible(true);
        return field.get(null);
    }
}
