package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import java.lang.reflect.Field;
import net.neoforged.fml.util.ObfuscationReflectionHelper;

/**
 * Runtime of the loader pass {@code GuardedLookups1201}: a mod's guarded {@code ObfuscationReflectionHelper.findField(owner, name)}. A field that is
 * not there (a Forge field NeoForge dropped) fails with the first exception type the mod's guard catches that can stand for a missing field: NeoForge's
 * {@code UnableToFindFieldException} where the guard catches it, otherwise the guard's own reflective exception type ({@code IllegalAccessException},
 * {@code NoSuchFieldException}, {@code ReflectiveOperationException}), so the mod's fallback runs as it would have for a failed lookup on Forge.
 */
public final class GuardedLookups1201 {
    private GuardedLookups1201() {}

    public static Field findField(Class<?> owner, String name, String handlers) {
        try {
            return ObfuscationReflectionHelper.findField(owner, name);
        } catch (ObfuscationReflectionHelper.UnableToFindFieldException e) {
            // Item.maxDamage / maxStackSize, default data components now: the stand-in the plain lookups also answer (ComponentFields1201)
            Field standIn = legacyconnector.v1_20_1.ComponentFields1201.find(owner, name);
            if (standIn == null) standIn = org.kylepitcock.legacyconnector.v1_16_5.migrate.ReflectedFields1165.standIn(owner, name);
            if (standIn != null) return standIn;
            throw reported(e, handlers);
        }
    }

    /** The exception to throw for {@code failure} under a guard catching {@code handlers} (internal names, {@code *} = everything). */
    static RuntimeException reported(RuntimeException failure, String handlers) {
        for (String h : handlers.split(",")) {
            if (h.isEmpty()) continue;
            if (h.equals("*")) return failure;
            Class<?> type;
            try {
                type = Class.forName(h.replace('/', '.'), false, GuardedLookups1201.class.getClassLoader());
            } catch (ClassNotFoundException | LinkageError e) {
                continue;
            }
            if (type.isInstance(failure)) return failure;
            if (ReflectiveOperationException.class.isAssignableFrom(type) && !java.lang.reflect.Modifier.isAbstract(type.getModifiers())) {
                Throwable stand = instantiate(type, failure.getMessage());
                if (stand != null) {
                    stand.initCause(failure);
                    throw GuardedLookups1201.<RuntimeException>sneaky(stand);
                }
            }
        }
        return failure;
    }

    private static Throwable instantiate(Class<?> type, String message) {
        try {
            return (Throwable) type.getConstructor(String.class).newInstance(message);
        } catch (ReflectiveOperationException | RuntimeException e) {
            try {
                return (Throwable) type.getConstructor().newInstance();
            } catch (ReflectiveOperationException | RuntimeException e2) {
                return null;
            }
        }
    }

    @SuppressWarnings("unchecked")
    private static <T extends Throwable> RuntimeException sneaky(Throwable t) throws T {
        throw (T) t;
    }
}
