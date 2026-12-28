package org.kylebeep.legacyconnector.v1_18_2.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import com.mojang.serialization.Lifecycle;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.RegistrationInfo;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

/** An experimental registry made stable keeps its entries, their ids and their packs. */
class StableDimensions1182Test {
    @Test
    void theEntriesStayAndCountAsStable() {
        ResourceKey<Registry<String>> name = ResourceKey.createRegistryKey(Identifier.parse("test:things"));
        MappedRegistry<String> from = new MappedRegistry<>(name, Lifecycle.experimental());
        for (String id : List.of("b", "a", "c")) {
            from.register(ResourceKey.create(name, Identifier.parse("test:" + id)), id, new RegistrationInfo(Optional.empty(), Lifecycle.experimental()));
        }
        Registry<String> stable = StableDimensions1182.stable(from.freeze());
        assertSame(Lifecycle.stable(), stable.registryLifecycle());
        assertEquals(List.of("b", "a", "c"), stable.stream().toList());
        assertEquals("a", stable.getValue(Identifier.parse("test:a")));
        assertEquals(2, stable.getId("c"));
    }
}
