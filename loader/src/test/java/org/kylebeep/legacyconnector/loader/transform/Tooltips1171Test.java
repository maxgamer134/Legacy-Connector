package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

/**
 * Polymorph and SuperMartijn642's Core Lib (1.17.1) draw tooltips themselves with Forge 37's hooks: hovering crashed the game, as Forge 38 renamed
 * them and dropped a parameter of {@code renderImage}.
 */
class Tooltips1171Test {
    @Test
    void theOldTooltipHooksHaveRows() throws Exception {
        try (var in = getClass().getResourceAsStream("/legacyconnector/forward/1.17.1/mc-calls.tsv")) {
            String table = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            for (String name : new String[] {"preTooltipEvent", "colorTooltipEvent", "renderImage"}) {
                assertTrue(table.contains("\t" + name + "\t"), name);
            }
        }
    }
}
