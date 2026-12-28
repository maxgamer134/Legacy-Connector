package org.kylebeep.legacyconnector.v1_16_5.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import java.util.List;
import java.util.Map;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.MultiNoiseBiomeSource;
import net.minecraft.world.level.biome.MultiNoiseBiomeSourceParameterList;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Row 94: 1.16's terrain behind the saved marker. A world type's generator saved without {@code terrain_1165} (every world made before) keeps the
 * mod's generator as built (its 1.21.1 terrain); one saved with it runs 1.16's steps ({@link NoiseGenerator1165}) and 1.16's biome layers. The filled
 * chunk has the heights 1.16.5 gave ({@code NoiseTerrain1165Test}'s reference) and nothing below y 0.
 */
class NoiseGenerator1165Test {
    private static HolderLookup.Provider lookup;

    @BeforeAll
    static void bootstrap() {
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        lookup = net.minecraft.data.registries.VanillaRegistries.createLookup();
    }

    private static final Identifier TYPE = Identifier.fromNamespaceAndPath("legacyconnector", "test_type");

    private static WorldTypeGenerator1165 decode(JsonObject json) {
        return WorldTypeGenerator1165.CODEC.codec().parse(JsonOps.INSTANCE, json).getOrThrow();
    }

    @Test
    void theMarkerIsSavedOnlyWhenSet() {
        JsonObject old = new JsonObject();
        old.addProperty("world_type", TYPE.toString());
        WorldTypeGenerator1165 before = decode(old);
        assertFalse(before.terrain1165(), "a world saved before the change keeps its terrain");
        JsonObject written = WorldTypeGenerator1165.CODEC.codec().encodeStart(JsonOps.INSTANCE, before).getOrThrow().getAsJsonObject();
        assertFalse(written.has("terrain_1165"), "an old world is saved as it was");

        JsonObject marked = old.deepCopy();
        marked.addProperty("terrain_1165", true);
        WorldTypeGenerator1165 now = decode(marked);
        assertTrue(now.terrain1165());
        assertEquals(marked, WorldTypeGenerator1165.CODEC.codec().encodeStart(JsonOps.INSTANCE, now).getOrThrow());
        // the presets write it: a new world gets 1.16's terrain
        assertTrue(WorldTypePresets1165.generator(TYPE).get("terrain_1165").getAsBoolean());
    }

    private static OverworldBiomeSource1165 overworldSource(long seed, boolean layers) {
        JsonObject json = new JsonObject();
        json.addProperty("seed", seed);
        if (layers) json.addProperty("layers_1165", true);
        return OverworldBiomeSource1165.CODEC.codec().parse(RegistryOps.create(JsonOps.INSTANCE, lookup), json).getOrThrow();
    }

    private static Holder<NoiseGeneratorSettings> overworldSettings() {
        return lookup.lookupOrThrow(Registries.NOISE_SETTINGS).getOrThrow(NoiseGeneratorSettings.OVERWORLD);
    }

    @Test
    void anOldSaveKeepsTheGeneratorANewOneGets1165Terrain() {
        OverworldBiomeSource1165 oldSource = overworldSource(12345L, false);
        NoiseBasedChunkGenerator oldBuilt = new NoiseBasedChunkGenerator(oldSource, overworldSettings());
        assertSame(oldBuilt, WorldTypeGenerator1165.withMarker(TYPE, oldBuilt, 12345L, false));
        assertFalse(oldSource.layered(), "an old world's biomes stay the multi-noise ones its terrain was made for");

        OverworldBiomeSource1165 newSource = overworldSource(12345L, false);
        NoiseBasedChunkGenerator newBuilt = new NoiseBasedChunkGenerator(newSource, overworldSettings());
        int before = newSource.possibleBiomes().size(); // the game's set, memoized before the layers are on
        ChunkGenerator hosted = WorldTypeGenerator1165.withMarker(TYPE, newBuilt, 12345L, true);
        NoiseGenerator1165 noise = assertInstanceOf(NoiseGenerator1165.class, hosted);
        assertSame(newBuilt, noise.mod());
        assertTrue(newSource.layered(), "1.16's terrain comes with 1.16's biome layers");
        // every biome the layers make is a possible biome (features per step are built from them), also when asked before the layers were on
        for (int n : new int[] {0, 1, 3, 6, 14, 20, 24, 36, 37, 44, 50, 129, 140, 163, 168}) {
            assertTrue(newSource.possibleBiomes().contains(newSource.biomeOf(n)), "biome " + n + " is possible");
        }
        assertTrue(newSource.possibleBiomes().size() >= before);
        assertEquals(0, noise.getMinY());
        assertEquals(256, noise.getGenDepth());
        assertEquals(63, noise.getSeaLevel());
    }

    @Test
    void theLayerMarkerRoundTrips() {
        OverworldBiomeSource1165 source = overworldSource(7L, true);
        assertTrue(source.layered());
        JsonObject written = OverworldBiomeSource1165.CODEC.codec()
                .encodeStart(RegistryOps.create(JsonOps.INSTANCE, lookup), source).getOrThrow().getAsJsonObject();
        assertTrue(written.get("layers_1165").getAsBoolean());
        assertFalse(OverworldBiomeSource1165.CODEC.codec().encodeStart(RegistryOps.create(JsonOps.INSTANCE, lookup), overworldSource(7L, false))
                .getOrThrow().getAsJsonObject().has("layers_1165"));
    }

    @Test
    void theClimateSourceIsNotHosted() {
        // 1.21.1's climate biomes follow the 1.21 terrain: such a generator keeps it
        MultiNoiseBiomeSource climate = MultiNoiseBiomeSource.createFromPreset(lookup.lookupOrThrow(Registries.MULTI_NOISE_BIOME_SOURCE_PARAMETER_LIST)
                .getOrThrow(net.minecraft.world.level.biome.MultiNoiseBiomeSourceParameterLists.OVERWORLD));
        NoiseBasedChunkGenerator built = new NoiseBasedChunkGenerator(climate, overworldSettings());
        assertSame(built, WorldTypeGenerator1165.withMarker(TYPE, built, 1L, true));
    }

    /** 1.16's cell sizes and base state that a mod's own copy of the noise fill reads (a city mod's heightmap of a chunk not generated yet). */
    @Test
    void theOldCellFieldsAndBaseStateAnswerAsIn1165() {
        NoiseBasedChunkGenerator built = new NoiseBasedChunkGenerator(overworldSource(12345L, false), overworldSettings());
        assertEquals(0, NoiseGenerator1165.chunkWidth(built), "a generator without 1.16 terrain has no cells");
        assertEquals(0, NoiseGenerator1165.chunkCountX(built));
        NoiseGenerator1165 noise = (NoiseGenerator1165) NoiseGenerator1165.forWorldType(built, 12345L);
        NoiseBasedChunkGenerator mod = (NoiseBasedChunkGenerator) noise.mod();
        assertEquals(4, NoiseGenerator1165.chunkWidth(mod));
        assertEquals(8, NoiseGenerator1165.chunkHeight(mod));
        assertEquals(4, NoiseGenerator1165.chunkCountX(mod));
        assertEquals(32, NoiseGenerator1165.chunkCountY(mod));
        assertSame(Blocks.STONE.defaultBlockState(), NoiseGenerator1165.generateBaseState(built, 0.5, 100));
        assertSame(Blocks.WATER.defaultBlockState(), NoiseGenerator1165.generateBaseState(built, -0.5, 40));
        assertSame(Blocks.AIR.defaultBlockState(), NoiseGenerator1165.generateBaseState(built, -0.5, 100));
    }

    @Test
    void theFilledChunkHas1165sHeights() {
        OverworldBiomeSource1165 source = overworldSource(12345L, false);
        NoiseGenerator1165 noise = (NoiseGenerator1165) NoiseGenerator1165.forWorldType(new NoiseBasedChunkGenerator(source, overworldSettings()), 12345L);
        MappedRegistry<Biome> biomes = new MappedRegistry<>(Registries.BIOME, com.mojang.serialization.Lifecycle.stable());
        net.minecraft.core.Registry.register(biomes, net.minecraft.world.level.biome.Biomes.PLAINS,
                lookup.lookupOrThrow(Registries.BIOME).getOrThrow(net.minecraft.world.level.biome.Biomes.PLAINS).value());
        // block -2560, -2560: 1.16.5 put the surface at 80 (NoiseTerrain1165Test's first height)
        ProtoChunk chunk = new ProtoChunk(new ChunkPos(-160, -160), UpgradeData.EMPTY, LevelHeightAccessor.create(-64, 384), biomes, null);
        noise.fill(chunk, null, null);
        Heightmap surface = chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.WORLD_SURFACE_WG);
        assertEquals(81, surface.getFirstAvailable(0, 0));

        NoiseTerrain1165 terrain = noise.terrain();
        NoiseTerrain1165.Columns columns = (column, x, z) -> terrain.fillNoiseColumn(column, x, z,
                (cx, cz) -> NoiseTerrain1165.vanilla(source.legacyNumber(cx, cz)));
        BlockState stone = Blocks.STONE.defaultBlockState();
        BlockState water = Blocks.WATER.defaultBlockState();
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                int expected = terrain.iterateColumn(-2560 + x, -2560 + z, columns, stone, water, null, s -> !s.isAir());
                assertEquals(expected, surface.getFirstAvailable(x, z), "column " + x + "," + z);
                for (int y = -64; y < 0; y++) assertTrue(chunk.getBlockState(new net.minecraft.core.BlockPos(-2560 + x, y, -2560 + z)).isAir(),
                        "nothing below y 0");
            }
        }
        noise.bedrock(chunk, new java.util.Random(1L));
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                assertTrue(chunk.getBlockState(new net.minecraft.core.BlockPos(-2560 + x, 0, -2560 + z)).is(Blocks.BEDROCK), "1.16's floor at y 0");
                assertTrue(chunk.getBlockState(new net.minecraft.core.BlockPos(-2560 + x, -1, -2560 + z)).isAir());
            }
        }
    }
}
