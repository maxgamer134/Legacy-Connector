package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.storage.loot.LootDataType;
import net.minecraft.world.level.storage.loot.LootTable;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** 1.16's {@code LootTableManager.tables}: a library copies the map, adds its tables and sets it back while the tables load. */
class LegacyLootDataTables1165Test {
    /** Loot tables read the registries: without the bootstrap the first registry access poisons them for every later test of this JVM. */
    @BeforeAll
    static void bootstrap() {
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void tablesAddedThroughThe116MapAreRegistered() throws Exception {
        LegacyLootData data = new LegacyLootData();
        Identifier existing = Identifier.fromNamespaceAndPath("minecraft", "chests/a");
        LootTable a = LootTable.lootTable().build();
        var apply = LegacyLootData.class.getDeclaredMethod("apply", Map.class);
        apply.setAccessible(true);
        apply.invoke(data, Map.of(LootDataType.TABLE, Map.of(existing, a)));
        assertSame(a, data.tables.get(existing));

        // what the 1.16 library did: copy, add if absent, set back
        Map<Identifier, LootTable> copy = new HashMap<>(data.tables);
        Identifier added = Identifier.fromNamespaceAndPath("lib", "extra");
        LootTable b = LootTable.lootTable().build();
        copy.putIfAbsent(added, b);
        data.tables = copy;

        Map<LegacyLootDataId<?>, ?> elements = data.elements();
        assertEquals(2, elements.size());
        assertSame(b, elements.get(new LegacyLootDataId<>(LootDataType.TABLE, added)));
        assertSame(a, elements.get(new LegacyLootDataId<>(LootDataType.TABLE, existing)));
    }
}
