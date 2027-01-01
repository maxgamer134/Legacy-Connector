package org.kylebeep.legacyconnector.v1_7_10.client;

import java.util.function.BiConsumer;
import org.kylebeep.legacyconnector.core.input.KeyCharacters;
import org.lwjgl.glfw.GLFW;

/**
 * 1.7.10 delivered a key and the character it typed as ONE {@code keyTyped(char, key)}; modern input splits them (keyPressed, then
 * charTyped). A legacy screen that saw them apart got the key with no character and then the character with key code 0, which matches
 * every unbound key binding (code 0) and lets a screen act on a key the player never pressed. This holds a character key until its
 * character arrives and delivers both together. A key whose character never comes (a dead key, an input method) is delivered on its own
 * at the next key event or tick; Ctrl and a letter is delivered at once with its control character, and a plain letter some systems send
 * after it is dropped, as LWJGL 2 gave one character with the key.
 */
public final class LegacyKeyPairing {
    private int pending;
    /** A Ctrl chord was just delivered with its character: another one for the same press is not the player typing. */
    private boolean chord;

    /** GLFW keys that produce a character event: the printable block, the two international keys and the keypad without its Enter. */
    public static boolean isCharacterKey(int key) {
        return key >= GLFW.GLFW_KEY_SPACE && key <= GLFW.GLFW_KEY_GRAVE_ACCENT || key == GLFW.GLFW_KEY_WORLD_1 || key == GLFW.GLFW_KEY_WORLD_2
                || key >= GLFW.GLFW_KEY_KP_0 && key <= GLFW.GLFW_KEY_KP_EQUAL && key != GLFW.GLFW_KEY_KP_ENTER;
    }

    /**
     * A key press: true when it was held for its character or delivered as a Ctrl chord, false when the caller delivers it itself
     * (escape, function and navigation keys) with {@link KeyCharacters#control}.
     */
    public boolean press(int key, int legacyKey, int modifiers, BiConsumer<Character, Integer> send) {
        flush(send);
        if (legacyKey == 0 || legacyKey == 1 || !isCharacterKey(key)) return false;
        boolean ctrl = (modifiers & GLFW.GLFW_MOD_CONTROL) != 0 && (modifiers & GLFW.GLFW_MOD_ALT) == 0; // both together are AltGr
        if (ctrl && key >= GLFW.GLFW_KEY_A && key <= GLFW.GLFW_KEY_Z) {
            chord = true;
            send.accept((char) (key - GLFW.GLFW_KEY_A + 1), legacyKey);
            return true;
        }
        pending = legacyKey;
        return true;
    }

    /** A typed character: with the key that typed it, or alone (code 0) when no key is waiting (an input method's text). */
    public void character(char c, BiConsumer<Character, Integer> send) {
        if (chord) {
            chord = false;
            return;
        }
        int key = pending;
        pending = 0;
        send.accept(c, key);
    }

    /** Delivers a held key whose character did not come. */
    public void flush(BiConsumer<Character, Integer> send) {
        chord = false;
        if (pending == 0) return;
        int key = pending;
        pending = 0;
        send.accept('\0', key);
    }

    public void clear() {
        chord = false;
        pending = 0;
    }
}
