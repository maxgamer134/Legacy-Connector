package org.kylebeep.legacyconnector.v1_16_5.newbiome;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Loss row 103: in 1.16 a biome's raw id in the biome registry was its 1.16 number (the game's biomes registered under their numbers, mods' under
 * Forge's ids). A 1.16 jar's {@code getId}/{@code byId} on a biome registry answer the layer's 1.16 numbering whatever order 1.21.1's registry holds
 * them in; other maps answer as they do.
 */
class RegistryBiomeIds1165Test {
    @BeforeAll
    static void bootstrap() {
        if (net.neoforged.fml.loading.LoadingModList.get() == null) {
            net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        }
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static Biome vanilla(ResourceKey<Biome> key) {
        return net.minecraft.data.registries.VanillaRegistries.createLookup().lookupOrThrow(Registries.BIOME).getOrThrow(key).value();
    }

    @Test
    void biomeRegistryIdsAreThe116Numbers() {
        Biome desert = vanilla(Biomes.DESERT);
        Biome plains = vanilla(Biomes.PLAINS);
        Biome hill = vanilla(Biomes.FOREST);
        MappedRegistry<Biome> registry = new MappedRegistry<>(Registries.BIOME, com.mojang.serialization.Lifecycle.stable());
        // 1.21.1 raw ids 0, 1, 2 in this order
        Registry.register(registry, Biomes.DESERT, desert);
        Registry.register(registry, Biomes.PLAINS, plains);
        ResourceKey<Biome> modKey = ResourceKey.create(Registries.BIOME, ResourceLocation.fromNamespaceAndPath("lc_test", "row103_hill"));
        Registry.register(registry, modKey, hill);

        assertEquals(2, LegacyBiomeIds1165.registryGetId(registry, desert), "1.16's desert is 2");
        assertEquals(1, LegacyBiomeIds1165.registryGetId(registry, plains), "1.16's plains is 1");
        assertSame(desert, LegacyBiomeIds1165.registryById(registry, 2));
        int mod = LegacyBiomeIds1165.registryGetId(registry, hill);
        assertTrue(mod >= 174, "a mod biome's number follows 1.16's: " + mod);
        assertSame(hill, LegacyBiomeIds1165.registryById(registry, mod));
        assertEquals(mod, LegacyBiomeIds1165.id(modKey.location()), "the numbering the layer's 1.16 layers read");
    }

    /** 1.17.1's biome layers read the biome of a number from {@code Biomes.TO_NAME}, where a mod puts its own (Biomes O' Plenty's biome source). */
    @Test
    void aModPutsItsBiomesIntoTheNumberTable() {
        var table = org.kylebeep.legacyconnector.v1_16_5.world.DataBiomes1165.TO_NAME;
        ResourceKey<Biome> own = ResourceKey.create(Registries.BIOME, ResourceLocation.fromNamespaceAndPath("lc_test", "own_number"));
        int free = 4711;
        assertEquals(null, LegacyBiomeIds1165.key(free));
        table.put(free, own);
        try {
            assertSame(own, LegacyBiomeIds1165.key(free));
            assertEquals(Biomes.DESERT, LegacyBiomeIds1165.key(2));
            int numbered = LegacyBiomeIds1165.id(ResourceLocation.fromNamespaceAndPath("lc_test", "numbered"));
            assertEquals("numbered", LegacyBiomeIds1165.key(numbered).location().getPath());
        } finally {
            table.remove(free);
        }
    }

    @Test
    void otherMapsAnswerAsTheyDo() {
        net.minecraft.core.IdMapper<String> mapper = new net.minecraft.core.IdMapper<>();
        mapper.addMapping("a", 7);
        assertEquals(7, LegacyBiomeIds1165.registryGetId(mapper, "a"));
        assertEquals("a", LegacyBiomeIds1165.registryById(mapper, 7));
        MappedRegistry<String> other = new MappedRegistry<>(ResourceKey.createRegistryKey(ResourceLocation.fromNamespaceAndPath("lc_test", "strings")),
                com.mojang.serialization.Lifecycle.stable());
        Registry.register(other, ResourceLocation.fromNamespaceAndPath("lc_test", "x"), "x");
        assertEquals(0, LegacyBiomeIds1165.registryGetId(other, "x"));
    }
}
