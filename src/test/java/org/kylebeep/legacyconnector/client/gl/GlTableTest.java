package org.kylebeep.legacyconnector.client.gl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.lwjgl.opengl.GLCapabilities;

/** The table of watched calls says how the driver's functions are called: a wrong type would hand broken arguments to the driver. Compared with LWJGL's own declarations. */
class GlTableTest {
    private static final String[] CLASSES = {"GL11C", "GL12C", "GL13C", "GL14C", "GL15C", "GL20C", "GL30C", "GL31C", "GL32C", "GL40C", "GL42C", "GL43C", "GL44C"};

    private static Method declared(String name) throws ClassNotFoundException {
        for (String c : CLASSES) {
            Class<?> type = Class.forName("org.lwjgl.opengl." + c, false, GlTableTest.class.getClassLoader());
            for (Method m : type.getDeclaredMethods()) if (Modifier.isNative(m.getModifiers()) && (m.getName().equals(name) || m.getName().equals("n" + name))) return m;
        }
        return null;
    }

    private static char type(Class<?> c) {
        return c == void.class ? 'V' : c == int.class ? 'i' : c == long.class ? 'p' : c == boolean.class ? 'z' : c == float.class ? 'f' : '?';
    }

    @Test
    void everyCallHasTheTypesLwjglDeclares() throws Exception {
        Set<String> names = new HashSet<>();
        for (int i = 0; i < GlTable.CALLS.length; i++) {
            String name = GlTable.name(i);
            assertTrue(names.add(name), name + " is listed twice");
            assertNotNull(GLCapabilities.class.getField(name), name);
            Method m = declared(name);
            assertNotNull(m, "LWJGL has no native method for " + name);
            StringBuilder types = new StringBuilder();
            for (Class<?> p : m.getParameterTypes()) types.append(type(p));
            assertEquals(types.toString(), GlTable.types(i), name);
            assertEquals(type(m.getReturnType()), GlTable.answer(i), name);
            assertEquals(i, GlTable.index(name));
        }
    }
}
