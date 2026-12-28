package org.kylebeep.legacyconnector.v1_16_5.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.Random;
import net.minecraft.core.BlockPos;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeGenerationSettings;
import net.minecraft.world.level.biome.BiomeSpecialEffects;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.v1_16_5.migrate.ConfiguredSurfaceBuilder1165;
import org.kylebeep.legacyconnector.v1_16_5.migrate.SurfaceBuilder1165;
import org.kylebeep.legacyconnector.v1_18_2.world.BiomeCategory1182;
import org.kylebeep.legacyconnector.v1_19_2.migrate.BuiltinRegistries1192;
import org.kylebeep.legacyconnector.v1_19_2.migrate.Worldgen1192;

/** 1.16 biomes' own surface in 1.21.1's overworld: the builder reaches the biome's id, and lays a column whose caves are already there. */
class LegacySurface1165Test {
    private static BlockState STONE;
    private static BlockState WATER;

    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.DEDICATED_SERVER);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        // not in the constants: a run of this class alone has no registries before this
        STONE = Blocks.STONE.defaultBlockState();
        WATER = Blocks.WATER.defaultBlockState();
    }

    /** Forge 36's {@code event.getRegistry().register(biome)}: the event's registry is the stand-in, written without BuiltinRegistries.register. */
    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void aBiomeRegisteredInItsRegistryEventKeepsItsSurfaceDepthAndCategory() {
        var generation = Worldgen1192.newGenerationBuilder();
        ConfiguredSurfaceBuilder1165 surface = new ConfiguredSurfaceBuilder1165(SurfaceBuilder1165.DEFAULT, SurfaceBuilder1165.CONFIG_PODZOL);
        ConfiguredSurfaceBuilder1165.surfaceBuilder(generation, surface);
        BiomeGenerationSettings settings = Worldgen1192.build(generation);
        Biome biome = BiomeMembers1165.newBiome(Worldgen1192.climateSettings(Biome.Precipitation.RAIN, 0.8F, Biome.TemperatureModifier.NONE, 0.4F),
                BiomeCategory1182.PLAINS, 1.25F, 0.3F, new BiomeSpecialEffects.Builder().fogColor(1).waterColor(2).waterFogColor(3).skyColor(4).build(),
                settings, MobSpawnSettings.EMPTY);
        Identifier id = Identifier.fromNamespaceAndPath("surfacetest", "event_biome");
        Registry standIn = BuiltinRegistries1192.registry("BIOME");
        new legacyconnector.v1_20_1.net.minecraftforge.registries.ForgeRegistryWrapper(standIn).register(id, biome);
        assertSame(surface, BiomeTerrain1165.surface(id.toString()));
        assertEquals(1.25F, BiomeTerrain1165.depth(id.toString()));
        assertEquals(0.3F, BiomeTerrain1165.scale(id.toString()));
        assertTrue(OverworldSurface1165.namespaces().contains("surfacetest"), "TerraBlender asks a biome's rule by its namespace");
    }

    private static ProtoChunk chunk() {
        MappedRegistry<Biome> biomes = new MappedRegistry<>(Registries.BIOME, com.mojang.serialization.Lifecycle.stable());
        Registry.register(biomes, Biomes.PLAINS, plains());
        ProtoChunk chunk = new ProtoChunk(new ChunkPos(0, 0), UpgradeData.EMPTY, LevelHeightAccessor.create(-64, 384), biomes, null);
        for (int y = -64; y <= 80; y++) chunk.setBlockState(new BlockPos(3, y, 5), STONE, false ? 64 : 0);
        for (int y = 20; y <= 26; y++) chunk.setBlockState(new BlockPos(3, y, 5), Blocks.AIR.defaultBlockState(), false ? 64 : 0);
        for (int y = -40; y <= -35; y++) chunk.setBlockState(new BlockPos(3, y, 5), Blocks.LAVA.defaultBlockState(), false ? 64 : 0);
        return chunk;
    }

    private static Biome plains() {
        return net.minecraft.data.registries.VanillaRegistries.createLookup().lookupOrThrow(Registries.BIOME).getOrThrow(Biomes.PLAINS).value();
    }

    private static Block at(ProtoChunk chunk, int y) {
        return chunk.getBlockState(new BlockPos(3, y, 5)).getBlock();
    }

    private static void lay(ProtoChunk chunk) {
        SurfaceBuilder1165.DEFAULT.apply(new Random(1), chunk, plains(), 3, 5, 81, 0.0D, STONE, WATER, 63, 1L, SurfaceBuilder1165.CONFIG_GRASS);
    }

    @Test
    void aBuilderLaysTheGroundAndLeavesTheCavesAsTheyWere() {
        ProtoChunk bare = chunk();
        lay(bare);
        assertEquals(Blocks.GRAVEL, at(bare, 19), "what the builder does to a cave floor when it sees the cave");

        ProtoChunk chunk = chunk();
        LegacySurfaceRule1165.Caves caves = new LegacySurfaceRule1165.Caves(384);
        caves.fill(chunk, 3, 5, 72, STONE);
        assertEquals(Blocks.STONE, at(chunk, 23));
        lay(chunk);
        caves.restore(chunk, 3, 5);
        assertEquals(Blocks.GRASS_BLOCK, at(chunk, 80));
        assertEquals(Blocks.DIRT, at(chunk, 79));
        for (int y = -64; y <= 70; y++) {
            Block want = y >= 20 && y <= 26 ? Blocks.AIR : y >= -40 && y <= -35 ? Blocks.LAVA : Blocks.STONE;
            assertEquals(want, at(chunk, y), "y " + y);
        }
    }

    /** 1.16 put bedrock down after the surface: a roof under a top layer of the biome is bedrock all the same. */
    @Test
    void bedrockGoesOverWhatTheBuilderLaid() {
        ProtoChunk chunk = chunk();
        lay(chunk);
        assertEquals(Blocks.GRASS_BLOCK, at(chunk, 80));
        int[] layers = new int[5];
        for (int run = 0; run < 200; run++) {
            for (int y = 76; y <= 80; y++) chunk.setBlockState(new BlockPos(3, y, 5), STONE, false ? 64 : 0);
            new LegacySurfaceRule1165.Bedrock(java.util.Optional.of(-64), java.util.Optional.of(80)).place(chunk, 3, 5, new Random(run));
            assertEquals(Blocks.BEDROCK, at(chunk, 80));
            assertEquals(Blocks.BEDROCK, at(chunk, -64));
            for (int i = 0; i < 5; i++) if (at(chunk, 80 - i) == Blocks.BEDROCK) layers[i]++;
        }
        assertEquals(200, layers[0]);
        for (int i = 1; i < 5; i++) assertEquals(200 * (5 - i) / 5, layers[i], 30, "layer " + i);
        assertEquals(Blocks.STONE, at(chunk, 75));
    }

    /** A cave open to the surface zone stays the builder's to see: only what lies under the given height is taken out. */
    @Test
    void onlyCavesUnderTheSurfaceAreTakenOut() {
        ProtoChunk chunk = chunk();
        LegacySurfaceRule1165.Caves caves = new LegacySurfaceRule1165.Caves(384);
        caves.fill(chunk, 3, 5, 10, STONE);
        assertEquals(Blocks.AIR, at(chunk, 23));
        assertEquals(Blocks.STONE, at(chunk, -38));
        caves.restore(chunk, 3, 5);
        assertEquals(Blocks.LAVA, at(chunk, -38));
    }

    @Test
    void aColumnAnotherBiomesRulesLaidIsNotLaidAgain() {
        ProtoChunk chunk = chunk();
        assertTrue(LegacySurfaceRule1165.bareAbove(chunk, 3, 80, 5, 81));
        chunk.setBlockState(new BlockPos(3, 81, 5), WATER, false ? 64 : 0);
        assertTrue(LegacySurfaceRule1165.bareAbove(chunk, 3, 80, 5, 82), "a sea floor");
        chunk.setBlockState(new BlockPos(3, 80, 5), Blocks.GRASS_BLOCK.defaultBlockState(), false ? 64 : 0);
        assertFalse(LegacySurfaceRule1165.bareAbove(chunk, 3, 79, 5, 82));
    }

    @Test
    void theRuleOfA116DimensionReadsAsBefore() {
        var json = com.google.gson.JsonParser.parseString("{\"default_block\":{\"Name\":\"minecraft:stone\"},\"default_fluid\":{\"Name\":\"minecraft:water\"},\"sea_level\":63}");
        LegacySurfaceRule1165 rule = LegacySurfaceRule1165.CODEC.codec().parse(com.mojang.serialization.JsonOps.INSTANCE, json).getOrThrow();
        assertFalse(rule.overworld(), "its caves are carved after the surface, and it has no deepslate");
        assertTrue(OverworldSurface1165.builders().overworld());
    }
}
