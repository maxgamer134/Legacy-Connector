package org.kylebeep.legacyconnector.core.client;

import static org.junit.jupiter.api.Assertions.*;

import java.lang.reflect.InvocationTargetException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.kylebeep.legacyconnector.GameForTests;

/** LWJGL 2's Display answers what was set last, with a window or without one. */
class WindowAnswersTest {
    private static Class<?> display(String version) throws ClassNotFoundException {
        GameForTests.boot();
        return Class.forName("legacyconnector." + version + ".org.lwjgl.opengl.Display");
    }

    private static Object ask(Class<?> display, String method) throws ReflectiveOperationException {
        return display.getMethod(method).invoke(null);
    }

    @AfterEach
    void asAtTheStart() throws ReflectiveOperationException {
        for (String field : new String[] {"title", "resizable"}) {
            try {
                var f = Class.forName("org.kylebeep.legacyconnector.core.client.OldWindow").getDeclaredField(field);
                f.setAccessible(true);
                f.set(null, field.equals("title") ? null : true);
            } catch (ClassNotFoundException e) {
                // nothing is kept
            }
        }
    }

    @ParameterizedTest
    @CsvSource({"v1_7_10, Minecraft 1.7.10", "v1_12_2, Minecraft 1.12.2", "vb1_7_3, Minecraft Minecraft Beta 1.7.3"})
    void theTitleIsTheOneSetLast(String version, String start) throws ReflectiveOperationException {
        var display = display(version);
        assertEquals(start, ask(display, "getTitle"));
        display.getMethod("setTitle", String.class).invoke(null, start + " - with a mod");
        assertEquals(start + " - with a mod", ask(display, "getTitle"));
        // the mods of the other versions have the same window
        assertEquals(start + " - with a mod", ask(display("v1_7_10"), "getTitle"));
        display.getMethod("setTitle", String.class).invoke(null, (Object) null);
        assertEquals("", ask(display, "getTitle"));
    }

    @ParameterizedTest
    @CsvSource({"v1_7_10", "v1_12_2", "vb1_7_3"})
    void resizableIsWhatWasSet(String version) throws ReflectiveOperationException {
        var display = display(version);
        assertEquals(true, ask(display, "isResizable"));
        display.getMethod("setResizable", boolean.class).invoke(null, false);
        assertEquals(false, ask(display, "isResizable"));
    }

    @ParameterizedTest
    @CsvSource({"v1_7_10", "v1_12_2", "vb1_7_3"})
    void noModeIsRefused(String version) throws ReflectiveOperationException {
        var display = display(version);
        var mode = Class.forName("legacyconnector." + version + ".org.lwjgl.opengl.DisplayMode");
        var thrown = assertThrows(InvocationTargetException.class, () -> display.getMethod("setDisplayMode", mode).invoke(null, (Object) null));
        assertInstanceOf(NullPointerException.class, thrown.getCause());
        display.getMethod("setDisplayMode", mode).invoke(null, mode.getConstructor(int.class, int.class).newInstance(640, 480)); // no window: nothing to do
    }
}
