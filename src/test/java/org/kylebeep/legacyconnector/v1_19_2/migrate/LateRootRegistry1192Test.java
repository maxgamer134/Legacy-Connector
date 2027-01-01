package org.kylebeep.legacyconnector.v1_19_2.migrate;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.serialization.Lifecycle;
import net.minecraft.SharedConstants;
import net.minecraft.core.Holder;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.WritableRegistry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** ATM7 run 92: Repurposed Structures adds a registry of its own to the root registry when a class first loads at server start (1.18.2 allowed it). */
class LateRootRegistry1192Test {
    @BeforeAll
    static void boot() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void aLateRegistryForTheFrozenRootKeepsItsOwnObject() {
        var root = (MappedRegistry<?>) BuiltInRegistries.REGISTRY;
        boolean was = root.frozen;
        root.frozen = true; // as after bootstrap; a test before this one may have left it open
        try {
            lateInTheFrozenRoot();
        } finally {
            root.frozen = was;
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void lateInTheFrozenRoot() {
        ResourceKey key = ResourceKey.create(ResourceKey.createRegistryKey(ResourceLocation.withDefaultNamespace("root")),
                ResourceLocation.fromNamespaceAndPath("lcroottest", "json_conditions"));
        MappedRegistry<String> own = new MappedRegistry<>(ResourceKey.createRegistryKey(ResourceLocation.fromNamespaceAndPath("lcroottest", "json_conditions")),
                Lifecycle.stable());
        Holder<?> h = Common1192.register((WritableRegistry) BuiltInRegistries.REGISTRY, key, own, Lifecycle.stable());
        assertSame(own, h.value());
        assertFalse(BuiltInRegistries.REGISTRY.containsKey(key.location()), "the root stays as it was");
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void anyOtherFrozenRegistryStillThrows() {
        // a registry of its own, frozen here: the built-in ones may be left open by other test classes of this JVM (the swap tests)
        ResourceKey<? extends net.minecraft.core.Registry<String>> regKey = ResourceKey.createRegistryKey(ResourceLocation.fromNamespaceAndPath("lcroottest", "frozen"));
        MappedRegistry<String> frozen = new MappedRegistry<>(regKey, Lifecycle.stable());
        frozen.freeze();
        ResourceKey key = ResourceKey.create(regKey, ResourceLocation.fromNamespaceAndPath("lcroottest", "late_entry"));
        assertThrows(IllegalStateException.class, () -> Common1192.register((WritableRegistry) frozen, key, "late", Lifecycle.stable()));
    }
}
