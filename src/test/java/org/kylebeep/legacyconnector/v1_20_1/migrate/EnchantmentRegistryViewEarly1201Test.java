package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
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
        Identifier id = Identifier.fromNamespaceAndPath("minecraft", "sharpness");
        LegacyEnchantment e = LegacyEnchantment.ofId(id);
        @SuppressWarnings({"unchecked", "rawtypes"})
        net.minecraft.core.Registry<Object> view = (net.minecraft.core.Registry) HolderCompat.enchantmentRegistry(); // erased, as translated code calls it
        assertEquals(id, view.getKey(e));
        assertEquals(java.util.Optional.of(ResourceKey.create(Registries.ENCHANTMENT, id)), view.getResourceKey(e));
    }

    /** A data library keeps {@code Registry.ENCHANTMENT.byNameCodec()} in a static field built while mods load and decodes "minecraft:unbreaking" with it. */
    @Test
    void theNameCodecBuiltBeforeAnyWorldReadsAVanillaEnchantment() {
        @SuppressWarnings({"unchecked", "rawtypes"})
        net.minecraft.core.Registry<Object> view = (net.minecraft.core.Registry) HolderCompat.enchantmentRegistry();
        com.mojang.serialization.Codec<Object> codec = view.byNameCodec();
        Identifier id = Identifier.fromNamespaceAndPath("minecraft", "unbreaking");
        var decoded = codec.parse(com.mojang.serialization.JsonOps.INSTANCE, new com.google.gson.JsonPrimitive(id.toString()));
        Object e = decoded.getOrThrow();
        assertEquals(id, view.getKey(e));
        assertEquals(new com.google.gson.JsonPrimitive(id.toString()), codec.encodeStart(com.mojang.serialization.JsonOps.INSTANCE, e).getOrThrow());
    }
}
