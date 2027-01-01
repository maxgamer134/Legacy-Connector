package org.kylebeep.legacyconnector.v1_7_10.client;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeMap;

/** The keys of both libraries: the constants of LWJGL 2.9.4's {@code org.lwjgl.input.Keyboard}, read from its class file, and GLFW's from the one in use. */
public final class Lwjgl2Keys {
    private Lwjgl2Keys() {}

    /** {@code KEY_*} without the prefix, and its value. */
    private static final String CONSTANTS = """
            ESCAPE 1, 1 2, 2 3, 3 4, 4 5, 5 6, 6 7, 7 8, 8 9, 9 10, 0 11, MINUS 12, EQUALS 13, BACK 14, TAB 15, Q 16, W 17, E 18, R 19, T 20, Y 21,
            U 22, I 23, O 24, P 25, LBRACKET 26, RBRACKET 27, RETURN 28, LCONTROL 29, A 30, S 31, D 32, F 33, G 34, H 35, J 36, K 37, L 38,
            SEMICOLON 39, APOSTROPHE 40, GRAVE 41, LSHIFT 42, BACKSLASH 43, Z 44, X 45, C 46, V 47, B 48, N 49, M 50, COMMA 51, PERIOD 52,
            SLASH 53, RSHIFT 54, MULTIPLY 55, LMENU 56, SPACE 57, CAPITAL 58, F1 59, F2 60, F3 61, F4 62, F5 63, F6 64, F7 65, F8 66, F9 67,
            F10 68, NUMLOCK 69, SCROLL 70, NUMPAD7 71, NUMPAD8 72, NUMPAD9 73, SUBTRACT 74, NUMPAD4 75, NUMPAD5 76, NUMPAD6 77, ADD 78, NUMPAD1 79,
            NUMPAD2 80, NUMPAD3 81, NUMPAD0 82, DECIMAL 83, F11 87, F12 88, F13 100, F14 101, F15 102, F16 103, F17 104, F18 105, KANA 112,
            F19 113, CONVERT 121, NOCONVERT 123, YEN 125, NUMPADEQUALS 141, CIRCUMFLEX 144, AT 145, COLON 146, UNDERLINE 147, KANJI 148, STOP 149,
            AX 150, UNLABELED 151, NUMPADENTER 156, RCONTROL 157, SECTION 167, NUMPADCOMMA 179, DIVIDE 181, SYSRQ 183, RMENU 184, FUNCTION 196,
            PAUSE 197, HOME 199, UP 200, PRIOR 201, LEFT 203, RIGHT 205, END 207, DOWN 208, NEXT 209, INSERT 210, DELETE 211, CLEAR 218, LMETA 219,
            RMETA 220, APPS 221, POWER 222, SLEEP 223
            """;

    /** GLFW's names that differ from LWJGL 2's for the same key. */
    private static final Map<String, String> OTHER_NAME = pairs("""
            EQUAL EQUALS, LEFT_BRACKET LBRACKET, RIGHT_BRACKET RBRACKET, GRAVE_ACCENT GRAVE, WORLD_1 SECTION, ENTER RETURN, BACKSPACE BACK,
            PAGE_UP PRIOR, PAGE_DOWN NEXT, CAPS_LOCK CAPITAL, SCROLL_LOCK SCROLL, NUM_LOCK NUMLOCK, PRINT_SCREEN SYSRQ, KP_0 NUMPAD0, KP_1 NUMPAD1,
            KP_2 NUMPAD2, KP_3 NUMPAD3, KP_4 NUMPAD4, KP_5 NUMPAD5, KP_6 NUMPAD6, KP_7 NUMPAD7, KP_8 NUMPAD8, KP_9 NUMPAD9, KP_DECIMAL DECIMAL,
            KP_DIVIDE DIVIDE, KP_MULTIPLY MULTIPLY, KP_SUBTRACT SUBTRACT, KP_ADD ADD, KP_ENTER NUMPADENTER, KP_EQUAL NUMPADEQUALS,
            LEFT_SHIFT LSHIFT, LEFT_CONTROL LCONTROL, LEFT_ALT LMENU, LEFT_SUPER LMETA, RIGHT_SHIFT RSHIFT, RIGHT_CONTROL RCONTROL,
            RIGHT_ALT RMENU, RIGHT_SUPER RMETA, MENU APPS
            """);

    private static Map<String, String> pairs(String text) {
        var out = new LinkedHashMap<String, String>();
        for (String pair : text.strip().split(",\\s*")) out.put(pair.split(" ")[0], pair.split(" ")[1]);
        return out;
    }

    public static Map<String, Integer> constants() {
        var out = new LinkedHashMap<String, Integer>();
        pairs(CONSTANTS).forEach((name, code) -> out.put(name, Integer.valueOf(code)));
        return out;
    }

    /** Every {@code GLFW_KEY_*} without the prefix, by its value; from the class file, as the class itself would load its native library. */
    public static Map<Integer, String> glfw() throws java.io.IOException {
        var out = new TreeMap<Integer, String>();
        try (var in = Lwjgl2Keys.class.getResourceAsStream("/org/lwjgl/glfw/GLFW.class")) {
            var node = new org.objectweb.asm.tree.ClassNode();
            new org.objectweb.asm.ClassReader(in).accept(node, org.objectweb.asm.ClassReader.SKIP_CODE);
            for (var f : node.fields) {
                if (!f.name.startsWith("GLFW_KEY_") || !(f.value instanceof Integer value) || value < 0) continue;
                String name = f.name.substring("GLFW_KEY_".length());
                if (!name.equals("LAST")) out.put(value, name);
            }
        }
        return out;
    }

    /** LWJGL 2's code of a GLFW key, null when it had no such key (F20 to F25 and the second international key). */
    public static Integer code(String glfwName) {
        return constants().get(OTHER_NAME.getOrDefault(glfwName, glfwName));
    }

    /** What the key types on a US keyboard, 0 for a key that sends no character event. */
    public static char types(int glfw, String glfwName) {
        if (glfwName.startsWith("KP_")) {
            int at = java.util.List.of("DECIMAL", "DIVIDE", "MULTIPLY", "SUBTRACT", "ADD", "EQUAL").indexOf(glfwName.substring(3));
            return at >= 0 ? "./*-+=".charAt(at) : glfwName.equals("KP_ENTER") ? 0 : glfwName.charAt(3);
        }
        if (glfwName.startsWith("WORLD_")) return glfwName.equals("WORLD_1") ? '<' : '\u00e4';
        return glfw <= 96 ? Character.toLowerCase((char) glfw) : 0;
    }

    /** The control character of a key that sends no character event: LWJGL 2 gave it with the key. */
    public static char control(String glfwName) {
        return switch (glfwName) {
            case "ENTER", "KP_ENTER" -> 13;
            case "BACKSPACE" -> 8;
            case "TAB" -> 9;
            case "ESCAPE" -> 27;
            default -> 0;
        };
    }
}
