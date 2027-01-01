package org.kylebeep.legacyconnector.v1_12_2.client;

import java.util.function.BiConsumer;
import legacyconnector.v1_12_2.net.minecraft.client.gui.GuiScreen;
import org.kylebeep.legacyconnector.core.input.KeyCharacters;
import org.kylebeep.legacyconnector.v1_7_10.client.LegacyKeyPairing;
import org.kylebeep.legacyconnector.v1_7_10.client.LegacyKeys;

/**
 * Joins GLFW's separate key and character events into LWJGL 2's single keyboard event ({@link LegacyKeyPairing}): {@code keyTyped('e', KEY_E)},
 * so a focused text field takes the letter instead of the screen closing on the inventory key.
 */
final class KeyRouter1122 {
    private final LegacyKeyPairing pairing = new LegacyKeyPairing();
    /** The host's mouse events go through the screen's {@code mcc$input}: the keys do too. A container's host hands both on at once. */
    private final boolean withInput;

    KeyRouter1122() {
        this(false);
    }

    KeyRouter1122(boolean withInput) {
        this.withInput = withInput;
    }

    private void send(GuiScreen legacy, Runnable event) {
        if (withInput) legacy.mcc$input.key(event);
        else event.run();
    }

    private BiConsumer<Character, Integer> typed(GuiScreen legacy) {
        return (c, key) -> send(legacy, () -> legacy.mcc$keyTyped(c, key));
    }

    /** A key press of the hosting screen. */
    void keyPressed(GuiScreen legacy, int glfwKey, int modifiers) {
        int legacyKey = LegacyKeys.toLegacy(glfwKey);
        if (!pairing.press(glfwKey, legacyKey, modifiers, typed(legacy)) && legacyKey != 0) typed(legacy).accept(KeyCharacters.control(glfwKey), legacyKey);
    }

    void charTyped(GuiScreen legacy, char c) {
        pairing.character(c, typed(legacy));
    }

    void keyReleased(GuiScreen legacy, int glfwKey) {
        flush(legacy);
        int legacyKey = LegacyKeys.toLegacy(glfwKey);
        if (legacyKey != 0) send(legacy, () -> legacy.mcc$keyReleased(legacyKey));
    }

    /** Sends a held-back key whose character did not come (called before other events and each tick). */
    void flush(GuiScreen legacy) {
        pairing.flush(typed(legacy));
    }
}
