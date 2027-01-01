package org.kylebeep.legacyconnector.core.worldgen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntFunction;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.chunk.ChunkAccess;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.ChunkInTheMaking;
import org.kylebeep.legacyconnector.GameForTests;

/** The old code that shapes land reads biomes far around. It gets the same ones on the server thread as on a worker, also where a chunk is loaded. */
class OldLandAnyThreadTest {
    /** Blocks from -32 to 63: 24 cells a side, of which chunk 1, 1 is loaded. */
    private static final int FROM = -32, TO = 64, CELLS = 24 * 24;

    private ChunkInTheMaking chunks;
    private ChunkInTheMaking.Layers land;

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @BeforeEach
    void level() throws Exception {
        chunks = ChunkInTheMaking.of(Biomes.OCEAN);
        chunks.done(1, 1);
        chunks.work = () -> {};
        org.kylebeep.legacyconnector.Allocated.set(chunks.level, net.minecraft.world.level.Level.class, "biomeManager",
                new net.minecraft.world.level.biome.BiomeManager(chunks.level, 42L)); // what 1.12.2 code asked on the server thread before
        land = chunks.layers(Biomes.PLAINS, Biomes.DESERT);
    }

    /** What the old code reads while it shapes a chunk, column by column. */
    private static List<Object> shaped(IntFunction<Object> column) {
        var seen = new ArrayList<Object>();
        var maker = new OldLand.Maker() {
            @Override
            public OldLand.Bare bare(int cx, int cz) {
                return new OldLand.Bare(new ChunkPos(cx, cz), LevelHeightAccessor.create(-64, 384),
                        new MappedRegistry<Biome>(Registries.BIOME, com.mojang.serialization.Lifecycle.stable()) {
                            @Override
                            public net.minecraft.core.Holder.Reference<Biome> getHolderOrThrow(net.minecraft.resources.ResourceKey<Biome> key) {
                                return null;
                            }
                        });
            }

            @Override
            public void shape(ChunkAccess chunk) {
                assertTrue(OldLand.shaping());
                for (int i = 0; i < (TO - FROM) * (TO - FROM); i++) seen.add(column.apply(i));
            }
        };
        new OldLand.Land(maker).column(8, 8);
        assertFalse(OldLand.shaping());
        assertEquals((TO - FROM) * (TO - FROM), seen.size(), "the old code ran to its end");
        return seen;
    }

    private void sameOnBothThreads(IntFunction<Object> column, Object surface) throws Exception {
        var server = new ArrayList<Object>();
        chunks.onServerThread(() -> server.addAll(shaped(column)));
        int asked = land.asked.get();
        var worker = shaped(column); // the test's own thread is no server thread any more
        assertEquals(List.of(surface), worker.stream().distinct().toList());
        assertEquals(worker, server, "the server thread and a worker shape the same land");
        assertTrue(asked >= CELLS && asked <= CELLS * 11 / 10, asked + " questions to the generator for " + CELLS + " cells");
        assertEquals(0, chunks.waits);
    }

    @Test
    void of1710() throws Exception {
        var world = new legacyconnector.v1_7_10.net.minecraft.world.WorldServer(chunks.level) {};
        chunks.level.legacyconnector$setSlot1710(world);
        sameOnBothThreads(i -> world.getBiomeGenForCoords(FROM + i % (TO - FROM), FROM + i / (TO - FROM)), legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase.plains);
    }

    @Test
    void of1122() throws Exception {
        var world = new legacyconnector.v1_12_2.net.minecraft.world.World(chunks.level) {};
        sameOnBothThreads(i -> world.getBiome(new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(FROM + i % (TO - FROM), 64, FROM + i / (TO - FROM))),
                org.kylebeep.legacyconnector.v1_12_2.bridge.BiomeBridge1122.legacy(Biomes.PLAINS.location()));
    }
}
