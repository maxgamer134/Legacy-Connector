package org.kylebeep.legacyconnector.core.degraded;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** A break with the wrong tool, or in creative, runs no harvest code: only a harvesting break expects harvestBlock. */
class HarvestTriggerTest {
    @Test
    void harvestMethodsAreNotExpectedOfEveryBreak() {
        for (String name : new String[] {"harvestBlock", "playerDestroy"}) {
            assertFalse(Gaps.Trigger.BLOCK_BREAK.methods.containsKey(name), name);
            assertTrue(Gaps.Trigger.BLOCK_HARVEST.methods.containsKey(name), name);
        }
    }
}
