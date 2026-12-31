package org.kylebeep.legacyconnector.core.worldgen;

import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.atomic.AtomicReferenceArray;

import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.biome.Biome;

/**
 * The biome a level's generator gives a 4x4x4 cell, remembered. Legacy code asks for biomes far more often than modern code: 1.7.10 answered
 * {@code getBiomeGenForCoords} from the chunk manager's {@code BiomeCache}, so mods read biomes around every column they shape (ChromatiCraft's
 * Glowing Cliffs blends its edges from the biomes in a radius around each column of every chunk). Outside a generation region the layer asks
 * the generator's biome source, a full climate noise evaluation per call: that one surface handler held overworld generation to about two
 * chunks a second. The answer only depends on the level's generator and seed, so it is kept: a fixed-size table per level, one slot per
 * hashed cell, lock-free (an entry is immutable; a lost race only costs another evaluation).
 */
public final class GeneratorBiomeCache {
    private GeneratorBiomeCache() {}

    private static final int SIZE = 1 << 16;

    private record Entry(long cell, Holder<Biome> biome) {}

    private static final Map<ServerLevel, AtomicReferenceArray<Entry>> TABLES = new WeakHashMap<>();
    private record Last(java.lang.ref.WeakReference<ServerLevel> level, AtomicReferenceArray<Entry> table) {}

    /** The table asked for last, one volatile pair so a reader never sees one level's table under another level (weak: a closed world is not kept). */
    private static volatile Last last;

    static {
        org.kylebeep.legacyconnector.core.WorldStateReset.onServerStopped(GeneratorBiomeCache::forget); // the biomes are those of that world's registries
    }

    private static void forget() {
        synchronized (TABLES) {
            TABLES.clear();
            last = null;
        }
    }

    /** The generator's biome of quart cell {@code qx, qy, qz} of {@code level}. */
    public static Holder<Biome> biome(ServerLevel level, int qx, int qy, int qz) {
        AtomicReferenceArray<Entry> table = table(level);
        long cell = ((long) (qx & 0x3FFFFF) << 42) | ((long) (qz & 0x3FFFFF) << 20) | (qy & 0xFFFFF);
        int slot = (int) (mix(cell) & (SIZE - 1));
        Entry e = table.get(slot);
        if (e != null && e.cell == cell) return e.biome;
        var cache = level.getChunkSource();
        Holder<Biome> biome = cache.getGenerator().getBiomeSource().getNoiseBiome(qx, qy, qz, cache.randomState().sampler());
        table.set(slot, new Entry(cell, biome));
        return biome;
    }

    private static AtomicReferenceArray<Entry> table(ServerLevel level) {
        Last l = last;
        if (l != null && l.level.get() == level) return l.table;
        synchronized (TABLES) {
            AtomicReferenceArray<Entry> t = TABLES.computeIfAbsent(level, k -> new AtomicReferenceArray<>(SIZE));
            last = new Last(new java.lang.ref.WeakReference<>(level), t);
            return t;
        }
    }

    private static long mix(long x) {
        x ^= x >>> 33;
        x *= 0xff51afd7ed558ccdL;
        x ^= x >>> 33;
        return x;
    }
}
