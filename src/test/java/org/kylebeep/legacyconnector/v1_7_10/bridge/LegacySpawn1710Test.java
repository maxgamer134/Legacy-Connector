package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** 1.7.10's spawn search for an overworld of a legacy world type: the biome provider's pick, then the walk on the same random. */
class LegacySpawn1710Test {
    private static final long SEED = 1234567L;

    @Test
    void takesTheBiomeProvidersColumnWhenItIsSpawnable() {
        int[] xz = LegacySpawn1710.Search.choose(SEED, (x, z, range, random) -> {
            assertEquals(0, x);
            assertEquals(0, z);
            assertEquals(256, range);
            return new int[] {120, -36};
        }, (x, z) -> true, new Terrain(-1));
        assertArrayEquals(new int[] {120, -36}, xz);
    }

    /** A layer that keeps its array in a field: the server thread reads single columns and large areas while a worker reads others. */
    @Test
    void aLayerWithItsArraysInFieldsAnswersOneCallerAtATime() throws Exception {
        GameForTests.boot();
        var desert = legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase.desert;
        var plains = legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase.plains;
        class Fields extends legacyconnector.v1_7_10.net.minecraft.world.gen.layer.GenLayer {
            private int[] out;

            Fields() {
                super(1);
            }

            @Override
            public int[] getInts(int x, int z, int w, int h) {
                out = new int[w * h];
                for (int i = 0; i < h; i++) {
                    if ((i & 7) == 0) Thread.yield();
                    for (int j = 0; j < w; j++) out[i * w + j] = (x + j & 3) == 0 ? desert.biomeID : plains.biomeID;
                }
                return out;
            }
        }
        var manager = new legacyconnector.v1_7_10.net.minecraft.world.biome.WorldChunkManager(1, legacyconnector.v1_7_10.net.minecraft.world.WorldType.DEFAULT) {
            @Override
            public legacyconnector.v1_7_10.net.minecraft.world.gen.layer.GenLayer[] getModdedBiomeGenerators(legacyconnector.v1_7_10.net.minecraft.world.WorldType type,
                    long seed, legacyconnector.v1_7_10.net.minecraft.world.gen.layer.GenLayer[] original) {
                var layer = new Fields();
                return new legacyconnector.v1_7_10.net.minecraft.world.gen.layer.GenLayer[] {layer, layer};
            }
        };
        var stop = new java.util.concurrent.atomic.AtomicBoolean();
        var failure = new java.util.concurrent.atomic.AtomicReference<Throwable>();
        var worker = new Thread(() -> {
            try {
                for (int i = 0; !stop.get(); i++) assertEquals(desert, manager.getBiomeGenAt(i * 16, 0));
            } catch (Throwable t) {
                failure.set(t);
            }
        });
        worker.start();
        try {
            for (int i = 0; i < 300; i++) {
                assertEquals(desert, manager.getBiomesForGeneration(null, 0, 0, 129, 129)[128]);
                assertEquals(desert, manager.loadBlockGeneratorData(null, 0, 0, 129, 129)[128]);
                assertTrue(manager.areBiomesViable(0, 0, 256, java.util.List.of(desert, plains)));
                assertEquals(0, LegacySpawn1710.pick(manager, java.util.List.of(desert)).find(0, 0, 256, new Random(i))[0] & 15);
            }
        } finally {
            stop.set(true);
            worker.join();
        }
        org.junit.jupiter.api.Assertions.assertNull(failure.get(), () -> "the worker: " + failure.get());
    }

    /** A mod's layers keep per-call state, often static: the search takes the locks of the biome source, in its order. */
    @Test
    void asksAModsManagerUnderTheSourcesLocks() {
        class Manager extends legacyconnector.v1_7_10.net.minecraft.world.biome.WorldChunkManager {
            boolean both;

            @Override
            public legacyconnector.v1_7_10.net.minecraft.world.ChunkPosition findBiomePosition(int x, int z, int range, java.util.List biomes, Random random) {
                both = Thread.holdsLock(this) && Thread.holdsLock(org.kylebeep.legacyconnector.v1_7_10.dimension.LegacyGeneration.monitor(this));
                return new legacyconnector.v1_7_10.net.minecraft.world.ChunkPosition(x + 8, 0, z - 4);
            }
        }
        var manager = new Manager();
        assertArrayEquals(new int[] {8, -4}, LegacySpawn1710.pick(manager, java.util.List.of()).find(0, 0, 256, new Random(1)));
        assertTrue(manager.both);
    }

    @Test
    void walksOnTheRandomTheBiomePickUsedUntilTheColumnIsAccepted() {
        // the reference: the provider draws two numbers, then 1.7.10's walk goes on with the same random
        Random reference = new Random(SEED);
        reference.nextInt(10);
        reference.nextInt(10);
        int x = 40;
        int z = 8;
        for (int i = 0; i < 3; i++) {
            x += reference.nextInt(64) - reference.nextInt(64);
            z += reference.nextInt(64) - reference.nextInt(64);
        }
        AtomicInteger asked = new AtomicInteger();
        int[] xz = LegacySpawn1710.Search.choose(SEED, (bx, bz, range, random) -> {
            random.nextInt(10);
            random.nextInt(10);
            return new int[] {40, 8};
        }, (cx, cz) -> asked.incrementAndGet() == 4, new Terrain(-1));
        assertArrayEquals(new int[] {x, z}, xz);
        assertEquals(4, asked.get());
    }

    @Test
    void stopsAfterItsChunksAndTakesTheFirstDryColumn() {
        Terrain terrain = new Terrain(3);
        int[] xz = LegacySpawn1710.Search.choose(SEED, (bx, bz, range, random) -> null, (cx, cz) -> false, terrain);
        assertEquals(LegacySpawn1710.Search.MAX_CHUNKS, terrain.loaded.size());
        assertArrayEquals(terrain.third, xz);
    }

    @Test
    void staysWhereItBeganWithoutDryLand() {
        Terrain terrain = new Terrain(-1);
        int[] xz = LegacySpawn1710.Search.choose(SEED, (bx, bz, range, random) -> new int[] {120, -36}, (cx, cz) -> false, terrain);
        assertEquals(LegacySpawn1710.Search.MAX_CHUNKS, terrain.loaded.size());
        assertArrayEquals(new int[] {120, -36}, xz);
    }

    /**
     * The spawn is chosen once and saved: the same seed gives the same one on a slow computer, so the search counts chunks and never asks for the time.
     * (A limit of 20 seconds ended it in the sea where the level's first chunk waited 42 seconds for the places of all strongholds.)
     */
    @Test
    void theSearchDoesNotAskForTheTime() throws Exception {
        try (var in = LegacySpawn1710.Search.class.getResourceAsStream("LegacySpawn1710$Search.class")) {
            var node = new org.objectweb.asm.tree.ClassNode();
            new org.objectweb.asm.ClassReader(in).accept(node, 0);
            var clocks = new java.util.TreeSet<String>();
            for (var method : node.methods) {
                for (var insn : method.instructions) {
                    if (insn instanceof org.objectweb.asm.tree.MethodInsnNode call && (call.name.equals("nanoTime") || call.name.equals("currentTimeMillis")
                            || call.owner.startsWith("java/time/"))) clocks.add(method.name + " calls " + call.name);
                }
            }
            assertEquals(java.util.Set.of(), clocks);
        }
    }

    /** The same walk, chunk for chunk, and the same spawn on a map that answers at once and on one where every chunk takes its time. */
    @Test
    void aSlowMapGivesTheSpawnOfAFastOne() {
        for (int acceptedAt : new int[] {25, Integer.MAX_VALUE}) {
            for (int dryAt : new int[] {30, -1}) {
                assertEquals(search(acceptedAt, dryAt, 0), search(acceptedAt, dryAt, 20_000_000L), acceptedAt + " " + dryAt);
            }
        }
    }

    /** The chunks a search loaded, in order, and then the spawn. */
    private static java.util.List<String> search(int acceptedAt, int dryAt, long nanosPerChunk) {
        java.util.List<String> seen = new java.util.ArrayList<>();
        AtomicInteger asked = new AtomicInteger(), dry = new AtomicInteger();
        int[] xz = LegacySpawn1710.Search.choose(SEED, (x, z, range, random) -> new int[] {40, 8}, (x, z) -> asked.incrementAndGet() == acceptedAt,
                new LegacySpawn1710.Search.Terrain() {
                    @Override
                    public void load(int chunkX, int chunkZ) {
                        if (nanosPerChunk > 0) java.util.concurrent.locks.LockSupport.parkNanos(nanosPerChunk);
                        seen.add(chunkX + "," + chunkZ);
                    }

                    @Override
                    public boolean dry(int x, int z) {
                        return dry.incrementAndGet() == dryAt;
                    }
                });
        assertTrue(seen.size() <= LegacySpawn1710.Search.MAX_CHUNKS);
        seen.add("spawn " + xz[0] + " " + xz[1]);
        return seen;
    }

    @Test
    void theColumnsChunkIsLoadedBeforeTheProviderIsAsked() {
        Terrain terrain = new Terrain(-1);
        AtomicInteger asked = new AtomicInteger();
        LegacySpawn1710.Search.choose(SEED, (bx, bz, range, random) -> new int[] {-1, 17}, (x, z) -> {
            assertTrue(terrain.loaded.contains((x >> 4) + "," + (z >> 4)), x + " " + z);
            return asked.incrementAndGet() == 10;
        }, terrain);
        assertEquals(10, asked.get());
    }

    /** Terrain whose n-th asked column is dry; no chunk is loaded twice. */
    private static final class Terrain implements LegacySpawn1710.Search.Terrain {
        final java.util.Set<String> loaded = new java.util.HashSet<>();
        final int dryAt;
        int asked;
        int[] third;

        Terrain(int dryAt) {
            this.dryAt = dryAt;
        }

        @Override
        public void load(int chunkX, int chunkZ) {
            assertTrue(loaded.add(chunkX + "," + chunkZ));
        }

        @Override
        public boolean dry(int x, int z) {
            if (++asked != dryAt) return false;
            third = new int[] {x, z};
            return true;
        }
    }
}
