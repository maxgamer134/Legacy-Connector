package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ForgeNamespace1201Test {
    @Test
    void forgeAndNeoForgeAreOneNamespace() {
        assertTrue(ForgeNamespace1201.namespaceEquals("forge", "neoforge"));
        assertTrue(ForgeNamespace1201.namespaceEquals("neoforge", "forge"));
        assertTrue(ForgeNamespace1201.namespaceEquals("forge", "forge"));
        assertFalse(ForgeNamespace1201.namespaceEquals("forge", "minecraft"));
        assertFalse(ForgeNamespace1201.namespaceEquals("forge", null));
    }
}
