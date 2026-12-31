package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.core.LegacyModRecord;

/** The mods a class can belong to by its package: all that are equally near, so that its jar decides and not the order of the list. */
class OwnerByPackage1710Test {
    private static LegacyModRecord mod(String id, String main) {
        var metadata = new com.google.gson.JsonObject();
        metadata.addProperty("modernId", id.toLowerCase(java.util.Locale.ROOT));
        return new LegacyModRecord("1.7.10", id, main, null, null, metadata);
    }

    @Test
    void severalAreEquallyNear() {
        LegacyModRecord core = mod("Core", "team.Core"), machines = mod("Machines", "team.machines.Machines"), other = mod("Other", "elsewhere.Other");
        assertEquals(List.of(machines, core), BlockBridge.closestByPackage("team.core.enchantment.Holding", List.of(machines, other, core)));
        assertEquals(List.of(core, machines), BlockBridge.closestByPackage("team.core.enchantment.Holding", List.of(core, other, machines)));
        assertEquals(List.of(machines), BlockBridge.closestByPackage("team.machines.block.Furnace", List.of(core, machines, other)));
    }
}
