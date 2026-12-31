package org.kylebeep.legacyconnector.core;

import java.lang.reflect.Field;

/**
 * {@link LegacyMods} keeps the order it made last and compares only what the mods declare with it. A test that lists mods of its own and puts the list
 * back forgets that order too: the next test with as many mods would get this one's.
 */
public final class ModOrderForTests {
    private ModOrderForTests() {}

    public static void forget() {
        try {
            Field order = LegacyMods.class.getDeclaredField("orderCache");
            order.setAccessible(true);
            order.set(null, null);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }
}
