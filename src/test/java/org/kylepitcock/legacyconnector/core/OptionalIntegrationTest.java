package org.kylepitcock.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** An optional integration whose API the loaded mod lacks is left out; it never fails the layer's construction. */
class OptionalIntegrationTest {

    @Test
    void aMissingApiClassLeavesTheIntegrationOut() {
        assertFalse(NativeMods.startLinked("create", () -> {
            throw new NoClassDefFoundError("com/simibubi/create/api/contraption/BlockMovementChecks$MovementAllowedCheck");
        }));
    }

    @Test
    void anIntegrationThatLinksStarts() {
        boolean[] ran = {false};
        assertTrue(NativeMods.startLinked("create", () -> ran[0] = true));
        assertTrue(ran[0]);
    }

    @Test
    void otherFailuresAreNotHidden() {
        assertThrows(IllegalStateException.class, () -> NativeMods.startLinked("create", () -> {
            throw new IllegalStateException("a bug in the integration");
        }));
    }
}
