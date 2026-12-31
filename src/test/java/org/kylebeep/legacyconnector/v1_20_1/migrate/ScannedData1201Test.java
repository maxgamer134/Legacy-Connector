package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** What a 1.20.1 hook on the reading of a data folder adds or changes is 1.20.1 data. */
class ScannedData1201Test {
    private static final ResourceLocation KEPT = ResourceLocation.parse("scanned:kept"), CHANGED = ResourceLocation.parse("scanned:changed"), ADDED = ResourceLocation.parse("scanned:added");
    private static final String TABLE = "{\"type\":\"minecraft:block\",\"pools\":[{\"rolls\":1,\"entries\":[{\"type\":\"minecraft:item\",\"name\":\"minecraft:stone\"%s}]}]}";
    private static final String OLD = TABLE.formatted(",\"functions\":[{\"function\":\"minecraft:set_nbt\",\"tag\":\"{mine:1}\"}]");

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @Test
    void theFoldersHaveTheirFormerNames() {
        assertEquals("loot_tables", ScannedData1201.folder("loot_table"));
        assertEquals("item_modifiers", ScannedData1201.folder("item_modifier"));
        assertEquals("mymod/things", ScannedData1201.folder("mymod/things"));
    }

    @Test
    void addedAndChangedTablesAreConvertedAndTheRestStays() {
        Map<ResourceLocation, JsonElement> all = new HashMap<>();
        JsonElement kept = JsonParser.parseString(TABLE.formatted(""));
        all.put(KEPT, kept);
        all.put(CHANGED, JsonParser.parseString(TABLE.formatted("")));
        assertSame(all, ScannedData1201.enter(all, "loot_tables", "a/Mixin"));
        all.put(CHANGED, JsonParser.parseString(OLD));
        all.put(ADDED, JsonParser.parseString(OLD));
        ScannedData1201.exit(all);
        assertSame(kept, all.get(KEPT));
        for (ResourceLocation id : new ResourceLocation[] {CHANGED, ADDED}) {
            assertFalse(all.get(id).toString().contains("minecraft:set_nbt"), all.get(id).toString());
            assertTrue(all.get(id).toString().contains("mine"), all.get(id).toString());
        }
        JsonElement once = all.get(ADDED);
        ScannedData1201.exit(all);
        assertSame(once, all.get(ADDED), "nothing is running any more");
    }

    @Test
    void aHookThatFailedDoesNotSpoilTheNext() {
        ScannedData1201.enter(new HashMap<>(), "loot_tables", "a/Mixin");
        Map<ResourceLocation, JsonElement> all = new HashMap<>();
        ScannedData1201.enter(all, "loot_tables", "a/Mixin");
        all.put(ADDED, JsonParser.parseString(OLD));
        ScannedData1201.exit(all);
        assertFalse(all.get(ADDED).toString().contains("minecraft:set_nbt"));
    }

    @Test
    void recipesAreSeenInTheirFormerShape() {
        ResourceLocation id = ResourceLocation.parse("scanned:recipe");
        Map<ResourceLocation, JsonElement> all = new HashMap<>();
        all.put(id, JsonParser.parseString("{\"type\":\"minecraft:smelting\",\"ingredient\":{\"item\":\"minecraft:sand\"},\"result\":{\"id\":\"minecraft:glass\"}}"));
        Map<ResourceLocation, JsonElement> seen = ScannedData1201.enter(all, "recipes", "a/Mixin");
        seen.remove(id);
        ScannedData1201.exit(seen);
        assertTrue(all.isEmpty());
    }
}
