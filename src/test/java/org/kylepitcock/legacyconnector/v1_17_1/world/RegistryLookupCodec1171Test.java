package org.kylepitcock.legacyconnector.v1_17_1.world;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import com.mojang.serialization.Lifecycle;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

/** While the data pack loads there is no server: the registry comes from the decoding ops' owner, the registry's own lookup. */
class RegistryLookupCodec1171Test {
    private static final ResourceKey<Registry<Object>> KEY = ResourceKey.createRegistryKey(ResourceLocation.fromNamespaceAndPath("legacyconnector", "lookup_codec_test"));

    @Test
    void theRegistryIsFoundBehindItsLookup() {
        MappedRegistry<Object> registry = new MappedRegistry<>(KEY, Lifecycle.stable());
        assertSame(registry, RegistryLookupCodec1171.fromOwner(registry.asLookup()));
        assertSame(registry, RegistryLookupCodec1171.fromOwner(registry.holderOwner()));
        assertSame(registry, RegistryLookupCodec1171.fromOwner(registry));
    }

    @Test
    void anOwnerWithoutARegistryGivesNull() {
        assertNull(RegistryLookupCodec1171.fromOwner(new Object()));
        assertNull(RegistryLookupCodec1171.fromOwner(null));
    }
}
