package org.kylepitcock.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Map;
import org.junit.jupiter.api.Test;

class Mcp1165ReflectedStandInTest {
    private final Mcp1165Names names = new Mcp1165Names(Map.of(), Map.of("field_195576_ac", "resources", "field_70170_p", "level"));

    /** A reflected field whose type changed names the layer's stand-in; other ids get their Mojang name. */
    @Test
    void reflectedFieldWithChangedTypeNamesTheStandIn() {
        assertEquals("legacy$serverResources", names.renameString("field_195576_ac"));
        assertEquals("level", names.renameString("field_70170_p"));
    }
}
