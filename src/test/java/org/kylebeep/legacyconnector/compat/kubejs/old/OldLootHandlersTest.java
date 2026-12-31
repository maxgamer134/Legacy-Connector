package org.kylebeep.legacyconnector.compat.kubejs.old;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** The loot handler of a script that is gone at the next reload is gone with it. */
class OldLootHandlersTest {
    @AfterEach
    void none() {
        OldData.LOOT.clear();
    }

    @Test
    void aReloadWithoutTheScriptLeavesTheTablesAlone() {
        Map<ResourceLocation, JsonElement> tables = new HashMap<>();
        OldData.serverScriptsStart();
        OldData.LOOT.add(t -> t.put("minecraft:blocks/stone", new JsonObject()));
        OldData.loot(tables);
        assertEquals(1, tables.size());
        tables.clear();
        OldData.serverScriptsStart();
        OldData.loot(tables);
        assertTrue(tables.isEmpty());
    }
}
