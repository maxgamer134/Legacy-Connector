package org.kylebeep.legacyconnector.v1_18_2.migrate;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.serialization.Lifecycle;
import java.util.Map;
import net.minecraft.core.MappedRegistry;
import net.minecraft.resources.ResourceKey;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.v1_20_1.migrate.ReflectiveFields1201;

/**
 * Forge 1.18.2's {@code holders} field read twice by reflection reaches the registry's unregistered intrusive holders: a mod removing a block it never
 * registers there keeps the freeze from reporting it.
 */
class RegistryHolders1182Test {
    @Test
    void theOldHoldersFieldsReachTheUnregisteredIntrusiveHolders() {
        MappedRegistry<Object> registry = new MappedRegistry<>(ResourceKey.createRegistryKey(
                net.minecraft.resources.Identifier.fromNamespaceAndPath("test", "things")), Lifecycle.stable(), true);
        Object fake = new Object();
        registry.createIntrusiveHolder(fake);
        Object wrapper = ReflectiveFields1201.getPrivateValue(registry.getClass(), registry, "holders");
        Object holders = ReflectiveFields1201.getPrivateValue(wrapper.getClass(), wrapper, "holders");
        assertTrue(holders instanceof Map<?, ?> map && map.containsKey(fake), String.valueOf(holders));
        ((Map<?, ?>) holders).remove(fake);
        assertFalse(registry.unregisteredIntrusiveHolders.containsKey(fake));
    }
}
