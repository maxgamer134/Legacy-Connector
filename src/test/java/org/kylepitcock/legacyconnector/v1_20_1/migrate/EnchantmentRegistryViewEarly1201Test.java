package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Before the first datapack load 1.21.1 has no enchantment registry; a 1.20.1 mod that asks the registry view for the id of an enchantment it holds (a
 * static list built during mod construction) gets the id the wrapper carries instead of "Missing registry".
 */
class EnchantmentRegistryViewEarly1201Test {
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
    void theKeyOfAHeldEnchantmentNeedsNoRegistry() {
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath("minecraft", "sharpness");
        LegacyEnchantment e = LegacyEnchantment.ofId(id);
        @SuppressWarnings({"unchecked", "rawtypes"})
        net.minecraft.core.Registry<Object> view = (net.minecraft.core.Registry) HolderCompat.enchantmentRegistry(); // erased, as translated code calls it
        assertEquals(id, view.getKey(e));
        assertEquals(java.util.Optional.of(ResourceKey.create(Registries.ENCHANTMENT, id)), view.getResourceKey(e));
    }
}
