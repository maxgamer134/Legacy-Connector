package org.kylepitcock.legacyconnector.util;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class LegacyCallersTest {
    @Test
    void versionsBeforeIntrusiveHolders() {
        for (String v : new String[] {"b1.7.3", "1.2.5", "1.4.7", "1.6.4", "1.7.2", "1.7.10", "1.11.2", "1.12.2", "1.16.5", "1.17.1", "1.18", "1.18.1"}) {
            assertTrue(LegacyCallers.beforeIntrusiveHolders(v), v);
        }
    }

    @Test
    void versionsWithIntrusiveHoldersAndUnknownOnes() {
        for (String v : new String[] {"1.18.2", "1.19.2", "1.20.1", "1.21.1", "", "unknown"}) {
            assertFalse(LegacyCallers.beforeIntrusiveHolders(v), v);
        }
        assertFalse(LegacyCallers.beforeIntrusiveHolders(null));
    }

    @Test
    void classesOfNoTranslatedJarWereWrittenForNoVersion() {
        assertTrue(LegacyCallers.writtenFor(String.class).isEmpty());
        assertTrue(LegacyCallers.writtenFor(LegacyCallersTest.class).isEmpty());
    }
}
