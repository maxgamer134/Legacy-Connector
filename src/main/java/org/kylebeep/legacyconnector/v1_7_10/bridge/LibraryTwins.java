package org.kylebeep.legacyconnector.v1_7_10.bridge;

import java.io.File;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import legacyconnector.v1_7_10.codechicken.lib.config.ConfigFile;
import legacyconnector.v1_7_10.codechicken.lib.config.ConfigTag;
import legacyconnector.v1_7_10.codechicken.lib.config.ConfigTagParent;
import org.kylebeep.legacyconnector.util.Declared;

/**
 * A value of a library type of the shim as the same type of the library's own jar. When a pack holds the real library, its mods name the real
 * types, while the shim of another mod's API (which came with the library) answers with the shim's: the linker puts this call between them.
 */
public final class LibraryTwins {
    private static final Map<File, Object> CONFIG_FILES = new ConcurrentHashMap<>();

    private static final java.util.Set<String> TOLD = ConcurrentHashMap.newKeySet();

    private LibraryTwins() {
    }

    /** The value as a {@code wanted}, null when it cannot be one (or is null). Called by linked code. */
    public static Object to(Object value, Class<?> wanted) {
        if (value == null || wanted.isInstance(value)) return value;
        try {
            if (value instanceof ConfigTagParent tag) return config(tag, wanted);
            return copy(value, wanted);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            // called by a mod's own code, maybe every tick: said once
            if (TOLD.add(wanted.getName() + value.getClass().getName())) {
                org.slf4j.LoggerFactory.getLogger("LegacyConnector").warn("No {} for a {}: {}", wanted.getName(), value.getClass().getName(), e.toString());
            }
            return null;
        }
    }

    /**
     * The library's own reading of the same config file, one for the whole game, and the tag of the same name in it. Both write the file as a whole:
     * a value set on one side is seen by the other only after a restart.
     */
    private static Object config(ConfigTagParent tag, Class<?> wanted) throws ReflectiveOperationException {
        ConfigTagParent root = tag;
        while (root instanceof ConfigTag t) root = t.parent;
        if (!(root instanceof ConfigFile source) || source.file == null) return null;
        Class<?> type = Class.forName(wanted.getPackageName() + ".ConfigFile", true, wanted.getClassLoader());
        Object file = CONFIG_FILES.get(source.file);
        if (file == null) {
            file = type.getConstructor(File.class).newInstance(source.file);
            Object other = CONFIG_FILES.putIfAbsent(source.file, file);
            if (other != null) file = other;
        }
        Object found = tag instanceof ConfigTag t ? type.getMethod("getTag", String.class).invoke(file, t.qualifiedname) : file;
        return wanted.isInstance(found) ? found : null;
    }

    /** A plain value (a rectangle): the public numbers of the same names. Anything that holds more is not copied. */
    private static Object copy(Object value, Class<?> wanted) throws ReflectiveOperationException {
        if (!value.getClass().getSimpleName().equals(wanted.getSimpleName())) return null;
        Object out = wanted.getConstructor().newInstance();
        for (Field to : wanted.getFields()) {
            if (Modifier.isStatic(to.getModifiers()) || Modifier.isFinal(to.getModifiers())) continue;
            if (!to.getType().isPrimitive()) return null;
            to.set(out, Declared.publicField(value.getClass(), to.getName()).get(value));
        }
        return out;
    }
}
