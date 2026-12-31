package org.kylebeep.legacyconnector.compat.jdk;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import org.kylebeep.legacyconnector.util.Declared;

/**
 * {@code Enum.valueOf(Class, String)} for legacy code that also reaches the shim's class-backed enums (item rarity, tool and armor
 * materials...: classes, so Forge's EnumHelper can add constants). A real enum is looked up as Java does; a class-backed one through its
 * static {@code valueOf(String)}, which throws the same IllegalArgumentException for an unknown name. The loader calls this only where the
 * result is cast straight to the expected type ({@code transform.EnumLookups}).
 */
public final class EnumCompat {
    private EnumCompat() {}

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static Object valueOf(Class<?> type, String name) {
        if (type == null) throw new NullPointerException("type");
        if (type.isEnum()) return Enum.valueOf((Class) type, name);
        if (name == null) throw new NullPointerException("Name is null");
        try {
            Method valueOf = Declared.publicMethod(type, "valueOf", String.class);
            if (Modifier.isStatic(valueOf.getModifiers()) && type.isAssignableFrom(valueOf.getReturnType())) return valueOf.invoke(null, name);
        } catch (NoSuchMethodException | IllegalAccessException e) {
            // not enum-shaped: fall through
        } catch (InvocationTargetException e) {
            if (e.getCause() instanceof RuntimeException r) throw r;
            if (e.getCause() instanceof Error err) throw err;
            throw new IllegalArgumentException(e.getCause());
        }
        throw new IllegalArgumentException(type.getName() + " is not an enum class");
    }
}
