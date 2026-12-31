package org.kylebeep.legacyconnector.v1_16_5.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.Holder;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeGenerationSettings;
import net.minecraft.world.level.biome.BiomeSpecialEffects;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_16_5.migrate.ConfiguredSurfaceBuilder1165;
import org.kylebeep.legacyconnector.v1_16_5.migrate.SurfaceBuilder1165;
import org.kylebeep.legacyconnector.v1_18_2.world.BiomeCategory1182;
import org.kylebeep.legacyconnector.v1_19_2.migrate.Worldgen1192;

/** What a biome file of 1.16 to 1.18.2 said about category, height and surface is what the biome answers; before, the first came from tags, the others from the name. */
class BiomeFileValues1165Test {
    private static Object before;

    private static Field files() throws ReflectiveOperationException {
        Field f = BiomeFiles1165.class.getDeclaredField("files");
        f.setAccessible(true);
        return f;
    }

    @BeforeAll
    static void boot() throws Exception {
        GameForTests.boot();
        Map<String, BiomeFiles1165.Entry> read = new ConcurrentHashMap<>();
        BiomeFiles1165.read(List.of("filetest:high_plains\tmushroom\t1.5\t0.75\t\"filetest:from_code\"",
                "filetest:inline\tnether\t0.1\t0.2\t{\"type\":\"default\",\"config\":{\"top_material\":{\"Name\":\"minecraft:sand\"},"
                        + "\"under_material\":{\"Name\":\"minecraft:sandstone\"},\"underwater_material\":{\"Name\":\"minecraft:gravel\"}}}",
                "filetest:vanilla_named\tforest\t0.1\t0.2\t\"minecraft:mycelium\"",
                "filetest:of1182\tswamp\t\t\t", "damaged"), read);
        before = files().get(null);
        files().set(null, read);
    }

    @AfterAll
    static void back() throws Exception {
        files().set(null, before);
    }

    private static Biome biome(BiomeGenerationSettings settings) {
        return BiomeMembers1165.newBiome(Worldgen1192.climateSettings(Biome.Precipitation.RAIN, 0.8F, Biome.TemperatureModifier.NONE, 0.4F),
                BiomeCategory1182.PLAINS, -1.0F, 0.1F, new BiomeSpecialEffects.Builder().fogColor(1).waterColor(2).waterFogColor(3).skyColor(4).build(),
                settings, MobSpawnSettings.EMPTY);
    }

    private static Biome placeholder() {
        var generation = Worldgen1192.newGenerationBuilder();
        ConfiguredSurfaceBuilder1165.surfaceBuilder(generation, ConfiguredSurfaceBuilder1165.named("NOPE"));
        return biome(Worldgen1192.build(generation));
    }

    @Test
    void theCategoryIsTheFiles() {
        MappedRegistry<Biome> biomes = new MappedRegistry<>(Registries.BIOME, com.mojang.serialization.Lifecycle.stable());
        for (var e : Map.of("high_plains", BiomeCategory1182.MUSHROOM, "of1182", BiomeCategory1182.SWAMP).entrySet()) {
            var key = ResourceKey.create(Registries.BIOME, ResourceLocation.fromNamespaceAndPath("filetest", e.getKey()));
            Holder<Biome> holder = Registry.registerForHolder(biomes, key, biome(BiomeGenerationSettings.EMPTY));
            assertEquals(e.getValue(), BiomeCategory1182.of(holder), e.getKey());
        }
    }

    @Test
    void theHeightIsTheFiles() {
        assertEquals(1.5F, BiomeTerrain1165.depth("filetest:high_plains"));
        assertEquals(0.75F, BiomeTerrain1165.scale("filetest:high_plains"));
        assertNull(BiomeTerrain1165.recorded("filetest:high_plains"), "the terrain keeps the values the loader wrote into it");
        assertEquals(BiomeTerrain1165.infer("filetest:of1182")[0], BiomeTerrain1165.depth("filetest:of1182"), "1.18 had none");
    }

    @Test
    void theSurfaceIsTheFiles() {
        assertNull(BiomeTerrain1165.surface("filetest:high_plains"), "not registered yet: asked again");
        assertFalse(BiomeTerrain1165.surface("filetest:of1182") instanceof ConfiguredSurfaceBuilder1165);
        ConfiguredSurfaceBuilder1165 own = new ConfiguredSurfaceBuilder1165(SurfaceBuilder1165.DEFAULT, SurfaceBuilder1165.CONFIG_PODZOL);
        Registry.register(Registries1165.configuredSurfaceBuilders(), ResourceLocation.parse("filetest:from_code"), own);
        assertSame(own, BiomeTerrain1165.surface("filetest:high_plains"));
        ConfiguredSurfaceBuilder1165 inline = (ConfiguredSurfaceBuilder1165) BiomeTerrain1165.surface("filetest:inline");
        assertSame(SurfaceBuilder1165.DEFAULT, inline.surfaceBuilder);
        assertEquals(Blocks.SAND.defaultBlockState(), inline.config.getTopMaterial());
        assertSame(ConfiguredSurfaceBuilder1165.named("MYCELIUM"), BiomeTerrain1165.surface("filetest:vanilla_named"));
        assertTrue(BiomeTerrain1165.surfaceIds().containsAll(List.of("filetest:high_plains", "filetest:inline", "filetest:vanilla_named")));
        assertFalse(BiomeTerrain1165.surfaceIds().contains("filetest:of1182"));
    }

    /** Mods with biome files register a placeholder of the same id in code; the file is the biome. What a mod sets later stands over both. */
    @Test
    void aFileStandsOverAPlaceholderAndALaterChangeOverTheFile() {
        ResourceLocation id = ResourceLocation.parse("filetest:inline");
        BiomeTerrain1165.named(id, placeholder());
        assertEquals(BiomeCategory1182.NETHER, BiomeTerrain1165.categoryOf(id));
        assertEquals(0.1F, BiomeTerrain1165.depth(id.toString()));
        assertEquals(Blocks.SAND.defaultBlockState(), ((ConfiguredSurfaceBuilder1165) BiomeTerrain1165.surface(id.toString())).config.getTopMaterial());
        ResourceLocation late = ResourceLocation.parse("filetest:vanilla_named");
        BiomeTerrain1165.setTerrain(late.toString(), 0.9F, Float.NaN);
        assertEquals(0.9F, BiomeTerrain1165.depth(late.toString()));
        assertEquals(0.2F, BiomeTerrain1165.scale(late.toString()));
    }
}
