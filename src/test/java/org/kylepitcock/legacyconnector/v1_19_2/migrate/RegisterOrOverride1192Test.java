package org.kylepitcock.legacyconnector.v1_19_2.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.serialization.Lifecycle;
import java.util.OptionalInt;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.RegistrationInfo;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** {@code registerOrOverride} of 1.19.2 code for a key the registry already holds (ATM8 client run 27: a dimension of a data pack) keeps that entry. */
class RegisterOrOverride1192Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test
    void anEntryAlreadyHeldStaysAndANewOneIsRegistered() {
        ResourceKey<net.minecraft.core.Registry<String>> type = ResourceKey.createRegistryKey(ResourceLocation.fromNamespaceAndPath("lctest", "names"));
        MappedRegistry<String> registry = new MappedRegistry<>(type, Lifecycle.stable());
        ResourceKey<String> held = ResourceKey.create(type, ResourceLocation.fromNamespaceAndPath("lctest", "held"));
        registry.register(held, "from data", RegistrationInfo.BUILT_IN);

        var holder = Pools1192.registerOrOverride(registry, OptionalInt.empty(), held, "from code", Lifecycle.stable());
        assertEquals("from data", holder.value());
        assertEquals(1, registry.size());

        ResourceKey<String> fresh = ResourceKey.create(type, ResourceLocation.fromNamespaceAndPath("lctest", "fresh"));
        Pools1192.registerOrOverride(registry, OptionalInt.empty(), fresh, "new", Lifecycle.stable());
        assertTrue(registry.containsKey(fresh));
        assertEquals("new", registry.get(fresh));
    }
}
