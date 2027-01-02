package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

/**
 * PuzzlesLib 1.18.2 makes its own copy of the built-in registries to change biomes; 1.21.1 lacks the in-memory storage, {@code createAndLoad} and
 * {@code registerBuiltin} it used, so the first biome change failed.
 */
class RegistryCopy1182Test {
    @Test
    void theOldRegistryCopyHasRows() throws Exception {
        String classes = table("mc-classes.tsv");
        assertTrue(classes.contains("RegistryResourceAccess$InMemoryStorage\t"));
        String calls = table("mc-calls.tsv");
        assertTrue(calls.contains("\tcreateAndLoad\t"));
        assertTrue(calls.contains("\tregisterBuiltin\t"));
    }

    private String table(String file) throws Exception {
        try (var in = getClass().getResourceAsStream("/legacyconnector/forward/1.18.2/" + file)) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
