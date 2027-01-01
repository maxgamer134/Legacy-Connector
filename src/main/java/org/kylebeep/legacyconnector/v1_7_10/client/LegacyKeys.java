package org.kylebeep.legacyconnector.v1_7_10.client;

/** GLFW key codes (LWJGL 3) to the LWJGL 2 {@code Keyboard.KEY_*} codes legacy GUIs compare against: {@link KeyCodes}' table. */
public final class LegacyKeys {
    private LegacyKeys() {}

    /** The LWJGL 2 code of a GLFW key, 0 for no key. */
    public static int toLegacy(int glfw) {
        return KeyCodes.fromGlfw(glfw);
    }
}
