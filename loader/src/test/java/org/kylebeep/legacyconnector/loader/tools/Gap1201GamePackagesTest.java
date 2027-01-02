package org.kylebeep.legacyconnector.loader.tools;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Set;
import org.junit.jupiter.api.Test;

class Gap1201GamePackagesTest {
    @Test
    void packagesOfTheGameWithoutTheLayers() {
        Set<String> packages = Gap1201.gamePackages(Set.of("com/google/gson/Gson", "com/google/gson/JsonObject", "org/slf4j/Logger",
                "org/kylebeep/legacyconnector/fabric/Helper", "legacyconnector/v1_7_10/net/Thing", "Rootless"));
        assertEquals(Set.of("com/google/gson", "org/slf4j", ""), packages);
    }
}
