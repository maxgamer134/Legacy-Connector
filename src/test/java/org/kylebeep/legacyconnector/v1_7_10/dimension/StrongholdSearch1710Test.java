package org.kylebeep.legacyconnector.v1_7_10.dimension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.List;
import legacyconnector.v1_7_10.net.minecraft.world.WorldType;
import legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeCache;
import legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase;
import legacyconnector.v1_7_10.net.minecraft.world.biome.WorldChunkManager;
import legacyconnector.v1_7_10.net.minecraft.world.gen.layer.GenLayer;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** The game's stronghold search uses the same legacy biome columns as chunk generation. */
class StrongholdSearch1710Test {
    @Test
    void anAreaOnlyBiomeAtTheEdgeCannotBecomeAStrongholdCandidate() throws Exception {
        GameForTests.boot();
        var lookup = VanillaRegistries.createLookup().lookupOrThrow(Registries.BIOME);
        var source = new LegacyBiomeSource(0, HolderSet.direct(lookup.listElements().toList()));
        var field = LegacyBiomeSource.class.getDeclaredField("manager");
        field.setAccessible(true);
        field.set(source, new WorldChunkManager(1L, WorldType.DEFAULT) {
            @Override
            public BiomeGenBase getBiomeGenAt(int x, int z) {
                return BiomeGenBase.plains;
            }

            @Override
            public BiomeGenBase[] getBiomeGenAt(BiomeGenBase[] out, int x, int z, int w, int h, boolean cache) {
                if (out == null) out = new BiomeGenBase[w * h];
                java.util.Arrays.fill(out, BiomeGenBase.plains);
                out[0] = BiomeGenBase.desert;
                return out;
            }
        });
        assertNull(source.findBiomeHorizontal(0, 0, 0, 112,
                h -> h.is(Biomes.DESERT), RandomSource.create(1L), null));
    }

    /** As ATG's layer: where a biome begins is drawn anew for every block, from one random that is never seeded again. */
    private static final class DrawingLayer extends GenLayer {
        private final java.util.Random random = new java.util.Random(5L);

        DrawingLayer() {
            super(5L);
        }

        @Override
        public int[] getInts(int x, int z, int w, int h) {
            int[] out = new int[w * h];
            for (int i = 0; i < out.length; i++) out[i] = (random.nextInt(200) == 0 ? BiomeGenBase.desert : BiomeGenBase.plains).biomeID;
            return out;
        }
    }

    /** A mod's manager with a cache of its own, which asks its layers itself. */
    private static final class OwnCacheManager extends WorldChunkManager {
        private final GenLayer layer = new DrawingLayer();
        private final BiomeCache own = new BiomeCache(this);

        @Override
        public BiomeGenBase getBiomeGenAt(int x, int z) {
            return own.getBiomeGenAt(x, z);
        }

        @Override
        public BiomeGenBase[] getBiomeGenAt(BiomeGenBase[] out, int x, int z, int w, int h, boolean cache) {
            int[] ids = layer.getInts(x, z, w, h);
            out = new BiomeGenBase[w * h];
            for (int i = 0; i < ids.length; i++) out[i] = BiomeGenBase.getBiome(ids[i]);
            return out;
        }
    }

    private static WorldChunkManager layered() {
        var m = new WorldChunkManager(1L, WorldType.DEFAULT);
        m.genBiomes = m.biomeIndexLayer = new DrawingLayer();
        return m;
    }

    private static List<Object> places(WorldChunkManager manager, boolean backwards) throws Exception {
        var lookup = VanillaRegistries.createLookup().lookupOrThrow(Registries.BIOME);
        var source = new LegacyBiomeSource(0, HolderSet.direct(lookup.listElements().toList()));
        var field = LegacyBiomeSource.class.getDeclaredField("manager");
        field.setAccessible(true);
        field.set(source, manager);
        Object[] out = new Object[12];
        for (int k = 0; k < out.length; k++) {
            int i = backwards ? out.length - 1 - k : k;
            out[i] = source.findBiomeHorizontal(i * 300, 0, i * -500, 112, h -> h.is(Biomes.DESERT), RandomSource.create(i), null).getFirst();
        }
        return List.of(out);
    }

    /** The searches run on several threads and their order changes from start to start. */
    @Test
    void theOrderOfTheSearchesDoesNotMoveAPlace() throws Exception {
        GameForTests.boot();
        assertEquals(places(new OwnCacheManager(), false), places(new OwnCacheManager(), true));
        assertEquals(places(layered(), false), places(layered(), true));
    }

    private static final class PlainLayer extends GenLayer {
        PlainLayer() {
            super(5L);
        }

        @Override
        public int[] getInts(int x, int z, int w, int h) {
            int[] out = new int[w * h];
            java.util.Arrays.fill(out, BiomeGenBase.plains.biomeID);
            return out;
        }
    }

    /** A mod's manager that lets one caller in at a time. */
    private static final class OneAtATimeManager extends WorldChunkManager {
        OneAtATimeManager(GenLayer layer) {
            super(1L, WorldType.DEFAULT);
            genBiomes = biomeIndexLayer = layer;
        }

        @Override
        public synchronized BiomeGenBase[] getBiomeGenAt(BiomeGenBase[] out, int x, int z, int w, int h, boolean cache) {
            return super.getBiomeGenAt(out, x, z, w, h, cache);
        }
    }

    /** A generator has the manager and asks for a column while another thread asks through a biome cache: neither may wait for the other's lock. */
    @Test
    void aManagerWithLocksOfItsOwnDoesNotStopTheWorld() throws Exception {
        GameForTests.boot();
        for (GenLayer layer : List.of(new PlainLayer(), new DrawingLayer())) {
            var manager = new OneAtATimeManager(layer);
            var cache = new BiomeCache(manager);
            var asking = new Thread(() -> cache.getBiomeGenAt(1000, 1000), "biome cache");
            var generating = new Thread(() -> {
                synchronized (manager) {
                    asking.start();
                    while (asking.getState() != Thread.State.BLOCKED) Thread.onSpinWait(); // it stands before the manager
                    manager.getBiomeGenAt(0, 0);
                }
            }, "generator");
            asking.setDaemon(true);
            generating.setDaemon(true);
            generating.start();
            generating.join(30_000);
            assertEquals(Thread.State.TERMINATED, generating.getState(), layer.getClass().getSimpleName());
            asking.join(30_000);
            assertEquals(Thread.State.TERMINATED, asking.getState(), layer.getClass().getSimpleName());
        }
    }
}
