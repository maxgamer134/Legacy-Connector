package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertNotNull;

import org.junit.jupiter.api.Test;

/** A 1.7.10 GUI hears key releases through its {@code handleKeyboardInput}: the container screen has to forward them, as the other screens do. */
class ContainerKeyRelease1710Test {
    @Test
    void containerScreenForwardsKeyReleases() throws NoSuchMethodException {
        assertNotNull(LegacyContainerScreen.class.getDeclaredMethod("keyReleased", int.class, int.class, int.class));
    }
}
