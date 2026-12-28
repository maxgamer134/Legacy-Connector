package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * 1.20.1's root registry named the enchantment registry; 1.21.1's does not (enchantments are data). Code that sets something up per built-in registry
 * (a script engine registering one type conversion per registry's object class) missed enchantments, so a script's {@code enchant('looting', 1)} found no
 * conversion from the id. The root registry seen by translated code names the key and answers it with the layer's view.
 */
class RootRegistryEnchantmentKey1201Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        if (net.neoforged.fml.loading.LoadingModList.get() == null) {
            net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
        }
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test
    void theRootRegistryNamesAndAnswersTheEnchantmentRegistry() {
        assertFalse(BuiltInRegistries.REGISTRY.registryKeySet().contains(Registries.ENCHANTMENT));
        assertTrue(HolderCompat.registryKeySet(BuiltInRegistries.REGISTRY).contains(Registries.ENCHANTMENT));
        assertTrue(HolderCompat.registryKeySet(BuiltInRegistries.REGISTRY).contains(Registries.ITEM));
        assertSame(HolderCompat.enchantmentRegistry(), HolderCompat.registryGet(BuiltInRegistries.REGISTRY, Registries.ENCHANTMENT));
        assertEquals(java.util.Optional.of(HolderCompat.enchantmentRegistry()), HolderCompat.registryGetOptional(BuiltInRegistries.REGISTRY, Registries.ENCHANTMENT));
    }

    @Test
    void otherRegistriesAndKeysAnswerAsTheyAre() {
        assertEquals(BuiltInRegistries.ITEM.registryKeySet(), HolderCompat.registryKeySet(BuiltInRegistries.ITEM));
        assertSame(BuiltInRegistries.ITEM, HolderCompat.registryGet(BuiltInRegistries.REGISTRY, Registries.ITEM));
        var stone = net.minecraft.resources.ResourceKey.create(Registries.ITEM, net.minecraft.resources.Identifier.withDefaultNamespace("stone"));
        assertSame(net.minecraft.world.item.Items.STONE, HolderCompat.registryGet(BuiltInRegistries.ITEM, stone));
        assertEquals(java.util.Optional.of(net.minecraft.world.item.Items.STONE), HolderCompat.registryGetOptional(BuiltInRegistries.ITEM, stone));
    }
}
