package org.kylepitcock.legacyconnector.v1_7_10;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import com.google.gson.JsonObject;
import java.lang.reflect.Field;
import legacyconnector.v1_7_10.cpw.mods.fml.common.LoadController;
import org.junit.jupiter.api.Test;
import org.kylepitcock.legacyconnector.core.LegacyModRecord;

/**
 * Mods register an entry under another mod by putting that mod's container into FML's {@code LoadController.activeContainer} (found by
 * reflection), registering, and putting their own back. The field is the active mod registrations are attributed to.
 */
class ActiveContainerField1710Test {
    private static LegacyModContainer1710 container(String id) {
        JsonObject meta = new JsonObject();
        meta.addProperty("modernId", id.toLowerCase(java.util.Locale.ROOT));
        meta.addProperty("version", "1.0");
        return new LegacyModContainer1710(new LegacyModRecord("1.7.10", id, "example.Main", null, null, meta));
    }

    @Test
    void swappingTheFieldByReflectionChangesTheActiveMod() throws Exception {
        LegacyModContainer1710 own = container("Own");
        LegacyModContainer1710 other = container("Other");
        Field f = LoadController.class.getDeclaredField("activeContainer");
        f.setAccessible(true);
        try {
            LegacyModContainer1710.setActive(own);
            Object saved = f.get(new LoadController());
            assertSame(own, saved, "the field holds the active mod");
            f.set(new LoadController(), other);
            assertSame(other, LegacyModContainer1710.active(), "a registration now goes to the other mod");
            f.set(new LoadController(), saved);
            assertSame(own, LegacyModContainer1710.active());
        } finally {
            LegacyModContainer1710.setActive(null);
        }
        assertNull(LegacyModContainer1710.active());
    }
}
