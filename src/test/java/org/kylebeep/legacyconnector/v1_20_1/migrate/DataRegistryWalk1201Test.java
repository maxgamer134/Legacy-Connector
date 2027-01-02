package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** The registries 1.20.1 had built in that 1.21.1 fills from data, as a translated mod finds them on the root registry. */
class DataRegistryWalk1201Test {
    @BeforeAll
    static void bootstrap() {
        GameForTests.boot();
    }

    @Test
    void theRootWalkReachesTheRegistriesThatAreDataNow() {
        List<ResourceKey<?>> keys = new ArrayList<>();
        HolderCompat.rootForEach(BuiltInRegistries.REGISTRY, r -> keys.add(((Registry<?>) r).key()));
        assertTrue(keys.contains(Registries.ENCHANTMENT), "enchantments");
        assertTrue(keys.contains(Registries.PAINTING_VARIANT), "painting variants");
        assertTrue(keys.contains(Registries.BANNER_PATTERN), "banner patterns");
        assertEquals(BuiltInRegistries.REGISTRY.size() + 3, keys.size());
    }

    @Test
    void anotherRegistryIsWalkedAsItIs() {
        List<Object> seen = new ArrayList<>();
        HolderCompat.rootForEach(BuiltInRegistries.SOUND_EVENT, seen::add);
        assertEquals(BuiltInRegistries.SOUND_EVENT.size(), seen.size());
    }

    /** A registrar asks the root registry whether it holds the registry before it makes one of that name. */
    @Test
    void theRootRegistryHoldsThem() {
        for (ResourceKey<?> key : List.of(Registries.ENCHANTMENT, Registries.PAINTING_VARIANT, Registries.BANNER_PATTERN)) {
            assertTrue(HolderCompat.registryContainsKey(BuiltInRegistries.REGISTRY, key.location()), key.toString());
            assertEquals(key, ((Registry<?>) HolderCompat.registryGet(BuiltInRegistries.REGISTRY, key.location())).key());
        }
    }
}
