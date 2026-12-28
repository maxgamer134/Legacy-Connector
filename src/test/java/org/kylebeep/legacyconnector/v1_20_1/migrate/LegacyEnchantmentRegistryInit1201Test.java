package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.lang.reflect.Field;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * The layer's enchantment registry is made without NeoForge's registration check: with it, making the registry recorded its key in RegistryManager's
 * global pending list, so loading the class after a NewRegistryEvent had fired (later in a test JVM, in another test order) threw, and every class
 * touching the registry failed to load. The runtime registers it itself in its NewRegistryEvent listener.
 */
class LegacyEnchantmentRegistryInit1201Test {
    @Test
    void makingTheRegistryLeavesNeoForgesPendingListAlone() throws Exception {
        assertEquals("legacyconnector:legacy_enchantment", LegacyEnchantments.REGISTRY.key().identifier().toString());
        Field pending = net.neoforged.neoforge.registries.RegistryManager.class.getDeclaredField("pendingModdedRegistries");
        pending.setAccessible(true);
        Object list = pending.get(null);
        if (list instanceof Set<?> set) assertFalse(set.contains(LegacyEnchantments.KEY.identifier()), "the key is not tracked");
    }
}
