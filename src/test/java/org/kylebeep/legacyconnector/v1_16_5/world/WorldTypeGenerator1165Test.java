package org.kylebeep.legacyconnector.v1_16_5.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.MapCodec;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.NoiseColumn;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.blending.Blender;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Loss row 4: a Forge 36 world type's preset generator decodes from the type's id alone, builds the mod's generator per world seed and forwards every
 * generator method to it.
 */
class WorldTypeGenerator1165Test {
    @BeforeAll
    static void bootstrap() {
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test
    void codecWritesOnlyTheWorldTypeAndReadsItBack() {
        WorldTypeGenerator1165 g = new WorldTypeGenerator1165(ResourceLocation.fromNamespaceAndPath("m", "islands"));
        JsonObject json = WorldTypeGenerator1165.CODEC.codec().encodeStart(JsonOps.INSTANCE, g).getOrThrow().getAsJsonObject();
        assertEquals("{\"world_type\":\"m:islands\"}", json.toString());
        // a preset's generator object also carries vanilla's biome source and settings (merged over vanilla's preset): ignored
        json.addProperty("settings", "m:islands");
        WorldTypeGenerator1165 back = WorldTypeGenerator1165.CODEC.codec().parse(JsonOps.INSTANCE, json).getOrThrow();
        assertEquals(g.worldType(), back.worldType());
        JsonObject preset = WorldTypePresets1165.generator(g.worldType());
        assertEquals("legacyconnector:forge_world_type_1165", preset.get("type").getAsString());
        assertEquals("m:islands", preset.get("world_type").getAsString());
    }

    /** A nether of the type's own names its dimension, in the generator and in its biome source, and reads it back. */
    @Test
    void aDimensionOfTheTypeIsKept() {
        ResourceLocation nether = ResourceLocation.withDefaultNamespace("the_nether");
        WorldTypeGenerator1165 g = new WorldTypeGenerator1165(ResourceLocation.fromNamespaceAndPath("m", "islands"), false, nether);
        var json = WorldTypeGenerator1165.CODEC.codec().encodeStart(JsonOps.INSTANCE, g).getOrThrow();
        assertEquals("{\"world_type\":\"m:islands\",\"dimension\":\"minecraft:the_nether\"}", json.toString());
        assertEquals(nether, WorldTypeGenerator1165.CODEC.codec().parse(JsonOps.INSTANCE, json).getOrThrow().dimension());
        var source = WorldTypeGenerator1165.SOURCE_CODEC.codec().encodeStart(JsonOps.INSTANCE, g.getBiomeSourceOfConstruction()).getOrThrow();
        assertEquals(json, source);
        BiomeSource back = WorldTypeGenerator1165.SOURCE_CODEC.codec().parse(JsonOps.INSTANCE, source).getOrThrow();
        assertEquals(json, WorldTypeGenerator1165.SOURCE_CODEC.codec().encodeStart(JsonOps.INSTANCE, back).getOrThrow());
    }

    @Test
    void everyOverridableMethodIsForwarded() {
        assertForwards(ChunkGenerator.class, org.kylebeep.legacyconnector.core.worldgen.SeededChunkGenerator.class);
        assertForwards(BiomeSource.class, org.kylebeep.legacyconnector.core.worldgen.SeededChunkGenerator.Source.class);
        // the codec is each generator's own (it writes what names the legacy generator)
        for (Class<?> c : List.of(WorldTypeGenerator1165.class, org.kylebeep.legacyconnector.core.worldgen.CodeDimensionGenerator.class)) {
            assertTrue(java.util.Arrays.stream(c.getDeclaredMethods()).anyMatch(m -> m.getName().equals("codec")), c.getSimpleName() + " has no codec()");
        }
    }

    private static void assertForwards(Class<?> base, Class<?> forwarder) {
        List<String> missing = new ArrayList<>();
        for (Method m : base.getDeclaredMethods()) {
            int mod = m.getModifiers();
            if (Modifier.isStatic(mod) || Modifier.isPrivate(mod) || Modifier.isFinal(mod) || m.isSynthetic()) continue;
            if (base == ChunkGenerator.class && m.getName().equals("codec")) continue;   // the subclasses' own, checked by the caller
            try {
                forwarder.getDeclaredMethod(m.getName(), m.getParameterTypes());
            } catch (NoSuchMethodException e) {
                missing.add(m.getName());
            }
        }
        assertTrue(missing.isEmpty(), forwarder.getSimpleName() + " does not override " + missing);
    }

    @Test
    void eachSeedGetsItsOwnGeneratorAndEveryCallGoesToIt() {
        WorldTypeGenerator1165 g = new WorldTypeGenerator1165(ResourceLocation.fromNamespaceAndPath("m", "islands"));
        Fake seven = new Fake(40);
        Fake nine = new Fake(50);
        g.bySeed.put(7L, seven);
        g.bySeed.put(9L, nine);
        assertSame(seven, g.forSeed(7L));
        assertEquals(40, g.getSeaLevel());
        assertEquals(40, g.getGenDepth());
        assertSame(seven.getBiomeSource(), g.getBiomeSource());
        assertSame(nine, g.forSeed(9L));
        assertEquals(50, g.getSeaLevel());
        assertSame(nine.getBiomeSource(), g.getBiomeSource());
        assertSame(seven, g.forSeed(7L));   // kept, not rebuilt
    }

    /** A mod generator whose answers tell which one was asked. */
    private static final class Fake extends ChunkGenerator {
        private final int value;

        Fake(int value) {
            super(new net.minecraft.world.level.biome.FixedBiomeSource(
                    net.minecraft.core.Holder.direct(net.minecraft.data.registries.VanillaRegistries.createLookup()
                            .lookupOrThrow(net.minecraft.core.registries.Registries.BIOME).getOrThrow(net.minecraft.world.level.biome.Biomes.PLAINS).value())));
            this.value = value;
        }

        @Override
        protected MapCodec<? extends ChunkGenerator> codec() {
            return null;
        }

        @Override
        public void applyCarvers(WorldGenRegion level, long seed, RandomState random, BiomeManager biomes, StructureManager structures, ChunkAccess chunk,
                GenerationStep.Carving step) {}

        @Override
        public void buildSurface(WorldGenRegion level, StructureManager structures, RandomState random, ChunkAccess chunk) {}

        @Override
        public void spawnOriginalMobs(WorldGenRegion level) {}

        @Override
        public int getGenDepth() {
            return value;
        }

        @Override
        public CompletableFuture<ChunkAccess> fillFromNoise(Blender blender, RandomState random, StructureManager structures, ChunkAccess chunk) {
            return CompletableFuture.completedFuture(chunk);
        }

        @Override
        public int getSeaLevel() {
            return value;
        }

        @Override
        public int getMinY() {
            return 0;
        }

        @Override
        public int getBaseHeight(int x, int z, Heightmap.Types type, LevelHeightAccessor level, RandomState random) {
            return value;
        }

        @Override
        public NoiseColumn getBaseColumn(int x, int z, LevelHeightAccessor height, RandomState random) {
            return new NoiseColumn(0, new net.minecraft.world.level.block.state.BlockState[0]);
        }

        @Override
        public void addDebugScreenInfo(List<String> info, RandomState random, BlockPos pos) {}
    }
}
