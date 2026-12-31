package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** A pack of its own that takes its namespaces from the mod list keeps Forge's, which is NeoForge's name there now. */
class PackNamespaces1201Test {
    @Test
    void aPackOfAllModsKeepsForgesNamespace() {
        assertEquals(Set.of("amod", "minecraft", "neoforge", "forge"), PackPaths1201.namespaces(new LinkedHashSet<>(List.of("amod", "minecraft", "neoforge"))));
        Set<String> own = Set.of("amod");
        assertSame(own, PackPaths1201.namespaces(own));
        assertNull(PackPaths1201.namespaces(null));
    }
}
