package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_7_10.org.lwjgl.input.Keyboard;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.lwjgl.glfw.GLFW;
import testmod1710.HoverGui1710;

/** A 1.7.10 GUI hears key releases through its {@code handleKeyboardInput}: the container screen has to forward them, as the other screens do. */
class ContainerKeyRelease1710Test {
    @Test
    void containerScreenForwardsKeyReleases() throws NoSuchMethodException {
        assertNotNull(LegacyContainerScreen.class.getDeclaredMethod("keyReleased", int.class, int.class, int.class));
    }

    /** A key whose character does not come (an input method) waits for it; its release may not overtake it. */
    @Test
    void aPressThatWaitsForItsCharacterComesBeforeTheRelease() throws ReflectiveOperationException {
        GameForTests.boot();
        var calls = new ArrayList<String>();
        var gui = new HoverGui1710() {
            @Override
            public void handleKeyboardInput() {
                calls.add(Keyboard.getEventKey() + (Keyboard.getEventKeyState() ? " down" : " up"));
            }
        };
        var screen = Allocated.of(LegacyContainerScreen.class);
        Allocated.set(screen, LegacyContainerScreen.class, "legacy", gui);
        Allocated.set(screen, LegacyContainerScreen.class, "customKeys", true);
        Allocated.set(screen, LegacyContainerScreen.class, "keyPairing", new LegacyKeyPairing());
        screen.keyPressed(GLFW.GLFW_KEY_E, 0, 0);
        assertEquals(List.of(), calls);
        screen.keyReleased(GLFW.GLFW_KEY_E, 0, 0);
        assertEquals(List.of("18 down", "18 up"), calls);
    }
}
