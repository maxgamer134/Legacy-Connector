package org.kylebeep.legacyconnector.core.input;

import org.lwjgl.glfw.GLFW;

/**
 * The character of a key press as LWJGL 2 gave it with the key event ({@code Keyboard.getEventCharacter()}). The modern game gets the key and the text it types in
 * two separate events, the text only while a screen is open; mods read the character in their {@code KeyInputEvent} handlers while playing. The key's own
 * character comes from the keyboard layout (GLFW's key names), shift and control change it as they do when typing on a US keyboard.
 */
public final class KeyCharacters {
    private static final String PLAIN = "`1234567890-=[]\\;',./";
    private static final String SHIFTED = "~!@#$%^&*()_+{}|:\"<>?";

    private static final String KEYPAD = "0123456789./*-+\r=";

    private KeyCharacters() {}

    /** The control character LWJGL 2 gave with a key that has no character event in GLFW (Enter 13, Backspace 8, Tab 9, Escape 27), 0 for every other key. */
    public static char control(int key) {
        return switch (key) {
            case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER -> '\r';
            case GLFW.GLFW_KEY_BACKSPACE -> '\b';
            case GLFW.GLFW_KEY_TAB -> '\t';
            case GLFW.GLFW_KEY_ESCAPE -> 27;
            default -> 0;
        };
    }

    /** The character of a key event, 0 for a release and for keys that type nothing. Client, render thread. */
    public static char of(int key, int scanCode, int action, int modifiers) {
        if (action == GLFW.GLFW_RELEASE) return '\0';
        String name = key == GLFW.GLFW_KEY_UNKNOWN && scanCode <= 0 ? null : GLFW.glfwGetKeyName(key, scanCode);
        return typed(key, name, modifiers);
    }

    /** As {@link #of}: {@code name} is the layout's name of the key (its character), or null when it has none. */
    static char typed(int key, String name, int modifiers) {
        if (key == GLFW.GLFW_KEY_SPACE) return ' ';
        char c = control(key);
        if (c != 0) return c;
        boolean keypad = key >= GLFW.GLFW_KEY_KP_0 && key <= GLFW.GLFW_KEY_KP_EQUAL;
        if (name != null && name.length() == 1) c = name.charAt(0);
        else if (name == null && key > GLFW.GLFW_KEY_SPACE && key <= GLFW.GLFW_KEY_GRAVE_ACCENT) c = (char) key; // GLFW's codes are the US characters
        else if (name == null && keypad) c = KEYPAD.charAt(key - GLFW.GLFW_KEY_KP_0);
        else return '\0';
        c = Character.toLowerCase(c);
        boolean control = (modifiers & GLFW.GLFW_MOD_CONTROL) != 0, alt = (modifiers & GLFW.GLFW_MOD_ALT) != 0;
        if (control && !alt) return c >= 'a' && c <= 'z' ? (char) (c - 'a' + 1) : '\0';
        if (keypad) return c; // shift does not change it
        boolean shift = (modifiers & GLFW.GLFW_MOD_SHIFT) != 0;
        if (Character.isLetter(c)) return shift != ((modifiers & GLFW.GLFW_MOD_CAPS_LOCK) != 0) ? Character.toUpperCase(c) : c;
        int i = shift ? PLAIN.indexOf(c) : -1;
        return i >= 0 ? SHIFTED.charAt(i) : c;
    }
}
