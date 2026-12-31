package org.kylebeep.legacyconnector.v1_7_10.client;

import java.util.function.BiConsumer;

/**
 * 1.7.10 delivered a key and the character it typed as ONE {@code keyTyped(char, key)}; modern input splits them (keyPressed, then
 * charTyped). A legacy screen that saw them apart got the key with no character and then the character with key code 0, which matches
 * every unbound key binding (code 0) and lets a screen act on a key the player never pressed. This holds a character key until its
 * character arrives and delivers both together. A key whose character never comes (a dead key, an input method) is delivered on its own
 * at the next key event or tick; a Ctrl chord, which has no character event, is delivered at once with its control character.
 */
public final class LegacyKeyPairing {
    private int pending;

    /** GLFW keys that produce a character event (the printable ASCII block and the keypad). */
    public static boolean isCharacterKey(int key) {
        return key >= 32 && key <= 96 || key >= 320 && key <= 335;
    }

    /**
     * A key press: true when it was held for its character or delivered as a Ctrl chord, false when the caller delivers it itself
     * (escape, function and navigation keys).
     */
    public boolean press(int key, int legacyKey, int modifiers, BiConsumer<Character, Integer> send) {
        flush(send);
        if (legacyKey == 0 || legacyKey == 1 || !isCharacterKey(key)) return false;
        boolean ctrl = (modifiers & 2) != 0 && (modifiers & 4) == 0;
        if (ctrl) {
            send.accept(key >= 65 && key <= 90 ? (char) (key - 64) : '\0', legacyKey);
            return true;
        }
        pending = legacyKey;
        return true;
    }

    /** A typed character: with the key that typed it, or alone (code 0) when no key is waiting (an input method's text). */
    public void character(char c, BiConsumer<Character, Integer> send) {
        int key = pending;
        pending = 0;
        send.accept(c, key);
    }

    /** Delivers a held key whose character did not come. */
    public void flush(BiConsumer<Character, Integer> send) {
        if (pending == 0) return;
        int key = pending;
        pending = 0;
        send.accept('\0', key);
    }

    public void clear() {
        pending = 0;
    }
}
