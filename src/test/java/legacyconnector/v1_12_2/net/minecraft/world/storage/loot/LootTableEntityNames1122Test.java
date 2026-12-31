package legacyconnector.v1_12_2.net.minecraft.world.storage.loot;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import org.junit.jupiter.api.Test;

/** The mob loot table names of 1.12.2: the class registers each constant from its path, so it is also in {@code getAll()}. */
class LootTableEntityNames1122Test {
    private static void is(ResourceLocation constant, String path, String modern) {
        var expected = new ResourceLocation("minecraft", path);
        assertEquals(expected, constant);
        assertTrue(LootTableList.getAll().contains(constant), path);
        assertSame(constant, LootTableList.mcc$registeredName(expected), path);
        assertEquals(net.minecraft.resources.ResourceLocation.withDefaultNamespace(modern), LootTableList.mcc$game(constant), path);
    }

    @Test
    void mobTables() {
        is(LootTableList.ENTITIES_CAVE_SPIDER, "entities/cave_spider", "entities/cave_spider");
        is(LootTableList.ENTITIES_ELDER_GUARDIAN, "entities/elder_guardian", "entities/elder_guardian");
        is(LootTableList.ENTITIES_HUSK, "entities/husk", "entities/husk");
        is(LootTableList.ENTITIES_MULE, "entities/mule", "entities/mule");
        is(LootTableList.ENTITIES_MUSHROOM_COW, "entities/mushroom_cow", "entities/mooshroom");
        is(LootTableList.ENTITIES_PARROT, "entities/parrot", "entities/parrot");
    }

    @Test
    void sheepTables() {
        is(LootTableList.ENTITIES_SHEEP_BLACK, "entities/sheep/black", "entities/sheep/black");
        is(LootTableList.ENTITIES_SHEEP_BLUE, "entities/sheep/blue", "entities/sheep/blue");
        is(LootTableList.ENTITIES_SHEEP_BROWN, "entities/sheep/brown", "entities/sheep/brown");
        is(LootTableList.ENTITIES_SHEEP_CYAN, "entities/sheep/cyan", "entities/sheep/cyan");
        is(LootTableList.ENTITIES_SHEEP_GRAY, "entities/sheep/gray", "entities/sheep/gray");
        is(LootTableList.ENTITIES_SHEEP_GREEN, "entities/sheep/green", "entities/sheep/green");
    }
}
