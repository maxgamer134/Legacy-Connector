package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.mojang.serialization.Lifecycle;
import java.util.List;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** An entry registered twice in a registry a mod made for itself, as 1.20.1's {@code registerMapping} took it. */
class RepeatedEntry1201Test {
    private static final ResourceKey<Registry<Object>> OWN = ResourceKey.createRegistryKey(ResourceLocation.parse("test:own"));

    @BeforeAll
    static void boot() throws ReflectiveOperationException {
        GameForTests.living();
    }

    private static ResourceKey<Object> key(String name) {
        return ResourceKey.create(OWN, ResourceLocation.parse("test:" + name));
    }

    @Test
    void theLaterEntryOfANameCounts() {
        var registry = new MappedRegistry<Object>(OWN, Lifecycle.experimental(), false);
        Object first = new Object(), other = new Object(), later = new Object();
        var holder = Round11Compat.registerMapping(registry, 0, key("empty"), first, Lifecycle.experimental());
        Round11Compat.registerMapping(registry, 1, key("other"), other, Lifecycle.experimental());
        assertSame(holder, Round11Compat.registerMapping(registry, 0, key("empty"), later, Lifecycle.stable()));
        assertEquals(2, registry.size());
        assertSame(later, registry.get(key("empty")));
        assertSame(later, holder.value());
        assertSame(later, registry.byId(0));
        assertEquals(0, registry.getId(later));
        assertEquals(1, registry.getId(other));
        assertEquals(key("empty"), registry.getResourceKey(later).orElseThrow());
        assertFalse(registry.getResourceKey(first).isPresent());
        assertEquals(-1, registry.getId(first));
        assertEquals(List.of(later, other), registry.stream().toList());
        registry.freeze();
        assertSame(later, registry.getHolderOrThrow(key("empty")).value());
    }

    @Test
    void theSameEntryAgainChangesNothing() {
        var registry = new MappedRegistry<Object>(OWN, Lifecycle.experimental(), false);
        Object value = new Object();
        var holder = Round11Compat.register(registry, key("a"), value, Lifecycle.stable());
        assertSame(holder, Round11Compat.register(registry, key("a"), value, Lifecycle.stable()));
        assertEquals(1, registry.size());
        assertEquals(0, registry.getId(value));
    }

    @Test
    void aValueMayHaveTwoNames() {
        var registry = new MappedRegistry<Object>(OWN, Lifecycle.experimental(), false);
        Object value = new Object();
        Round11Compat.register(registry, key("a"), value, Lifecycle.stable());
        Round11Compat.register(registry, key("b"), value, Lifecycle.stable());
        assertEquals(2, registry.size());
        assertSame(value, registry.get(key("a")));
        assertSame(value, registry.get(key("b")));
        assertEquals(key("b"), registry.getResourceKey(value).orElseThrow());
        assertEquals(1, registry.getId(value));

        Object later = new Object();
        Round11Compat.register(registry, key("a"), later, Lifecycle.stable());
        assertEquals(0, registry.getId(later), "the first name keeps its number");
        assertEquals(1, registry.getId(value));
        assertSame(value, registry.get(key("b")));
    }

    /** A holder somebody asked for before the entry came is no entry: the registration is the first one. */
    @Test
    void aNameOnlyAskedForIsNotTaken() {
        var registry = new MappedRegistry<Object>(OWN, Lifecycle.experimental(), false);
        var asked = registry.createRegistrationLookup().getOrThrow(key("a"));
        Object value = new Object();
        assertSame(asked, Round11Compat.register(registry, key("a"), value, Lifecycle.stable()));
        assertEquals(0, registry.getId(value));
        assertSame(value, registry.get(key("a")));
    }

    @Test
    void aFrozenRegistryTakesNothing() {
        var registry = new MappedRegistry<Object>(OWN, Lifecycle.experimental(), false);
        Round11Compat.register(registry, key("a"), new Object(), Lifecycle.stable());
        registry.freeze();
        assertNull(RepeatedEntry1201.register(registry, key("a"), new Object(), net.minecraft.core.RegistrationInfo.BUILT_IN));
        assertThrows(IllegalStateException.class, () -> Round11Compat.register(registry, key("a"), new Object(), Lifecycle.stable()));
    }
}
