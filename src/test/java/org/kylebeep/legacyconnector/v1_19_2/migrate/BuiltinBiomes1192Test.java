package org.kylebeep.legacyconnector.v1_19_2.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import net.minecraft.SharedConstants;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeGenerationSettings;
import net.minecraft.world.level.biome.BiomeSpecialEffects;
import net.minecraft.world.level.biome.MobSpawnSettings;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.v1_16_5.world.BiomeTerrain1165;
import org.kylebeep.legacyconnector.v1_18_2.world.BiomeCategory1182;

/**
 * The built-in biome registry before a world exists holds the game's own biomes beside the mods', each with its category, as 1.16 to 1.18.2 did: a mod with
 * a biome source of its own lists what it places from it (all biomes of the Nether's category, all of the End's).
 */
class BuiltinBiomes1192Test {
    private static final ResourceLocation OWN = ResourceLocation.fromNamespaceAndPath("walktest", "ash_fields");

    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.DEDICATED_SERVER);
        if (net.neoforged.fml.loading.LoadingModList.get() == null) {
            net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        }
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        Biome.BiomeBuilder builder = new Biome.BiomeBuilder().hasPrecipitation(false).temperature(2).downfall(0)
                .specialEffects(new BiomeSpecialEffects.Builder().waterColor(1).waterFogColor(1).fogColor(1).skyColor(1).build())
                .mobSpawnSettings(MobSpawnSettings.EMPTY).generationSettings(BiomeGenerationSettings.EMPTY);
        BiomeTerrain1165.category(builder, BiomeCategory1182.NETHER);
        BuiltinRegistries1192.register(registry(), ResourceKey.create(Registries.BIOME, OWN), BiomeTerrain1165.build(builder));
    }

    @SuppressWarnings("unchecked")
    private static Registry<Biome> registry() {
        return (Registry<Biome>) BuiltinRegistries1192.registry("BIOME");
    }

    private static Set<String> of(BiomeCategory1182 category) {
        Set<String> out = new TreeSet<>();
        for (Biome biome : registry()) if (BiomeCategory1182.of(biome) == category) out.add(String.valueOf(registry().getKey(biome)));
        out.removeIf(id -> !id.startsWith("minecraft:") && !id.equals(OWN.toString())); // other tests of this JVM register biomes too
        return out;
    }

    @Test
    void theNethersBiomesAreVanillasAndTheMods() {
        assertEquals(Set.of("minecraft:basalt_deltas", "minecraft:crimson_forest", "minecraft:nether_wastes", "minecraft:soul_sand_valley",
                "minecraft:warped_forest", OWN.toString()), of(BiomeCategory1182.NETHER));
    }

    /** Biomes O' Plenty 1.17.1 asks before it files a vanilla biome in its climates; "no" for all of them broke its whole biome setup. */
    @Test
    void theGamesBiomesAreThereWhenAsked() {
        assertTrue(registry().containsKey(ResourceLocation.withDefaultNamespace("plains")));
        assertTrue(registry().containsKey(net.minecraft.world.level.biome.Biomes.NETHER_WASTES));
        assertTrue(registry().containsKey(OWN));
        assertFalse(registry().containsKey(ResourceLocation.withDefaultNamespace("no_such_biome")));
        assertFalse(registry().containsKey(ResourceLocation.fromNamespaceAndPath("walktest", "plains")));
        // the name it had up to 1.17.1, through the helper mods' calls go to
        assertTrue(org.kylebeep.legacyconnector.v1_16_5.world.BiomeNames1165.containsKey(registry(), ResourceLocation.withDefaultNamespace("snowy_tundra")));
    }

    @Test
    void theEndsBiomesAreVanillas() {
        assertEquals(Set.of("minecraft:the_end", "minecraft:end_highlands", "minecraft:end_midlands", "minecraft:end_barrens",
                "minecraft:small_end_islands"), of(BiomeCategory1182.THEEND));
    }

    @Test
    void onlyTheVoidHasNoCategory() {
        assertEquals(Set.of("minecraft:the_void"), of(BiomeCategory1182.NONE));
    }

    @Test
    void whatModsRegisteredIsStillCountedAlone() {
        Set<ResourceLocation> own = BuiltinRegistries1192.registeredIds(Registries.BIOME);
        assertTrue(own.contains(OWN));
        assertFalse(own.contains(ResourceLocation.withDefaultNamespace("plains")));
    }

    @Test
    void forgesRegistryListsThemToo() {
        var biomes = legacyconnector.v1_20_1.net.minecraftforge.registries.ForgeRegistries.BIOMES;
        assertTrue(biomes.getKeys().contains(ResourceLocation.withDefaultNamespace("nether_wastes")));
        assertTrue(biomes.getKeys().contains(OWN));
        int named = 0;
        for (Object biome : biomes.getValues()) if (((legacyconnector.v1_20_1.net.minecraftforge.registries.IForgeRegistry) biomes).getKey(biome) != null) named++;
        assertEquals(registry().size(), named);
        assertEquals(registry().size(), biomes.getEntries().size());
    }

    @Test
    void forgeQueriesAgreeWithThePreWorldBiomeListing() {
        var biomes = legacyconnector.v1_20_1.net.minecraftforge.registries.ForgeRegistries.BIOMES;
        assertFalse(biomes.isEmpty());
        for (ResourceLocation id : List.of(ResourceLocation.withDefaultNamespace("nether_wastes"), OWN)) {
            var entry = biomes.getEntries().stream().filter(e -> e.getKey().location().equals(id)).findFirst().orElseThrow();
            assertTrue(biomes.containsValue(entry.getValue()), id.toString());
        }
        assertFalse(biomes.containsValue(null));
    }
}
