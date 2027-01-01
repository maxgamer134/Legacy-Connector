package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;

/** Which mods hosted as 1.4.7 carry a release of their own. */
class HostedReleaseTest {
    private static LegacyModRecord mod(String version, String source) {
        var meta = new JsonObject();
        meta.addProperty("modernId", "example");
        if (source != null) meta.addProperty("sourceVersion", source);
        return new LegacyModRecord(version, "example", "example.Main", null, null, meta);
    }

    @Test
    void theOlderOnesDo() {
        assertEquals("1.3.2", LegacyMods.hostedRelease(mod("1.4.7", "1.3.2")));
        for (String old : new String[] {"1.2.5", "1.1", "1.0"}) assertEquals("1.2.5", LegacyMods.hostedRelease(mod("1.4.7", old)), old);
        assertNull(LegacyMods.hostedRelease(mod("1.4.7", null)));
        assertNull(LegacyMods.hostedRelease(mod("1.7.10", "1.7.2")));
        assertNull(LegacyMods.hostedRelease(null));
    }
}
