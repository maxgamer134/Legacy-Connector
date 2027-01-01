package org.kylebeep.legacyconnector.vb1_7_3.client;

import java.util.function.BiConsumer;
import org.kylebeep.legacyconnector.v1_7_10.client.LegacyKeyPairing;
import org.lwjgl.glfw.GLFW;

/**
 * GLFW key codes as LWJGL 2 keyboard codes, which b1.7.3 screens get in {@code keyTyped(char, int)}. LWJGL 2 sent the code and the
 * character in one event; GLFW sends a key event and then a character event: {@link LegacyKeyPairing} joins them ({@link #press}).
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

    /** A key press: sent at once with its {@link #character}, or held in {@code keys} until its character, the next key or the next tick. */
    static void press(LegacyKeyPairing keys, int key, int modifiers, BiConsumer<Character, Integer> send) {
        int code = lwjgl(key);
        if (!keys.press(key, code, modifiers, send)) send.accept(character(key, modifiers), code);
    }
}
