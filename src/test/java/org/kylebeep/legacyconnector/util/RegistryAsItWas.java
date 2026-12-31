package org.kylebeep.legacyconnector.util;

import java.lang.reflect.Field;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.Holder;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;

/**
 * Opens a built-in registry for a test that makes blocks or items, and puts it back as it was: what the test registered is taken out, what it made without
 * registering is forgotten (freezing the registry fails otherwise, in whichever test comes next), and it is frozen again when it was.
 */
public final class RegistryAsItWas {
    private final MappedRegistry<?> registry;
    private final boolean frozen;
    private final Object unregistered;
    private final int size;

    private RegistryAsItWas(Registry<?> registry) throws ReflectiveOperationException {
        this.registry = (MappedRegistry<?>) registry;
        frozen = field("frozen").getBoolean(registry);
        unregistered = field("unregisteredIntrusiveHolders").get(registry);
        size = byId().size();
        field("frozen").setBoolean(registry, false);
        field("unregisteredIntrusiveHolders").set(registry, unregistered == null ? new IdentityHashMap<>() : new IdentityHashMap<>((Map<?, ?>) unregistered));
    }

    public static RegistryAsItWas open(Registry<?> registry) throws ReflectiveOperationException {
        return new RegistryAsItWas(registry);
    }

    public void restore() throws ReflectiveOperationException {
        while (byId().size() > size) {
            var last = (Holder.Reference<?>) byId().remove(byId().size() - 1);
            ((Map<?, ?>) field("toId").get(registry)).remove(last.value());
            ((Map<?, ?>) field("byLocation").get(registry)).remove(last.key().location());
            ((Map<?, ?>) field("byKey").get(registry)).remove(last.key());
            ((Map<?, ?>) field("byValue").get(registry)).remove(last.value());
            ((Map<?, ?>) field("registrationInfos").get(registry)).remove(last.key());
        }
        field("unregisteredIntrusiveHolders").set(registry, unregistered);
        field("frozen").setBoolean(registry, frozen);
    }

    private List<?> byId() throws ReflectiveOperationException {
        return (List<?>) field("byId").get(registry);
    }

    private static Field field(String name) throws ReflectiveOperationException {
        Field field = MappedRegistry.class.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }
}
