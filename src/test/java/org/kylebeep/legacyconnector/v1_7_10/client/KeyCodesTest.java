package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.junit.jupiter.api.Test;
import org.lwjgl.glfw.GLFW;

/** The one key table against LWJGL 2's own constants. */
class KeyCodesTest {
    @Test
    void everyKeyHasLwjgl2sCode() throws Exception {
        var expected = new TreeMap<String, Integer>();
        var actual = new TreeMap<String, Integer>();
        var used = new HashMap<Integer, String>();
        var keys = Lwjgl2Keys.glfw();
        assertTrue(keys.size() >= 120, keys.toString());
        int own = 0;
        for (var key : keys.entrySet()) {
            int code = LegacyKeys.toLegacy(key.getKey());
            Integer original = Lwjgl2Keys.code(key.getValue());
            if (original == null) {
                own++;
                assertNotEquals(0, code, key.getValue());
                assertTrue(!Lwjgl2Keys.constants().containsValue(code), key.getValue() + " has the code of another key");
            } else {
                expected.put(key.getValue(), original);
                actual.put(key.getValue(), code);
            }
            assertEquals(null, used.put(code, key.getValue()), key.getValue() + " shares its code");
            assertEquals(code, KeyCodes.fromGlfw(key.getKey()));
            assertEquals((int) key.getKey(), KeyCodes.toGlfw(code), key.getValue() + " and back");
        }
        assertEquals(expected, actual);
        assertEquals(7, own, "F20 to F25 and the second international key");
    }

    @Test
    void noKeyHasNoCode() {
        for (int glfw : new int[] {-1, 0, 1, 7}) assertEquals(0, LegacyKeys.toLegacy(glfw));
        assertEquals(GLFW.GLFW_KEY_WORLD_1, KeyCodes.toGlfw(86), "the code of earlier versions");
    }

    @Test
    void namesAreTheConstants() {
        Lwjgl2Keys.constants().forEach((name, code) -> {
            assertEquals(name, KeyCodes.name(code));
            assertEquals((int) code, KeyCodes.index(name));
            assertEquals(name, KeyCodes.name(code, key -> null));
            assertEquals((int) code, KeyCodes.index(name, key -> null));
        });
        assertEquals(null, KeyCodes.name(0));
        assertEquals(0, KeyCodes.index("NONE", key -> null));
        assertEquals(0, KeyCodes.index(null, key -> null));
    }

    /** What a mod reads and writes: a comma key is COMMA, as it was, and a config that says COMMA (or the comma of earlier versions) finds it. */
    @Test
    void namesOnAUsKeyboard() {
        java.util.function.IntFunction<String> us = key -> key == GLFW.GLFW_KEY_WORLD_1 ? "\\" : String.valueOf(Character.toLowerCase((char) key));
        Lwjgl2Keys.constants().forEach((name, code) -> {
            assertEquals(name, KeyCodes.name(code, us));
            assertEquals((int) code, KeyCodes.index(name, us));
        });
        assertEquals(51, KeyCodes.index(",", us));
        assertEquals(33, KeyCodes.index("f", us));
    }

    /** A French keyboard: LWJGL 2 named a key by what is printed on it, and every name leads back to its key. */
    @Test
    void namesOnAFrenchKeyboard() {
        var french = new HashMap<Integer, String>(Map.of((int) 'Q', "a", (int) 'A', "q", (int) 'W', "z", (int) 'Z', "w", (int) 'M', ",", (int) ';', "m",
                (int) ',', ";", (int) '.', ":", (int) '/', "!", (int) '1', "&"));
        java.util.function.IntFunction<String> layout = key -> french.getOrDefault(key, String.valueOf(Character.toLowerCase((char) key)));
        assertEquals(List.of("A", "Q", "Z", "W", "COMMA", "M", "SEMICOLON", "PERIOD", "SLASH", "1"),
                java.util.stream.Stream.of(16, 30, 17, 44, 50, 39, 51, 52, 53, 2).map(code -> KeyCodes.name(code, layout)).toList());
        for (int code : Lwjgl2Keys.constants().values()) assertEquals(code, KeyCodes.index(KeyCodes.name(code, layout), layout));
        // German: the minus stands where the slash does, and the key right of the zero prints a letter LWJGL 2 had no name for
        java.util.function.IntFunction<String> german = key -> key == '/' ? "-" : key == '-' ? "\u00df" : String.valueOf(Character.toLowerCase((char) key));
        assertEquals("MINUS", KeyCodes.name(53, german));
        assertEquals(53, KeyCodes.index("MINUS", german));
        assertEquals(12, KeyCodes.index(KeyCodes.name(12, german), german));
    }
}
