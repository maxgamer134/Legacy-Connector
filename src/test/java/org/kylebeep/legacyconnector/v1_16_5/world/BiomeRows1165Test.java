package org.kylebeep.legacyconnector.v1_16_5.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.serialization.JsonOps;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.v1_16_5.migrate.BadlandsSurfaceBuilder1165;
import org.kylebeep.legacyconnector.v1_16_5.migrate.ConfiguredSurfaceBuilder1165;
import org.kylebeep.legacyconnector.v1_16_5.migrate.SurfaceBuilder1165;
import org.kylebeep.legacyconnector.v1_18_2.world.BiomeCategory1182;

/** Helpers behind the 1.16 biome and spawning rows of round 10 (BiomeMembers1165, Spawners1165, ClimateParameters1165, BadlandsSurfaceBuilder1165). */
class BiomeRows1165Test {
    @BeforeAll
    static void bootstrap() {
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test
    void climateParametersKeep116sFitnessAndCodec() {
        ClimateParameters1165 a = new ClimateParameters1165(0.0F, 0.5F, 0.0F, 0.0F, 0.0F);
        ClimateParameters1165 b = new ClimateParameters1165(1.0F, 0.5F, 0.0F, 0.0F, 0.5F);
        assertEquals(1.25F, a.fitness(b), 1.0E-6F);
        var json = ClimateParameters1165.CODEC.encodeStart(JsonOps.INSTANCE, b).getOrThrow();
        assertEquals(b, ClimateParameters1165.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow());
        // 1.16 compared the four climate values only
        assertEquals(new ClimateParameters1165(0.0F, 0.5F, 0.0F, 0.0F, 0.9F), a);
    }

    @Test
    void skyColorIs116s() {
        // 1.16 plains (temperature 0.8) had sky colour 7907327
        assertEquals(7907327, BiomeMembers1165.calculateSkyColor(0.8F));
    }

    @Test
    void villagersDressForTheBiomeOfTheirName() {
        var biomes = net.minecraft.data.registries.VanillaRegistries.createLookup().lookupOrThrow(net.minecraft.core.registries.Registries.BIOME);
        java.util.function.Function<net.minecraft.resources.ResourceKey<Biome>, net.minecraft.core.Holder<Biome>> world = k -> biomes.get(k).orElse(null);
        var type = net.minecraft.world.entity.npc.VillagerType.PLAINS;
        assertSame(net.minecraft.world.entity.npc.VillagerType.DESERT,
                Biomes1165.villagerType(java.util.Optional.of(net.minecraft.world.level.biome.Biomes.DESERT), world));
        assertSame(net.minecraft.world.entity.npc.VillagerType.SNOW,
                Biomes1165.villagerType(java.util.Optional.of(net.minecraft.world.level.biome.Biomes.SNOWY_PLAINS), world));
        assertSame(type, Biomes1165.villagerType(java.util.Optional.empty(), world));
        // a biome this world does not have, and no world at all
        assertSame(type, Biomes1165.villagerType(java.util.Optional.of(net.minecraft.world.level.biome.Biomes.DESERT), k -> null));
    }

    @Test
    void aRenamedBiomeIsFoundByItsOldName() {
        var biome = net.minecraft.core.registries.Registries.BIOME;
        assertEquals(net.minecraft.world.level.biome.Biomes.SNOWY_PLAINS, Biomes1165.currentKey(net.minecraft.resources.ResourceKey.create(biome,
                net.minecraft.resources.ResourceLocation.parse("minecraft:snowy_tundra"))));
        for (String kept : List.of("minecraft:desert", "mod:snowy_tundra")) {
            var key = net.minecraft.resources.ResourceKey.create(biome, net.minecraft.resources.ResourceLocation.parse(kept));
            assertEquals(key, Biomes1165.currentKey(key));
        }
    }

    @Test
    void aProcessorRuleGivesItsBlockEntityTheTag() {
        net.minecraft.nbt.CompoundTag tag = new net.minecraft.nbt.CompoundTag();
        tag.putString("LootTable", "mod:chest");
        var random = net.minecraft.util.RandomSource.create(0);
        assertEquals(tag, Processors1165.tagModifier(java.util.Optional.of(tag)).apply(random, null));
        org.junit.jupiter.api.Assertions.assertNull(Processors1165.tagModifier(java.util.Optional.empty()).apply(random, null));
    }

    @Test
    void playerSpawnFlagFollowsTheBuilder() {
        MobSpawnSettings.Builder friendly = Biomes1165.setPlayerCanSpawn(new MobSpawnSettings.Builder());
        assertTrue(BiomeMembers1165.playerSpawnFriendly(BiomeMembers1165.buildSpawns(friendly)));
        assertFalse(BiomeMembers1165.playerSpawnFriendly(BiomeMembers1165.buildSpawns(new MobSpawnSettings.Builder())));
    }

    @Test
    void monstersAndBatsAre116sLists() {
        MobSpawnSettings.Builder builder = new MobSpawnSettings.Builder();
        BiomeMembers1165.monsters(builder, 95, 5, 100);
        BiomeMembers1165.ambientSpawns(builder);
        MobSpawnSettings settings = builder.build();
        assertEquals(1, settings.getMobs(net.minecraft.world.entity.MobCategory.AMBIENT).unwrap().size());
        assertTrue(settings.getMobs(net.minecraft.world.entity.MobCategory.MONSTER).unwrap().stream()
                .anyMatch(d -> d.type == net.minecraft.world.entity.EntityType.ZOMBIE && d.getWeight().asInt() == 95));
    }

    @Test
    void namedSurfacesUse116sBuildersAndConfigs() {
        assertSame(SurfaceBuilder1165.CONFIG_HELL, ConfiguredSurfaceBuilder1165.named("NETHER").config);
        assertSame(SurfaceBuilder1165.CONFIG_THEEND, ConfiguredSurfaceBuilder1165.named("END").config);
        assertSame(SurfaceBuilder1165.CONFIG_BADLANDS, ConfiguredSurfaceBuilder1165.named("WOODED_BADLANDS").config);
        assertSame(SurfaceBuilder1165.CONFIG_STONE, ConfiguredSurfaceBuilder1165.named("STONE").config);
        assertInstanceOf(BadlandsSurfaceBuilder1165.class, ConfiguredSurfaceBuilder1165.named("BADLANDS").surfaceBuilder);
        assertEquals(Blocks.SNOW_BLOCK, ConfiguredSurfaceBuilder1165.named("ICE_SPIKES").config.getTopMaterial().getBlock());
        assertEquals("STONE", BiomeTerrain1165.vanillaSurface("minecraft:stony_shore"));
        assertEquals("FULL_SAND", BiomeTerrain1165.vanillaSurface("minecraft:warm_ocean"));
        assertEquals("GRASS", BiomeTerrain1165.vanillaSurface("othermod:anything"));
    }

    @Test
    void surfaceCodecNamesVanillaSurfaces() {
        Supplier<ConfiguredSurfaceBuilder1165> desert = ConfiguredSurfaceBuilder1165.CODEC
                .parse(JsonOps.INSTANCE, new com.google.gson.JsonPrimitive("minecraft:desert")).getOrThrow();
        assertSame(SurfaceBuilder1165.CONFIG_DESERT, desert.get().config);
        assertNotNull(ConfiguredSurfaceBuilder1165.CODEC.encodeStart(JsonOps.INSTANCE, desert).getOrThrow());
    }

    @Test
    void badlandsBandsAreTerracotta() {
        BandProbe probe = new BandProbe();
        probe.initNoise(1234L);
        Set<Block> terracottas = Set.of(Blocks.TERRACOTTA, Blocks.ORANGE_TERRACOTTA, Blocks.YELLOW_TERRACOTTA, Blocks.BROWN_TERRACOTTA,
                Blocks.RED_TERRACOTTA, Blocks.WHITE_TERRACOTTA, Blocks.LIGHT_GRAY_TERRACOTTA);
        for (int y = -64; y < 128; y += 7) {
            BlockState band = probe.band(5, y, 9);
            assertTrue(terracottas.contains(band.getBlock()), () -> "band " + band);
        }
    }

    @Test
    void mountainsAreExtremeHillsFor1165() {
        Biome biome = org.kylebeep.legacyconnector.v1_17_1.world.Features1171.theVoidBiome();
        for (BiomeCategory1182 category : BiomeCategory1182.values()) {
            BiomeCategory1182 told = category == BiomeCategory1182.MOUNTAIN ? BiomeCategory1182.EXTREME_HILLS : category;
            BiomeCategory1182.set(biome, category);
            assertSame(told, BiomeMembers1165.categoryOf1165(biome));
            var event = new org.kylebeep.legacyconnector.v1_18_2.world.BiomeLoading1182(net.minecraft.resources.ResourceLocation.withDefaultNamespace("meadow"), category,
                    net.neoforged.neoforge.common.world.ModifiableBiomeInfo.BiomeInfo.Builder.copyOf(biome.modifiableBiomeInfo().getOriginalBiomeInfo()));
            assertSame(told, BiomeMembers1165.loadingCategory1165(event));
            assertSame(category, event.getCategory(), "a 1.18.2 mod at the same event");
        }
        BiomeCategory1182.set(biome, null);
    }

    @Test
    void biomeCategoryCanBeSetOnABiome() {
        Biome biome = org.kylebeep.legacyconnector.v1_17_1.world.Features1171.theVoidBiome();
        BiomeMembers1165.setBiomeCategory(biome, BiomeCategory1182.DESERT);
        assertSame(BiomeCategory1182.DESERT, BiomeMembers1165.biomeCategory(biome));
        assertSame(BiomeCategory1182.DESERT, BiomeCategory1182.of(biome), "the getter answers what the field was set to");
        BiomeMembers1165.setDepth(biome, 1.5F);
        assertEquals(1.5F, BiomeMembers1165.depth(biome), 0.0F);
    }

    /** A mod lists its biomes from the registry by the category it made them with (BYG: every End biome, its clearings and edges too). */
    @Test
    void aBiomeMadeWithTheConstructorHasItsCategory() {
        Biome like = org.kylebeep.legacyconnector.v1_17_1.world.Features1171.theVoidBiome();
        Biome biome = BiomeMembers1165.newBiome(like.getModifiedClimateSettings(), BiomeCategory1182.THEEND, 0.1F, 0.2F, like.getModifiedSpecialEffects(),
                like.getGenerationSettings(), like.getMobSettings());
        assertSame(BiomeCategory1182.THEEND, BiomeCategory1182.of(biome));
        assertSame(BiomeCategory1182.THEEND, BiomeMembers1165.biomeCategory(biome));
        var id = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("biomerows", "clearing");
        BiomeTerrain1165.named(id, biome);
        assertSame(BiomeCategory1182.THEEND, BiomeTerrain1165.categoryOf(id), "and so has the world's biome of that id");
    }

    /** Reads the protected band of a badlands builder. */
    private static final class BandProbe extends BadlandsSurfaceBuilder1165 {
        BandProbe() {
            super((com.mojang.serialization.Codec<?>) null);
        }

        BlockState band(int x, int y, int z) {
            return getBand(x, y, z);
        }
    }
}
