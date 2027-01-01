package org.kylebeep.legacyconnector.core.input;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.lwjgl.glfw.GLFW;

/** {@code Keyboard.getEventCharacter()} of a key press while playing (#704: a mod's tricks are read from w, a, s and d). */
class KeyCharactersTest {
    @Test void aLetterIsTheLayoutsOwn() {
        assertEquals('d', KeyCharacters.typed(GLFW.GLFW_KEY_D, "d", 0));
        assertEquals('z', KeyCharacters.typed(GLFW.GLFW_KEY_W, "z", 0)); // a French keyboard's key at the place of W
        assertEquals('D', KeyCharacters.typed(GLFW.GLFW_KEY_D, "d", GLFW.GLFW_MOD_SHIFT));
        assertEquals('d', KeyCharacters.typed(GLFW.GLFW_KEY_D, null, 0));
    }

    @Test void shiftAndControlChangeIt() {
        assertEquals('!', KeyCharacters.typed(GLFW.GLFW_KEY_1, "1", GLFW.GLFW_MOD_SHIFT));
        assertEquals('?', KeyCharacters.typed(GLFW.GLFW_KEY_SLASH, "/", GLFW.GLFW_MOD_SHIFT));
        assertEquals(3, KeyCharacters.typed(GLFW.GLFW_KEY_C, "c", GLFW.GLFW_MOD_CONTROL));
    }

    @Test void keysWithoutText() {
        assertEquals('\r', KeyCharacters.typed(GLFW.GLFW_KEY_ENTER, null, 0));
        assertEquals(' ', KeyCharacters.typed(GLFW.GLFW_KEY_SPACE, null, 0));
        assertEquals(0, KeyCharacters.typed(GLFW.GLFW_KEY_F5, null, 0));
        assertEquals(0, KeyCharacters.typed(GLFW.GLFW_KEY_LEFT_SHIFT, null, GLFW.GLFW_MOD_SHIFT));
        assertEquals(0, KeyCharacters.of(GLFW.GLFW_KEY_D, 0, GLFW.GLFW_RELEASE, 0));
    }

    @Test void theKeypad() {
        assertEquals('5', KeyCharacters.typed(GLFW.GLFW_KEY_KP_5, null, 0));
        assertEquals('1', KeyCharacters.typed(GLFW.GLFW_KEY_KP_1, "1", GLFW.GLFW_MOD_SHIFT));
        assertEquals('/', KeyCharacters.typed(GLFW.GLFW_KEY_KP_DIVIDE, "/", GLFW.GLFW_MOD_SHIFT));
        assertEquals('=', KeyCharacters.typed(GLFW.GLFW_KEY_KP_EQUAL, null, 0));
        assertEquals('\r', KeyCharacters.typed(GLFW.GLFW_KEY_KP_ENTER, null, 0));
    }
}
