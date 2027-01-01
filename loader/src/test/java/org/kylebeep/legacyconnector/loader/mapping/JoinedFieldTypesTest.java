package org.kylebeep.legacyconnector.loader.mapping;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

/** Fields of 1.0 to 1.3.2 joined to 1.4.7's by their readable name alone. */
class JoinedFieldTypesTest {
    @Test
    void aNumberIsNoObjectOfJava() {
        assertFalse(Mc125Mappings.mayBeOneField("F", "Ljava/util/Map;"), "RenderGlobal's mining progress");
        assertFalse(Mc125Mappings.mayBeOneField("[I", "Ljava/util/List;"));
        assertTrue(Mc125Mappings.mayBeOneField("I", "Lwy;"), "a record's item number became the stack");
        assertTrue(Mc125Mappings.mayBeOneField("B", "I"));
        assertTrue(Mc125Mappings.mayBeOneField("Ljava/util/Set;", "Ljava/util/List;"));
    }
}
