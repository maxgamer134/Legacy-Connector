package org.kylepitcock.legacyconnector.v1_16_5.world;

import net.minecraft.core.IdMap;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.ChunkAccess;

/**
 * 1.16's {@code ChunkBiomeContainer} (forward stage A1, mc-classes.tsv): a chunk's biomes as 4x64x4 quarter cells, index {@code y << 4 | z << 2 | x},
 * y 0 at block 0 (1.16's height range). 1.18 moved biomes into the chunk sections; this class is a copy of a chunk's biomes in the 1.16 layout, made
 * by {@code chunk.getBiomes()} (mc-calls.tsv), so mods read biomes as before. Writes to {@link #biomes} change this copy only, not the chunk.
 */
public class ChunkBiomeContainer1165 {
    public static final int WIDTH_BITS = 2;
    public static final int HORIZONTAL_MASK = 3;
    public static final int VERTICAL_MASK = 63;
    public static final int BIOMES_SIZE = 1024;

    /** 1.16's {@code biomes} field, read and written by mods. */
    public final Biome[] biomes;
    private final IdMap<Biome> registry;

    /** 1.16's {@code new ChunkBiomeContainer(registry, biomes)}. */
    public ChunkBiomeContainer1165(IdMap<Biome> registry, Biome[] biomes) {
        this.registry = registry;
        this.biomes = biomes;
    }

    /** 1.16's {@code new ChunkBiomeContainer(registry, ids)}: biomes from their numeric ids (a chunk packet's or a save's). */
    public ChunkBiomeContainer1165(IdMap<Biome> registry, int[] ids) {
        this.registry = registry;
        this.biomes = new Biome[ids.length];
        for (int i = 0; i < ids.length; i++) biomes[i] = registry.byId(ids[i]);
    }

    /** A copy of the chunk's biomes in 1.16's layout. */
    public ChunkBiomeContainer1165(ChunkAccess chunk) {
        this.registry = null;
        this.biomes = new Biome[BIOMES_SIZE];
        for (int i = 0; i < BIOMES_SIZE; i++) {
            int x = i & HORIZONTAL_MASK;
            int z = (i >> WIDTH_BITS) & HORIZONTAL_MASK;
            int y = i >> (WIDTH_BITS + WIDTH_BITS);
            Biome biome;
            try {
                biome = chunk.getNoiseBiome(x, y, z).value();
            } catch (RuntimeException e) {
                biome = null;
            }
            biomes[i] = biome;
        }
    }

    /** 1.16's {@code getNoiseBiome(x, y, z)} in quarter cells. */
    public Biome getNoiseBiome(int x, int y, int z) {
        int i = x & HORIZONTAL_MASK;
        int j = Math.max(0, Math.min(VERTICAL_MASK, y));
        int k = z & HORIZONTAL_MASK;
        return biomes[j << (WIDTH_BITS + WIDTH_BITS) | k << WIDTH_BITS | i];
    }

    /** 1.16's {@code writeBiomes()}: the biomes' numeric ids (-1 for an unknown one). */
    public int[] writeBiomes() {
        int[] ids = new int[biomes.length];
        IdMap<Biome> map = registry;
        for (int i = 0; i < biomes.length; i++) ids[i] = map != null && biomes[i] != null ? map.getId(biomes[i]) : -1;
        return ids;
    }

    /** 1.16 {@code chunk.getBiomes()}. */
    public static ChunkBiomeContainer1165 of(ChunkAccess chunk) {
        return new ChunkBiomeContainer1165(chunk);
    }
}
