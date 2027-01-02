package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ConfigBlankLinesTest {
    private static final String[] DEFAULTS = {"L", "", "1", "9.0"};

    @Test
    void theDefaultsWithoutTheirBlankLineAreRestored() {
        assertTrue(ConfigBlankLines.lost(new String[] {"L", "1", "9.0"}, DEFAULTS));
    }

    @Test
    void anythingElseIsThePlayers() {
        assertFalse(ConfigBlankLines.lost(new String[] {"L", "1", "5.0"}, DEFAULTS), "a value of their own");
        assertFalse(ConfigBlankLines.lost(new String[] {"L", "", "1", "9.0"}, DEFAULTS), "nothing lost");
        assertFalse(ConfigBlankLines.lost(new String[] {"L", "1"}, DEFAULTS), "shortened further");
        assertFalse(ConfigBlankLines.lost(new String[0], new String[] {"", ""}), "emptied");
        assertFalse(ConfigBlankLines.lost(new String[] {"a"}, new String[] {"a", "b"}), "an entry removed that was not blank");
    }
}
