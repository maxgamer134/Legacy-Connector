package org.kylebeep.legacyconnector;

import org.kylebeep.legacyconnector.compat.jdk.ReflectionCompat;
import org.kylebeep.legacyconnector.core.LegacyEnums;

/** Takes constants that a test added to an enum out again: the enums are shared by all test classes of this JVM. */
public final class EnumsForTests {
    private EnumsForTests() {}

    public static <E extends Enum<E>> void putBack(Class<E> type, E[] before) throws ReflectiveOperationException {
        var values = LegacyEnums.class.getDeclaredMethod("valuesField", Class.class);
        values.setAccessible(true);
        ReflectionCompat.set((java.lang.reflect.Field) values.invoke(null, type), null, before);
        var caches = LegacyEnums.class.getDeclaredMethod("resetEnumCaches", Class.class, int.class);
        caches.setAccessible(true);
        caches.invoke(null, type, before.length);
    }
}
