package org.kylebeep.legacyconnector.vb1_7_3.client;

import org.lwjgl.glfw.GLFW;

/**
 * GLFW key codes as LWJGL 2 keyboard codes, which b1.7.3 screens get in {@code keyTyped(char, int)}. LWJGL 2 sent the code and the
 * character in one event; GLFW sends a key event and then a character event, so keys that type a character reach the legacy screen with
 * the character event ({@link #types}).
 */
final class KeysB173 {
    private KeysB173() {}
    static int glfw(int key){return org.kylebeep.legacyconnector.v1_7_10.client.KeyCodes.toGlfw(key);}

    static int lwjgl(int key) {
        return org.kylebeep.legacyconnector.v1_7_10.client.KeyCodes.fromGlfw(key);
    }

    /** The character LWJGL 2 reported with a key that sends no character event (Backspace 8, Enter 13, Escape 27, Tab 9, Control and a letter). */
    static char character(int key,int modifiers){
        if((modifiers&GLFW.GLFW_MOD_CONTROL)!=0&&(modifiers&GLFW.GLFW_MOD_ALT)==0&&key>=GLFW.GLFW_KEY_A&&key<=GLFW.GLFW_KEY_Z)
            return (char)(key-GLFW.GLFW_KEY_A+1);
        return org.kylebeep.legacyconnector.core.input.KeyCharacters.control(key);
    }

    /** True if the key will also send a character event (printable or of the keypad, no Control held; Control and Alt together are AltGr). */
    static boolean types(int key, int modifiers) {
        return org.kylebeep.legacyconnector.v1_7_10.client.LegacyKeyPairing.isCharacterKey(key)
                && ((modifiers & GLFW.GLFW_MOD_CONTROL) == 0 || (modifiers & GLFW.GLFW_MOD_ALT) != 0);
    }
}
