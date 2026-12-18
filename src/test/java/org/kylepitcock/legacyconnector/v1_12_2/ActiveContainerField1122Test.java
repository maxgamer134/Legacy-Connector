package org.kylepitcock.legacyconnector.v1_12_2;

import static org.junit.jupiter.api.Assertions.assertSame;

import com.google.gson.JsonObject;
import java.lang.reflect.Field;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.LoadController;
import org.junit.jupiter.api.Test;
import org.kylepitcock.legacyconnector.core.LegacyModRecord;

/** 1.12.2 FML keeps the active mod in {@code LoadController.activeContainer} too; a mod that swaps it by reflection redirects its registrations. */
class ActiveContainerField1122Test {
    private static LegacyModContainer1122 container(String id) {
        JsonObject meta = new JsonObject();
        meta.addProperty("modernId", id.toLowerCase(java.util.Locale.ROOT));
        meta.addProperty("version", "1.0");
        return new LegacyModContainer1122(new LegacyModRecord("1.12.2", id, "example.Main", null, null, meta));
    }

    @Test
    void swappingTheFieldByReflectionChangesTheActiveMod() throws Exception {
        LegacyModContainer1122 own = container("own");
        LegacyModContainer1122 other = container("other");
        Field f = LoadController.class.getDeclaredField("activeContainer");
        f.setAccessible(true);
        try {
            LegacyModContainer1122.setActive(own);
            assertSame(own, f.get(null));
            f.set(null, other);
            assertSame(other, LegacyModContainer1122.active());
        } finally {
            LegacyModContainer1122.setActive(null);
        }
    }
}
