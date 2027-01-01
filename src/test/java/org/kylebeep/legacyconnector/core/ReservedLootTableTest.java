package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

class ReservedLootTableTest {
    @Test
    void onlyTheGamesOwnTableIsTakenOut() {
        var own = ResourceLocation.fromNamespaceAndPath("jitl", "empty");
        Map<ResourceLocation, String> tables = new HashMap<>(Map.of(ResourceLocation.withDefaultNamespace("empty"), "a", own, "b"));
        ReservedLootTable.drop(tables);
        assertEquals(Set.of(own), tables.keySet());
    }
}
