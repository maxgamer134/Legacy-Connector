package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

/**
 * Illager Invasion and Friends&amp;Foes (1.18.2) extend {@code JigsawFeature} for their structures; 1.21.1 has no such class, so they never generated.
 * The class goes to the layer's 1.18.2 jigsaw feature.
 */
class JigsawFeature1182Test {
    @Test
    void theOldJigsawFeatureIsTheLayers() throws Exception {
        for (String file : new String[] {"mc-classes.tsv", "stand-in-supers.tsv"}) {
            try (var in = getClass().getResourceAsStream("/legacyconnector/forward/1.18.2/" + file)) {
                String table = new String(in.readAllBytes(), StandardCharsets.UTF_8);
                assertTrue(table.contains("org/kylebeep/legacyconnector/v1_18_2/world/structure/JigsawFeature1182\t"), file);
            }
        }
    }
}
