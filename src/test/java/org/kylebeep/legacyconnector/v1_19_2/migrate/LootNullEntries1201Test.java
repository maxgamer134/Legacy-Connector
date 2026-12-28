package org.kylebeep.legacyconnector.v1_19_2.migrate;

import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.entries.LootItem;
import net.minecraft.world.level.storage.loot.entries.LootPoolEntryContainer;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.v1_20_1.migrate.LootNullEntries1201;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

/** A null pool entry a loot-load handler added is dropped, the real entries stay (ATM7 run 64: 1.21.1 validation stopped the data pack load). */
class LootNullEntries1201Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        Worldgen1192Test.bootstrap();
    }

    @Test
    void nullEntriesAreDroppedAndTheRestKept() {
        LootTable table = LootTable.lootTable().withPool(LootPool.lootPool().add(LootItem.lootTableItem(Items.STICK))).build();
        LootPool pool = table.pools.get(0);
        List<LootPoolEntryContainer> entries = new ArrayList<>(pool.entries);
        entries.add(null);
        pool.entries = entries;
        assertEquals(1, LootNullEntries1201.nullCount(table));
        LootNullEntries1201.noteAdder(Identifier.parse("legacytest:chests/a"), "legacytestmod");
        LootNullEntries1201.dropNullEntries(Identifier.parse("legacytest:chests/a"), table);
        assertEquals(0, LootNullEntries1201.nullCount(table));
        assertEquals(1, pool.entries.size());
        assertFalse(pool.entries.contains(null));
    }
    @Test
    void anImmutableEntryListWithoutNullsIsLeftAlone() {
        LootTable table = LootTable.lootTable().withPool(LootPool.lootPool().add(LootItem.lootTableItem(Items.STICK))).build();
        LootPool pool = table.pools.get(0);
        List<LootPoolEntryContainer> entries = List.copyOf(pool.entries);
        pool.entries = entries;
        LootNullEntries1201.dropNullEntries(Identifier.parse("legacytest:chests/b"), table);
        org.junit.jupiter.api.Assertions.assertSame(entries, pool.entries);
    }
}
