package org.kylebeep.legacyconnector.compat.jdk;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Method;
import org.junit.jupiter.api.Test;

/** A mod that ends the JVM by reflection (IndustrialCraft 2's {@code Util.exit}: {@code java.lang.Shutdown.exit}) is not let to, like one that calls System.exit. */
class ReflectedExitTest {
    /** Any exit but the JVM's: a mod's own method of that name is its own. */
    public static int exit(int code) {
        return code + 1;
    }

    @Test
    void everyWayToEndTheJvmIsKnown() throws Exception {
        assertTrue(JdkCompat.endsTheGame(Class.forName("java.lang.Shutdown").getDeclaredMethod("exit", int.class)));
        assertTrue(JdkCompat.endsTheGame(Class.forName("java.lang.Shutdown").getDeclaredMethod("halt", int.class)));
        assertTrue(JdkCompat.endsTheGame(System.class.getMethod("exit", int.class)));
        assertTrue(JdkCompat.endsTheGame(Runtime.class.getMethod("exit", int.class)));
        assertTrue(JdkCompat.endsTheGame(Runtime.class.getMethod("halt", int.class)));
        assertFalse(JdkCompat.endsTheGame(ReflectedExitTest.class.getMethod("exit", int.class)));
        assertFalse(JdkCompat.endsTheGame(System.class.getMethod("gc")));
    }

    @Test
    void theCallReturnsAndTheGameGoesOn() throws Exception {
        Method exit = System.class.getMethod("exit", int.class);
        assertNull(ReflectionCompat.invoke(exit, null, 1));
        assertNull(ReflectionCompat.invoke(Class.forName("java.lang.Shutdown").getDeclaredMethod("exit", int.class), null, 1));
        assertTrue(Integer.valueOf(8).equals(ReflectionCompat.invoke(ReflectedExitTest.class.getMethod("exit", int.class), null, 7)));
    }
}
