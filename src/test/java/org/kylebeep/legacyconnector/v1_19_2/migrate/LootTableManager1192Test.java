package org.kylebeep.legacyconnector.v1_19_2.migrate;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;

/** Forge 1.19.2's LootTableLoadEvent.getLootTableManager(): without a running server (the first load) an empty manager, never an error. */
class LootTableManager1192Test {
    @org.junit.jupiter.api.BeforeAll
    static void bootstrap() throws Exception {
        Worldgen1192Test.bootstrap();
    }

    @Test
    void withoutAServerTheManagerIsEmpty() {
        var data = Loot1192.lootTableManager(null);
        assertNotNull(data);
        assertSame(net.minecraft.world.level.storage.loot.LootTable.EMPTY,
                data.getLootTable(net.minecraft.resources.Identifier.fromNamespaceAndPath("lctest", "none")));
    }
    @Test
    void legacyValidationContextMethods() {
        var context = new net.minecraft.world.level.storage.loot.ValidationContext(new net.minecraft.util.ProblemReporter.Collector(),
                net.minecraft.world.level.storage.loot.parameters.LootContextParamSets.ALL_PARAMS);
        var id = net.minecraft.resources.Identifier.parse("legacytest:chests/a");
        org.junit.jupiter.api.Assertions.assertFalse(Loot1192.hasVisitedTable(context, id));
        // a context without references resolves no table, as 1.19.2 answered null for one it did not know
        org.junit.jupiter.api.Assertions.assertNull(Loot1192.resolveLootTable(context, id));
        var inside = Loot1192.enterTable(context, "->{" + id + "}", id);
        org.junit.jupiter.api.Assertions.assertTrue(Loot1192.hasVisitedTable(inside, id));
    }
}
