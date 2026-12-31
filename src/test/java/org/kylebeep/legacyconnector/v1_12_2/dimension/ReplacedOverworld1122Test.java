package org.kylebeep.legacyconnector.v1_12_2.dimension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.DimensionType;
import legacyconnector.v1_12_2.net.minecraft.world.WorldProvider;
import legacyconnector.v1_12_2.net.minecraft.world.WorldProviderSurface;
import legacyconnector.v1_12_2.net.minecraft.world.WorldType;
import legacyconnector.v1_12_2.net.minecraft.world.gen.IChunkGenerator;
import legacyconnector.v1_12_2.net.minecraftforge.common.DimensionManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import testmod1122.Cavern1122;

/** 1.12.2 gave every provider the world type's biome provider; the land a mod's provider makes has no modern biomes to ask, and was all plains. */
class ReplacedOverworld1122Test {
    /** Makes its own land. */
    public static class Terrain extends WorldProviderSurface {
        @Override
        public IChunkGenerator createChunkGenerator() {
            return null;
        }
    }

    /** Changes the sky only. */
    public static class Sky extends WorldProviderSurface {
        @Override
        public float getCloudHeight() {
            return 200F;
        }
    }

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @AfterEach
    void theGamesAgain() {
        DimensionManager.unregisterDimension(0);
        DimensionManager.registerDimension(0, DimensionType.OVERWORLD);
    }

    private static void swap(String name, int id, Class<?> provider) {
        DimensionManager.unregisterDimension(0);
        DimensionManager.registerDimension(0, DimensionType.register(name, "_" + name, id, provider, false));
    }

    private static <P extends WorldProvider> P opened(P provider) {
        provider.setWorld(new Cavern1122(5L));
        return provider;
    }

    @Test
    void itsLandHasTheBiomesOfTheWorldType() {
        swap("lcownland", 7701, Terrain.class);
        var biomes = opened(new Terrain()).getBiomeProvider();
        assertFalse(biomes.mcc$asksItsWorld());
        var seen = new HashSet<Object>();
        for (int x = -20; x < 20; x++) for (int z = -20; z < 20; z++) seen.add(biomes.getBiome(new BlockPos(x * 256, 0, z * 256)));
        assertTrue(seen.size() > 5, "1.12.2's land of many biomes: " + seen.size());
    }

    /** What the level is built with when the world was made with that generator. */
    private static net.minecraft.world.level.chunk.ChunkGenerator hosted(net.minecraft.world.level.chunk.ChunkGenerator original) {
        var biomes = new net.minecraft.core.MappedRegistry<>(net.minecraft.core.registries.Registries.BIOME, com.mojang.serialization.Lifecycle.stable());
        return SwitchGenerator1122.forOverworld(original, new net.minecraft.core.RegistryAccess.ImmutableRegistryAccess(List.of(biomes.freeze())));
    }

    private static net.minecraft.world.level.chunk.ChunkGenerator noise(net.minecraft.resources.ResourceKey<net.minecraft.world.level.levelgen.NoiseGeneratorSettings> settings) {
        var game = net.minecraft.data.registries.VanillaRegistries.createLookup();
        var plains = new net.minecraft.world.level.biome.FixedBiomeSource(game.lookupOrThrow(net.minecraft.core.registries.Registries.BIOME)
                .getOrThrow(net.minecraft.world.level.biome.Biomes.PLAINS));
        return new net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator(plains, game.lookupOrThrow(net.minecraft.core.registries.Registries.NOISE_SETTINGS).getOrThrow(settings));
    }

    @Test
    void theWorldTypeIsStillKnownWhenAModMakesTheLand() throws Exception {
        swap("lcowntype", 7703, Terrain.class);
        var flat = hosted(org.kylebeep.legacyconnector.Allocated.of(net.minecraft.world.level.levelgen.FlatLevelSource.class));
        assertInstanceOf(LegacyChunkGenerator1122.class, flat);
        assertSame(WorldType.FLAT, WorldType.mcc$ofSettings(flat));
        assertSame(WorldType.LARGE_BIOMES, WorldType.mcc$ofSettings(hosted(noise(net.minecraft.world.level.levelgen.NoiseGeneratorSettings.LARGE_BIOMES))));
        assertSame(WorldType.AMPLIFIED, WorldType.mcc$ofSettings(hosted(noise(net.minecraft.world.level.levelgen.NoiseGeneratorSettings.AMPLIFIED))));
        assertNull(WorldType.mcc$ofSettings(hosted(noise(net.minecraft.world.level.levelgen.NoiseGeneratorSettings.OVERWORLD))));
    }

    /** The provider of a world of the type, as the world opens it. */
    private static Terrain of(WorldType type) {
        var saved = new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound();
        saved.setLong("RandomSeed", 5L);
        saved.setString("generatorName", type.getName());
        var info = new legacyconnector.v1_12_2.net.minecraft.world.storage.WorldInfo(saved);
        var provider = new Terrain();
        provider.setWorld(new Cavern1122(5L) {
            @Override
            public legacyconnector.v1_12_2.net.minecraft.world.storage.WorldInfo getWorldInfo() {
                return info;
            }
        });
        return provider;
    }

    /** How often the biome changes along a line of 32768 blocks. */
    private static int changes(WorldType type) {
        var biomes = of(type).getBiomeProvider();
        int n = 0;
        for (int x = 16; x < 32768; x += 16) if (biomes.getBiome(new BlockPos(x, 0, 0)) != biomes.getBiome(new BlockPos(x - 16, 0, 0))) n++;
        return n;
    }

    @Test
    void flatAndLargeBiomesWorldsHaveTheirOwnBiomes() {
        swap("lcownflat", 7704, Terrain.class);
        assertInstanceOf(legacyconnector.v1_12_2.net.minecraft.world.biome.BiomeProviderSingle.class, of(WorldType.FLAT).getBiomeProvider());
        assertEquals(0, changes(WorldType.FLAT));
        int normal = changes(WorldType.DEFAULT), large = changes(WorldType.LARGE_BIOMES);
        assertTrue(large > 0 && large * 2 < normal, "biomes four times as wide change less often: " + large + " against " + normal);
    }

    @Test
    void theGamesLandKeepsTheBiomesItHas() {
        swap("lcownsky", 7702, Sky.class);
        assertTrue(opened(new Sky()).getBiomeProvider().mcc$asksItsWorld());
        assertTrue(opened(new Terrain()).getBiomeProvider().mcc$asksItsWorld(), "another provider than the registered one");
    }

    @Test
    void withoutAModNothingChanges() {
        assertTrue(opened(new WorldProviderSurface()).getBiomeProvider().mcc$asksItsWorld());
        assertEquals(DimensionType.OVERWORLD, DimensionManager.getProviderType(0));
    }
}
