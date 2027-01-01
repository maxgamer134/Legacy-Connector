package org.kylebeep.legacyconnector.v1_7_10.client;

import org.lwjgl.glfw.GLFW;

/** LWJGL 2 keyboard codes (DirectInput scancodes) <-> GLFW key codes. */
public final class KeyCodes {
    private static final int[] TO_GLFW = new int[256];
    private static final java.util.Map<Integer, Integer> FROM_GLFW = new java.util.concurrent.ConcurrentHashMap<>();

    private static void map(int lwjgl2, int glfw) {
        TO_GLFW[lwjgl2] = glfw;
        FROM_GLFW.put(glfw, lwjgl2);
    }

    static {
        map(1, GLFW.GLFW_KEY_ESCAPE);
        for (int i = 0; i < 9; i++) map(2 + i, GLFW.GLFW_KEY_1 + i);
        map(11, GLFW.GLFW_KEY_0);
        map(12, GLFW.GLFW_KEY_MINUS);
        map(13, GLFW.GLFW_KEY_EQUAL);
        map(14, GLFW.GLFW_KEY_BACKSPACE);
        map(15, GLFW.GLFW_KEY_TAB);
        String row1 = "QWERTYUIOP";
        for (int i = 0; i < row1.length(); i++) map(16 + i, row1.charAt(i));
        map(26, GLFW.GLFW_KEY_LEFT_BRACKET);
        map(27, GLFW.GLFW_KEY_RIGHT_BRACKET);
        map(28, GLFW.GLFW_KEY_ENTER);
        map(29, GLFW.GLFW_KEY_LEFT_CONTROL);
        String row2 = "ASDFGHJKL";
        for (int i = 0; i < row2.length(); i++) map(30 + i, row2.charAt(i));
        map(39, GLFW.GLFW_KEY_SEMICOLON);
        map(40, GLFW.GLFW_KEY_APOSTROPHE);
        map(41, GLFW.GLFW_KEY_GRAVE_ACCENT);
        map(42, GLFW.GLFW_KEY_LEFT_SHIFT);
        map(43, GLFW.GLFW_KEY_BACKSLASH);
        String row3 = "ZXCVBNM";
        for (int i = 0; i < row3.length(); i++) map(44 + i, row3.charAt(i));
        map(51, GLFW.GLFW_KEY_COMMA);
        map(52, GLFW.GLFW_KEY_PERIOD);
        map(53, GLFW.GLFW_KEY_SLASH);
        map(54, GLFW.GLFW_KEY_RIGHT_SHIFT);
        map(55, GLFW.GLFW_KEY_KP_MULTIPLY);
        map(56, GLFW.GLFW_KEY_LEFT_ALT);
        map(57, GLFW.GLFW_KEY_SPACE);
        map(58, GLFW.GLFW_KEY_CAPS_LOCK);
        for (int i = 0; i < 10; i++) map(59 + i, GLFW.GLFW_KEY_F1 + i);
        map(69, GLFW.GLFW_KEY_NUM_LOCK);
        map(70, GLFW.GLFW_KEY_SCROLL_LOCK);
        map(71, GLFW.GLFW_KEY_KP_7);
        map(72, GLFW.GLFW_KEY_KP_8);
        map(73, GLFW.GLFW_KEY_KP_9);
        map(74, GLFW.GLFW_KEY_KP_SUBTRACT);
        map(75, GLFW.GLFW_KEY_KP_4);
        map(76, GLFW.GLFW_KEY_KP_5);
        map(77, GLFW.GLFW_KEY_KP_6);
        map(78, GLFW.GLFW_KEY_KP_ADD);
        map(79, GLFW.GLFW_KEY_KP_1);
        map(80, GLFW.GLFW_KEY_KP_2);
        map(81, GLFW.GLFW_KEY_KP_3);
        map(82, GLFW.GLFW_KEY_KP_0);
        map(83, GLFW.GLFW_KEY_KP_DECIMAL);
        map(87, GLFW.GLFW_KEY_F11);
        map(88, GLFW.GLFW_KEY_F12);
        map(156, GLFW.GLFW_KEY_KP_ENTER);
        map(157, GLFW.GLFW_KEY_RIGHT_CONTROL);
        map(181, GLFW.GLFW_KEY_KP_DIVIDE);
        map(184, GLFW.GLFW_KEY_RIGHT_ALT);
        map(199, GLFW.GLFW_KEY_HOME);
        map(200, GLFW.GLFW_KEY_UP);
        map(201, GLFW.GLFW_KEY_PAGE_UP);
        map(203, GLFW.GLFW_KEY_LEFT);
        map(205, GLFW.GLFW_KEY_RIGHT);
        map(207, GLFW.GLFW_KEY_END);
        map(208, GLFW.GLFW_KEY_DOWN);
        map(209, GLFW.GLFW_KEY_PAGE_DOWN);
        map(210, GLFW.GLFW_KEY_INSERT);
        map(211, GLFW.GLFW_KEY_DELETE);
        map(219, GLFW.GLFW_KEY_LEFT_SUPER);
        map(220, GLFW.GLFW_KEY_RIGHT_SUPER);
        // LWJGL 2's codes for the keys past the core block (Keyboard.KEY_F13..., DirectInput scancodes)
        for (int i = 0; i < 6; i++) map(100 + i, GLFW.GLFW_KEY_F13 + i);
        map(113, GLFW.GLFW_KEY_F19);
        map(141, GLFW.GLFW_KEY_KP_EQUAL);
        map(183, GLFW.GLFW_KEY_PRINT_SCREEN);
        map(197, GLFW.GLFW_KEY_PAUSE);
        map(221, GLFW.GLFW_KEY_MENU);
        map(86, GLFW.GLFW_KEY_WORLD_1); // the code earlier versions of the layer gave it: saved bindings keep working
        map(167, GLFW.GLFW_KEY_WORLD_1); // KEY_SECTION, the key beside the left shift
        // keys LWJGL 2 never had (F20-F25, the second international key): free codes of the same table, so each stays its own key
        for (int i = 0; i < 6; i++) map(114 + i, GLFW.GLFW_KEY_F20 + i);
        map(240, GLFW.GLFW_KEY_WORLD_2);
    }

    /** First code handed out to a key neither table names; LWJGL 2 used none of 241-255. */
    private static int nextFree = 241;

    /**
     * A legacy code for a GLFW key the table does not name: a free code of its own, the same for the whole session, so a mod's binding on
     * it is a distinct key (rather than 0, which every unbound binding has).
     */
    private static synchronized int allocate(int glfw) {
        Integer known = FROM_GLFW.get(glfw);
        if (known != null) return known;
        while (nextFree < TO_GLFW.length && TO_GLFW[nextFree] != 0) nextFree++;
        if (nextFree >= TO_GLFW.length) return 0;
        map(nextFree, glfw);
        return nextFree++;
    }

    private KeyCodes() {}

    /** LWJGL 2's names: those of its {@code KEY_*} constants without the prefix ({@code Keyboard.getKeyName}), then those of the keys it never had. */
    private static final String[] NAMES = new String[256];
    private static final java.util.Map<Character, String> PRINTED = java.util.Map.ofEntries(java.util.Map.entry('-', "MINUS"), java.util.Map.entry('=', "EQUALS"),
            java.util.Map.entry('[', "LBRACKET"), java.util.Map.entry(']', "RBRACKET"), java.util.Map.entry(';', "SEMICOLON"),
            java.util.Map.entry('\'', "APOSTROPHE"), java.util.Map.entry('`', "GRAVE"), java.util.Map.entry('\\', "BACKSLASH"),
            java.util.Map.entry(',', "COMMA"), java.util.Map.entry('.', "PERIOD"), java.util.Map.entry('/', "SLASH"));

    static {
        Object[] names = {
                1, "ESCAPE", 2, "1", 3, "2", 4, "3", 5, "4", 6, "5", 7, "6", 8, "7", 9, "8", 10, "9", 11, "0", 12, "MINUS", 13, "EQUALS", 14, "BACK",
                15, "TAB", 16, "Q", 17, "W", 18, "E", 19, "R", 20, "T", 21, "Y", 22, "U", 23, "I", 24, "O", 25, "P", 26, "LBRACKET", 27, "RBRACKET",
                28, "RETURN", 29, "LCONTROL", 30, "A", 31, "S", 32, "D", 33, "F", 34, "G", 35, "H", 36, "J", 37, "K", 38, "L", 39, "SEMICOLON",
                40, "APOSTROPHE", 41, "GRAVE", 42, "LSHIFT", 43, "BACKSLASH", 44, "Z", 45, "X", 46, "C", 47, "V", 48, "B", 49, "N", 50, "M",
                51, "COMMA", 52, "PERIOD", 53, "SLASH", 54, "RSHIFT", 55, "MULTIPLY", 56, "LMENU", 57, "SPACE", 58, "CAPITAL", 59, "F1", 60, "F2",
                61, "F3", 62, "F4", 63, "F5", 64, "F6", 65, "F7", 66, "F8", 67, "F9", 68, "F10", 69, "NUMLOCK", 70, "SCROLL", 71, "NUMPAD7",
                72, "NUMPAD8", 73, "NUMPAD9", 74, "SUBTRACT", 75, "NUMPAD4", 76, "NUMPAD5", 77, "NUMPAD6", 78, "ADD", 79, "NUMPAD1", 80, "NUMPAD2",
                81, "NUMPAD3", 82, "NUMPAD0", 83, "DECIMAL", 87, "F11", 88, "F12", 100, "F13", 101, "F14", 102, "F15", 103, "F16", 104, "F17",
                105, "F18", 112, "KANA", 113, "F19", 121, "CONVERT", 123, "NOCONVERT", 125, "YEN", 141, "NUMPADEQUALS", 144, "CIRCUMFLEX", 145, "AT",
                146, "COLON", 147, "UNDERLINE", 148, "KANJI", 149, "STOP", 150, "AX", 151, "UNLABELED", 156, "NUMPADENTER", 157, "RCONTROL",
                167, "SECTION", 179, "NUMPADCOMMA", 181, "DIVIDE", 183, "SYSRQ", 184, "RMENU", 196, "FUNCTION", 197, "PAUSE", 199, "HOME", 200, "UP",
                201, "PRIOR", 203, "LEFT", 205, "RIGHT", 207, "END", 208, "DOWN", 209, "NEXT", 210, "INSERT", 211, "DELETE", 218, "CLEAR",
                219, "LMETA", 220, "RMETA", 221, "APPS", 222, "POWER", 223, "SLEEP",
                // no LWJGL 2 names
                86, "WORLD1", 114, "F20", 115, "F21", 116, "F22", 117, "F23", 118, "F24", 119, "F25", 240, "WORLD2"};
        for (int i = 0; i < names.length; i += 2) NAMES[(Integer) names[i]] = (String) names[i + 1];
    }

    /** LWJGL 2's name of a code, null when the code names no key. */
    public static String name(int code) {
        return code > 0 && code < NAMES.length ? NAMES[code] : null;
    }

    /** The code of a name as {@link #name(int)} gives it, 0 for none. */
    public static int index(String name) {
        for (int i = 1; i < NAMES.length; i++) if (NAMES[i] != null && NAMES[i].equals(name)) return i;
        return 0;
    }

    /**
     * As {@link #name(int)}, but a key that prints something is named by what the player's keyboard prints on it ({@code layout}: GLFW key to its label,
     * null when unknown): LWJGL 2 numbered such keys by their label, GLFW by their place. Null when the code names no key.
     */
    public static String name(int code, java.util.function.IntFunction<String> layout) {
        String usual = name(code);
        int glfw = toGlfw(code);
        if (usual == null || !prints(glfw)) return usual;
        String label = layout.apply(glfw), printed = printed(label);
        if (printed != null) return printed;
        // a label LWJGL 2 had no name for: the name of the key at this place, unless the keyboard has that key somewhere else
        for (int other = GLFW.GLFW_KEY_SPACE + 1; other <= GLFW.GLFW_KEY_GRAVE_ACCENT; other++) {
            if (other != glfw && FROM_GLFW.containsKey(other) && usual.equals(printed(layout.apply(other)))) {
                return label == null ? usual : label.toUpperCase(java.util.Locale.ROOT);
            }
        }
        return usual;
    }

    /** The code of a name as {@link #name(int, java.util.function.IntFunction)} gives it (in any case, or a key's bare label), 0 for none. */
    public static int index(String name, java.util.function.IntFunction<String> layout) {
        if (name == null) return 0;
        for (int i = 1; i < NAMES.length; i++) if (NAMES[i] != null && name.equalsIgnoreCase(name(i, layout))) return i;
        String printed = name.length() == 1 ? PRINTED.get(name.charAt(0)) : null;
        return printed == null ? 0 : index(printed, layout);
    }

    /** The keys of the main block that print a character of the layout's. */
    private static boolean prints(int glfw) {
        return glfw > GLFW.GLFW_KEY_SPACE && glfw <= GLFW.GLFW_KEY_GRAVE_ACCENT;
    }

    private static String printed(String label) {
        if (label == null || label.length() != 1) return null;
        char c = Character.toUpperCase(label.charAt(0));
        return c >= 'A' && c <= 'Z' || c >= '0' && c <= '9' ? String.valueOf(c) : PRINTED.get(c);
    }

    public static int toGlfw(int lwjgl2) {
        int glfw = lwjgl2 > 0 && lwjgl2 < TO_GLFW.length ? TO_GLFW[lwjgl2] : GLFW.GLFW_KEY_UNKNOWN;
        return keyboard(glfw) ? glfw : GLFW.GLFW_KEY_UNKNOWN;
    }

    /** A GLFW keyboard key (space and up); a mouse button value (0-7) of a mouse-bound mapping is none, and asking GLFW for it is an error. */
    private static boolean keyboard(int glfw) {
        return glfw >= GLFW.GLFW_KEY_SPACE && glfw <= GLFW.GLFW_KEY_LAST;
    }

    public static int fromGlfw(int glfw) {
        if (!keyboard(glfw)) return 0;
        Integer known = FROM_GLFW.get(glfw);
        return known != null ? known : allocate(glfw);
    }
}
