package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.google.gson.JsonObject;
import legacyconnector.v1_7_10.cpw.mods.fml.common.LoadController;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.core.LegacyModRecord;
import org.kylebeep.legacyconnector.v1_7_10.LegacyModContainer1710;

/** {@code GameRegistry.registerItem(item, name, modId)}: Forge 1.7 ignored the mod id (GTNH's core mod names BartWorks and is looked up as itself). */
class GivenModIdTest {
    @AfterEach
    void none() {
        LoadController.mcc$setActive(null);
    }

    private static void loading(String version) {
        JsonObject meta = new JsonObject();
        meta.addProperty("modernId", "example");
        meta.addProperty("version", "1.0");
        LoadController.mcc$setActive(new LegacyModContainer1710(new LegacyModRecord(version, "example", "example.Main", null, null, meta)));
    }

    @Test
    void theModThatLoadsGivesTheNameOn17() {
        loading("1.7.10");
        assertNull(BlockBridge.givenModId("other"));
        assertNull(BlockBridge.givenModId(null));
    }

    @Test
    void theGivenOneCountsBefore17AndWhileNoModLoads() {
        loading("1.6.4");
        assertEquals("other", BlockBridge.givenModId("other"));
        LoadController.mcc$setActive(null);
        assertEquals("other", BlockBridge.givenModId("other"));
    }
}
