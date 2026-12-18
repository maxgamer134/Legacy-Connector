package org.kylepitcock.legacyconnector.util;

import java.lang.reflect.Field;
import java.util.IdentityHashMap;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.registries.BuiltInRegistries;

/**
 * Opens the built-in item registry for a test that constructs or registers modern items, and puts back its frozen state afterwards: tests share one
 * JVM, and a later test may rely on the registry being frozen ({@code LateRootRegistry1192Test}). Items constructed but never registered while open
 * are left out of the restored state, as {@code LegacyItemModifiersTest} does.
 */
public final class OpenItemRegistry {
    private static final Field FROZEN;
    private static final Field INTRUSIVE;

    static {
        try {
            FROZEN = MappedRegistry.class.getDeclaredField("frozen");
            FROZEN.setAccessible(true);
            INTRUSIVE = MappedRegistry.class.getDeclaredField("unregisteredIntrusiveHolders");
            INTRUSIVE.setAccessible(true);
        } catch (ReflectiveOperationException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    private final boolean wasFrozen;
    private final Object intrusive;

    private OpenItemRegistry() throws ReflectiveOperationException {
        wasFrozen = FROZEN.getBoolean(BuiltInRegistries.ITEM);
        intrusive = INTRUSIVE.get(BuiltInRegistries.ITEM);
        FROZEN.setBoolean(BuiltInRegistries.ITEM, false);
        if (intrusive == null) INTRUSIVE.set(BuiltInRegistries.ITEM, new IdentityHashMap<>());
    }

    /** Opens the registry; {@link #restore} puts back what it was. */
    public static OpenItemRegistry open() throws ReflectiveOperationException {
        return new OpenItemRegistry();
    }

    public void restore() throws ReflectiveOperationException {
        INTRUSIVE.set(BuiltInRegistries.ITEM, intrusive);
        FROZEN.setBoolean(BuiltInRegistries.ITEM, wasFrozen);
    }
}
