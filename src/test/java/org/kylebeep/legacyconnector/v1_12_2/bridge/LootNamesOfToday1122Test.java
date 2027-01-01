package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.world.storage.loot.LootEntry;
import legacyconnector.v1_12_2.net.minecraft.world.storage.loot.LootEntryEmpty;
import legacyconnector.v1_12_2.net.minecraft.world.storage.loot.LootEntryItem;
import legacyconnector.v1_12_2.net.minecraft.world.storage.loot.LootEntryTable;
import legacyconnector.v1_12_2.net.minecraft.world.storage.loot.LootTable;
import legacyconnector.v1_12_2.net.minecraft.world.storage.loot.LootTableManager;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.kylebeep.legacyconnector.GameForTests;

/** A 1.12.2 mod's loot table whose entries name their type as today's game does ("minecraft:item"): the whole table was refused. */
class LootNamesOfToday1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    /** Entries, functions, conditions and the number range as a tool of a later version writes them. */
    private static String table(String prefix) {
        return """
                {"type": "minecraft:chest", "pools": [{"rolls": {"min": 1.0, "max": 1.0, "type": "minecraft:uniform"}, "entries": [
                 {"type": "%1$sitem", "weight": 5, "name": "minecraft:iron_ingot", "functions": [{"function": "%1$sset_count", "count": {"min": 3, "max": 3}}],
                  "conditions": [{"condition": "%1$srandom_chance", "chance": 1.0}]},
                 {"type": "%1$sloot_table", "weight": 2, "name": "minecraft:chests/simple_dungeon"},
                 {"type": "%1$sempty", "weight": 4}]}]}""".formatted(prefix);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "minecraft:"})
    void bothFormsAreRead(String prefix) {
        LootTable table = LootTableManager.GSON_INSTANCE.fromJson(table(prefix), LootTable.class);
        assertEquals(1, table.mcc$pools().size());
        List<LootEntry> entries = new ArrayList<>();
        for (LootEntry e : table.mcc$pools().get(0).mcc$entries()) entries.add(e);
        assertEquals(3, entries.size());
        assertInstanceOf(LootEntryItem.class, entries.get(0));
        assertInstanceOf(LootEntryTable.class, entries.get(1));
        assertInstanceOf(LootEntryEmpty.class, entries.get(2));
        assertEquals("minecraft:iron_ingot", entries.get(0).getEntryName());
        assertEquals("empty", entries.get(2).getEntryName());
        List<ItemStack> out = new ArrayList<>();
        entries.get(0).addLoot(out, new Random(1), null);
        assertEquals(1, out.size());
        assertEquals(3, out.get(0).getCount());
    }

    @ParameterizedTest
    @ValueSource(strings = {"othermod:item", "nothing", "minecraft:nothing"})
    void anUnknownTypeIsStillRefused(String type) {
        assertThrows(com.google.gson.JsonParseException.class,
                () -> LootTableManager.GSON_INSTANCE.fromJson("{\"type\": \"" + type + "\", \"name\": \"minecraft:iron_ingot\", \"weight\": 1}", LootEntry.class));
    }
}
