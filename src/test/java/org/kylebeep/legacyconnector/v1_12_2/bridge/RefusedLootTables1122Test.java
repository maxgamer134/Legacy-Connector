package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Forge 1.12.2 read a mod's loot table only when every pool had a name and no pool two entries of one name; it was empty otherwise. */
class RefusedLootTables1122Test {
    private static final String STICK = "{\"type\":\"item\",\"name\":\"minecraft:stick\"}";
    private static final String STICK_TOO = "{\"type\":\"item\",\"name\":\"minecraft:stick\",\"entryName\":\"another\"}";

    @BeforeAll
    static void boot() {
        org.kylebeep.legacyconnector.GameForTests.boot();
    }

    private static String pool(String name, String entries) {
        return "{" + (name == null ? "" : "\"name\":\"" + name + "\",") + "\"rolls\":1,\"entries\":[" + entries + "]}";
    }

    private static net.minecraft.world.level.storage.loot.LootTable table(ResourceLocation id, String... pools) {
        return LootTables1122.modern(id, "{\"pools\":[" + String.join(",", pools) + "]}");
    }

    @Test
    void namedPoolsAreRead() {
        var id = ResourceLocation.fromNamespaceAndPath("somemod", "chests/good");
        var table = table(id, pool("one", STICK), pool("two", STICK + "," + STICK_TOO));
        assertNotNull(table);
        assertEquals(2, LootMetadata1122.pools(table).size());
        assertNotNull(table.getPool("one"));
        assertNotNull(table.getPool("two"));
        assertFalse(LootTables1122.refused(id));
    }

    @Test
    void aPoolWithoutANameLeavesTheWholeTableEmpty() {
        var id = ResourceLocation.fromNamespaceAndPath("somemod", "chests/unnamed");
        assertNull(table(id, pool("one", STICK), pool(null, STICK)));
        assertTrue(LootTables1122.refused(id));
    }

    @Test
    void twoEntriesOfOneNameLeaveTheWholeTableEmpty() {
        var id = ResourceLocation.fromNamespaceAndPath("somemod", "chests/twice");
        assertNull(table(id, pool("one", STICK + "," + STICK)));
        assertTrue(LootTables1122.refused(id));
        assertNotNull(table(id, pool("one", STICK))); // mended by the next load
        assertFalse(LootTables1122.refused(id));
    }

    /** How many load events mods hear for a table. */
    private static int heard(ResourceLocation id) {
        int[] heard = {0};
        Loot1122.loaded(new net.neoforged.neoforge.event.LootTableLoadEvent(id, LootTables1122.named(null, id)), event -> {
            heard[0]++;
            return false;
        });
        return heard[0];
    }

    @Test
    void modsHearNothingOfARefusedTable() {
        var refused = ResourceLocation.fromNamespaceAndPath("somemod", "chests/silent");
        assertNull(table(refused, pool(null, STICK)));
        assertEquals(0, heard(refused));
        var read = ResourceLocation.fromNamespaceAndPath("somemod", "chests/told");
        assertNotNull(table(read, pool("one", STICK)));
        assertEquals(1, heard(read));
    }

    @Test
    void theSameNameInTwoPoolsIsFine() {
        var id = ResourceLocation.fromNamespaceAndPath("somemod", "chests/pools");
        assertNotNull(table(id, pool("one", STICK), pool("two", STICK)));
    }
}
