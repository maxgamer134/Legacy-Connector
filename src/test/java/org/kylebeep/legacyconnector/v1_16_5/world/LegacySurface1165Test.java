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
import net.minecraft.resources.ResourceLocation;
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
import org.kylebeep.legacyconnector.v1_16_5.migrate.SurfaceBuilderConfig1165;
import org.kylebeep.legacyconnector.v1_16_5.migrate.SurfaceBuilderConfiguration1165;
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
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath("surfacetest", "event_biome");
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
        for (int y = -64; y <= 80; y++) chunk.setBlockState(new BlockPos(3, y, 5), STONE, false);
        for (int y = 20; y <= 26; y++) chunk.setBlockState(new BlockPos(3, y, 5), Blocks.AIR.defaultBlockState(), false);
        for (int y = -40; y <= -35; y++) chunk.setBlockState(new BlockPos(3, y, 5), Blocks.LAVA.defaultBlockState(), false);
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

    /** A nether-like column: rock from y 0 to 199 with a gap of four blocks above every floor, a floor each 20 blocks. */
    private static ProtoChunk floors() {
        ProtoChunk chunk = chunk();
        BlockState rock = Blocks.NETHERRACK.defaultBlockState();
        for (int y = 0; y < 200; y++) chunk.setBlockState(new BlockPos(3, y, 5), y % 20 < 16 ? rock : Blocks.AIR.defaultBlockState(), false);
        return chunk;
    }

    private static void layBadlands(SurfaceBuilder1165 builder, ProtoChunk chunk, double noise) {
        builder.initNoise(790L);
        builder.apply(new Random(1), chunk, plains(), 3, 5, 200, noise, Blocks.NETHERRACK.defaultBlockState(), Blocks.LAVA.defaultBlockState(), 125, 790L,
                SurfaceBuilder1165.CONFIG_BADLANDS);
    }

    /** 1.16's badlands builder counted the blocks it met and stopped at 15: the rock below the first floors stays, and a nether cave can dig it. */
    @Test
    void theBadlandsCoverFifteenBlocksOfAColumn() {
        for (SurfaceBuilder1165 builder : List.of(SurfaceBuilder1165.BADLANDS, SurfaceBuilder1165.WOODED_BADLANDS)) {
            ProtoChunk chunk = floors();
            layBadlands(builder, chunk, 0.0D);
            int laid = 0, lowest = 999;
            for (int y = 0; y < 200; y++) {
                if (y % 20 >= 16 || at(chunk, y) == Blocks.NETHERRACK) continue;
                laid++;
                lowest = Math.min(lowest, y);
            }
            assertEquals(15, laid, builder.toString());
            assertEquals(181, lowest, builder.toString());
            assertEquals(Blocks.NETHERRACK, at(chunk, 175), "the next floor is bare rock: " + builder);
        }
    }

    /** The eroded ones go on down the column: a floor below the sea level gets the plain thickness, one above it also its height over the sea. */
    @Test
    void theErodedBadlandsCoverEveryFloor() {
        ProtoChunk chunk = floors();
        layBadlands(SurfaceBuilder1165.ERODED_BADLANDS, chunk, 0.0D);
        for (int top = 195; top > 0; top -= 20) {
            int laid = 0;
            for (int y = top; y > top - 16; y--) if (at(chunk, y) != Blocks.NETHERRACK) laid++;
            assertEquals(top >= 155 ? 16 : top == 135 ? 14 : 4, laid, "floor " + top);
            if (top < 124) assertEquals(Blocks.DIRT, at(chunk, top), "the under block of the biome itself, here the plains, on floor " + top);
        }
    }

    /** Its pillars (bytecode of 1.16.5): the air up to a height from two noises becomes rock first, and the ground is laid on top of that. */
    @Test
    void theErodedBadlandsRaisePillars() {
        var pillars = new org.kylebeep.legacyconnector.v1_16_5.migrate.BadlandsSurfaceBuilder1165(null) {
            double top(int x, int z, double noise) {
                double d = Math.min(Math.abs(noise), pillarNoise.getValue(x * 0.25D, z * 0.25D, false) * 15.0D);
                return d <= 0.0D ? 0.0D : 64.0D + Math.min(d * d * 2.5D, 14.0D + Math.ceil(50.0D * Math.abs(pillarRoofNoise.getValue(x / 512.0D, z / 512.0D, false))));
            }
        };
        pillars.initNoise(790L);
        SurfaceBuilder1165.ERODED_BADLANDS.initNoise(790L);
        Biome plains = plains();
        int raised = 0, flat = 0;
        for (int x = 0; x < 160; x += 32) for (int z = 0; z < 160; z += 32) {
            ProtoChunk chunk = chunk();
            for (int y = 61; y <= 80; y++) chunk.setBlockState(new BlockPos(3, y, 5), Blocks.AIR.defaultBlockState(), false);
            SurfaceBuilder1165.ERODED_BADLANDS.apply(new Random(1), chunk, plains, x + 3, z + 5, 61, 6.0D, STONE, WATER, 63, 790L, SurfaceBuilder1165.CONFIG_BADLANDS);
            int top = (int) pillars.top(x + 3, z + 5, 6.0D);
            if (top == 0) {
                flat++;
                assertEquals(Blocks.AIR, at(chunk, 61));
                assertEquals(Blocks.AIR, at(chunk, 23), "a cave stays");
                continue;
            }
            raised++;
            for (int y = 61; y < top; y++) assertTrue(at(chunk, y) != Blocks.AIR, "a hole in the pillar at " + y);
            assertEquals(Blocks.AIR, at(chunk, top));
            assertEquals(STONE.getBlock(), at(chunk, 23), "the air below it is filled too");
            assertEquals(Blocks.LAVA, at(chunk, -38));
        }
        assertTrue(raised > 3 && flat > 3, raised + " raised, " + flat + " flat");
    }

    /** The wooded ones carry grass or coarse dirt high up (over 86 and twice the thickness), the plain ones terracotta. */
    @Test
    void highWoodedBadlandsHaveSoilOnTop() {
        ProtoChunk coarse = floors();
        layBadlands(SurfaceBuilder1165.WOODED_BADLANDS, coarse, 0.0D);
        assertEquals(Blocks.COARSE_DIRT, at(coarse, 195));
        ProtoChunk grass = floors();
        layBadlands(SurfaceBuilder1165.WOODED_BADLANDS, grass, 3.0D);
        assertEquals(Blocks.GRASS_BLOCK, at(grass, 195));
        assertTrue(at(grass, 194).getDescriptionId().endsWith("terracotta"), () -> at(grass, 194).toString());
        ProtoChunk plain = floors();
        layBadlands(SurfaceBuilder1165.BADLANDS, plain, 3.0D);
        assertEquals(Blocks.ORANGE_TERRACOTTA, at(plain, 195));
    }

    /** As javac wrote a 1.16 mod's {@code class Mine extends DefaultSurfaceBuilder}: the general form hands over to its own, which calls {@code super.apply}. */
    private static final class SandInstead extends SurfaceBuilder1165 {
        SandInstead() {
            super(com.mojang.serialization.Codec.unit(SurfaceBuilder1165.CONFIG_GRASS));
        }

        @Override
        public void apply(Random random, net.minecraft.world.level.chunk.ChunkAccess chunk, Biome biome, int x, int z, int height, double noise, BlockState stone,
                BlockState water, int sea, long seed, SurfaceBuilderConfiguration1165 config) {
            apply(random, chunk, biome, x, z, height, noise, stone, water, sea, seed, (SurfaceBuilderConfig1165) config);
        }

        @Override
        public void apply(Random random, net.minecraft.world.level.chunk.ChunkAccess chunk, Biome biome, int x, int z, int height, double noise, BlockState stone,
                BlockState water, int sea, long seed, SurfaceBuilderConfig1165 config) {
            super.apply(random, chunk, biome, x, z, height, noise, stone, water, sea, seed, SurfaceBuilder1165.CONFIG_FULL_SAND);
        }
    }

    @Test
    void aModsBuilderThatExtendsTheDefaultOneLaysItsGround() {
        ProtoChunk chunk = chunk();
        SurfaceBuilderConfiguration1165 grass = SurfaceBuilder1165.CONFIG_GRASS;
        new SandInstead().apply(new Random(1), chunk, plains(), 3, 5, 81, 0.0D, STONE, WATER, 63, 1L, grass);
        assertEquals(Blocks.SAND, at(chunk, 80));
    }

    /** The same class as javac wrote it for 1.17, whose {@code apply} has the lowest surface level before the seed. */
    private static final class Sand117 extends SurfaceBuilder1165 {
        Sand117() {
            super(com.mojang.serialization.Codec.unit(SurfaceBuilder1165.CONFIG_GRASS));
        }

        @Override
        public void apply(Random random, net.minecraft.world.level.chunk.ChunkAccess chunk, Biome biome, int x, int z, int height, double noise, BlockState stone,
                BlockState water, int sea, int min, long seed, SurfaceBuilderConfiguration1165 config) {
            apply(random, chunk, biome, x, z, height, noise, stone, water, sea, min, seed, (SurfaceBuilderConfig1165) config);
        }

        @Override
        public void apply(Random random, net.minecraft.world.level.chunk.ChunkAccess chunk, Biome biome, int x, int z, int height, double noise, BlockState stone,
                BlockState water, int sea, int min, long seed, SurfaceBuilderConfig1165 config) {
            assertEquals(0, min);
            super.apply(random, chunk, biome, x, z, height, noise, stone, water, sea, min, seed, SurfaceBuilder1165.CONFIG_FULL_SAND);
        }
    }

    @Test
    void a117BuilderLaysItsGroundAndAnOlderOneIsStillAsked() {
        for (SurfaceBuilder1165 builder : new SurfaceBuilder1165[] {new Sand117(), new SandInstead()}) {
            ProtoChunk chunk = chunk();
            builder.configured(SurfaceBuilder1165.CONFIG_GRASS).apply(new Random(1), chunk, plains(), 3, 5, 81, 0.0D, STONE, WATER, 63, 1L);
            assertEquals(Blocks.SAND, at(chunk, 80), builder.getClass().getSimpleName());
        }
        // a 1.17 builder that hands over to one of the game's own
        ProtoChunk chunk = chunk();
        SurfaceBuilderConfiguration1165 grass = SurfaceBuilder1165.CONFIG_GRASS;
        SurfaceBuilder1165.DEFAULT.apply(new Random(1), chunk, plains(), 3, 5, 81, 0.0D, STONE, WATER, 63, 0, 1L, grass);
        assertEquals(Blocks.GRASS_BLOCK, at(chunk, 80));
    }

    /** 1.16 put bedrock down after the surface: a roof under a top layer of the biome is bedrock all the same. */
    @Test
    void bedrockGoesOverWhatTheBuilderLaid() {
        ProtoChunk chunk = chunk();
        lay(chunk);
        assertEquals(Blocks.GRASS_BLOCK, at(chunk, 80));
        int[] layers = new int[5];
        for (int run = 0; run < 200; run++) {
            for (int y = 76; y <= 80; y++) chunk.setBlockState(new BlockPos(3, y, 5), STONE, false);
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
        chunk.setBlockState(new BlockPos(3, 81, 5), WATER, false);
        assertTrue(LegacySurfaceRule1165.bareAbove(chunk, 3, 80, 5, 82), "a sea floor");
        chunk.setBlockState(new BlockPos(3, 80, 5), Blocks.GRASS_BLOCK.defaultBlockState(), false);
        assertFalse(LegacySurfaceRule1165.bareAbove(chunk, 3, 79, 5, 82));
    }

    /** 1.16's settings: the nether netherrack, lava, sea level 32, Perlin noise, bedrock at floor and roof; the end end stone, no sea, simplex noise. */
    @Test
    void theNetherAndTheEndHaveTheirOwnGround() {
        var settings = net.minecraft.data.registries.VanillaRegistries.createLookup().lookupOrThrow(Registries.NOISE_SETTINGS);
        LegacySurfaceRule1165 nether = OverworldSurface1165.buildersOf(
                settings.getOrThrow(net.minecraft.world.level.levelgen.NoiseGeneratorSettings.NETHER).value(), true);
        assertEquals(Blocks.NETHERRACK, nether.defaultBlock().getBlock());
        assertEquals(Blocks.LAVA, nether.defaultFluid().getBlock());
        assertEquals(32, nether.seaLevel());
        assertFalse(nether.simplexSurfaceNoise());
        assertFalse(nether.overworld());
        assertEquals(new LegacySurfaceRule1165.Bedrock(java.util.Optional.of(0), java.util.Optional.of(127)), nether.bedrock().orElseThrow());
        LegacySurfaceRule1165 end = OverworldSurface1165.buildersOf(
                settings.getOrThrow(net.minecraft.world.level.levelgen.NoiseGeneratorSettings.END).value(), false);
        assertEquals(Blocks.END_STONE, end.defaultBlock().getBlock());
        assertTrue(end.defaultFluid().isAir());
        assertEquals(0, end.seaLevel());
        assertTrue(end.simplexSurfaceNoise());
        assertTrue(end.bedrock().isEmpty());
    }

    /** BYG's nether and end: the mod's generator is made from the world seed, after the surfaces are bound, on the game's settings. */
    @Test
    void aNetherAModMadeInCodeIsFoundByTheGamesSettings() {
        var settings = net.minecraft.data.registries.VanillaRegistries.createLookup().lookupOrThrow(Registries.NOISE_SETTINGS);
        var nether = net.minecraft.world.level.levelgen.NoiseGeneratorSettings.NETHER;
        var inCode = new org.kylebeep.legacyconnector.core.worldgen.CodeDimensionGenerator("1.16.5", ResourceLocation.withDefaultNamespace("the_nether"));
        assertSame(settings.getOrThrow(nether).value(), OverworldSurface1165.settingsOf(inCode, settings, nether));
        var flat = new net.minecraft.world.level.levelgen.FlatLevelSource(new net.minecraft.world.level.levelgen.flat.FlatLevelGeneratorSettings(
                java.util.Optional.empty(), net.minecraft.core.Holder.direct(plains()), List.of()));
        org.junit.jupiter.api.Assertions.assertNull(OverworldSurface1165.settingsOf(flat, settings, nether));
    }

    @Test
    void theGroundOfAGameBiomeIsNotAlwaysGrass() {
        assertEquals(Blocks.END_STONE, BiomeTerrain1165.surfaceOfId("minecraft:end_highlands").config().getTopMaterial().getBlock());
        assertEquals(Blocks.WARPED_NYLIUM, BiomeTerrain1165.surfaceOfId("minecraft:warped_forest").config().getTopMaterial().getBlock());
        assertEquals(Blocks.GRASS_BLOCK, BiomeTerrain1165.surfaceOfId("minecraft:plains").config().getTopMaterial().getBlock());
    }

    @Test
    void theRuleOfA116DimensionReadsAsBefore() {
        var json = com.google.gson.JsonParser.parseString("{\"default_block\":{\"Name\":\"minecraft:stone\"},\"default_fluid\":{\"Name\":\"minecraft:water\"},\"sea_level\":63}");
        LegacySurfaceRule1165 rule = LegacySurfaceRule1165.CODEC.codec().parse(com.mojang.serialization.JsonOps.INSTANCE, json).getOrThrow();
        assertFalse(rule.overworld(), "its caves are carved after the surface, and it has no deepslate");
        assertTrue(OverworldSurface1165.builders().overworld());
    }
}
