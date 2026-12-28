package org.kylebeep.legacyconnector.v1_19_2.migrate;

import com.mojang.serialization.Lifecycle;
import legacyconnector.v1_20_1.net.minecraftforge.registries.ForgeRegistryWrapper;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistrationInfo;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A legacy registry narrower than the 1.21.1 registry it lives in (Forge 1.18.2's STRUCTURE_FEATURES in the structure type registry; ATM7 run 71:
 * Structures Compass cast every entry to a structure feature and met vanilla's types).
 */
class NarrowLegacyRegistry1182Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        Worldgen1192Test.bootstrap();
    }

    @Test
    void onlyVisibleEntriesAreListedAndFound() {
        ResourceKey<Registry<Object>> key = ResourceKey.createRegistryKey(Identifier.fromNamespaceAndPath("legacytest", "narrow"));
        MappedRegistry<Object> registry = new MappedRegistry<>(key, Lifecycle.stable());
        registry.register(ResourceKey.create(key, Identifier.fromNamespaceAndPath("minecraft", "vanilla")), (Object) 7, RegistrationInfo.BUILT_IN);
        registry.register(ResourceKey.create(key, Identifier.fromNamespaceAndPath("legacytest", "feature")), (Object) "feature", RegistrationInfo.BUILT_IN);
        ForgeRegistryWrapper<Object> legacy = new ForgeRegistryWrapper<>(registry, v -> v instanceof String);
        assertEquals(List.of("feature"), List.copyOf(legacy.getValues()));
        List<Object> iterated = new java.util.ArrayList<>();
        legacy.forEach(iterated::add);
        assertEquals(List.of("feature"), iterated);
        assertEquals(Set.of(Identifier.fromNamespaceAndPath("legacytest", "feature")), legacy.getKeys());
        assertEquals(1, legacy.getEntries().size());
        assertNull(legacy.getValue(Identifier.fromNamespaceAndPath("minecraft", "vanilla")));
        assertFalse(legacy.containsKey(Identifier.fromNamespaceAndPath("minecraft", "vanilla")));
        assertTrue(legacy.containsKey(Identifier.fromNamespaceAndPath("legacytest", "feature")));
        // the plain wrapper still answers everything
        assertEquals(2, new ForgeRegistryWrapper<>(registry).getValues().size());
    }
}
